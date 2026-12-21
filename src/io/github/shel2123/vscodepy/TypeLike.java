package io.github.shel2123.vscodepy;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiReference;
import com.jetbrains.python.PyTokenTypes;
import com.jetbrains.python.psi.PyBinaryExpression;
import com.jetbrains.python.psi.PyCallExpression;
import com.jetbrains.python.psi.PyClass;
import com.jetbrains.python.psi.PyExpression;
import com.jetbrains.python.psi.PyFile;
import com.jetbrains.python.psi.PyFromImportStatement;
import com.jetbrains.python.psi.PyImportElement;
import com.jetbrains.python.psi.PyNoneLiteralExpression;
import com.jetbrains.python.psi.PyParenthesizedExpression;
import com.jetbrains.python.psi.PyReferenceExpression;
import com.jetbrains.python.psi.PySubscriptionExpression;
import com.jetbrains.python.psi.PyTargetExpression;
import com.jetbrains.python.psi.PyTypeAliasStatement;
import com.intellij.psi.util.QualifiedName;
import java.util.Set;

/**
 * Decides whether a name denotes a type: an implicit type alias ({@code X = Annotated[...]},
 * {@code X = int | None}, {@code X: TypeAlias = ...}), a typing special form ({@code Annotated},
 * {@code Optional}, ...) or a TypeVar/NewType. Works on syntax and imports, so it does not depend on
 * reference resolution (which may be delegated to an external type engine).
 */
final class TypeLike {

    private static final int MAX_DEPTH = 6;

    private static final Set<String> TYPING_MODULES = Set.of("typing", "typing_extensions", "collections.abc");

    // Names from typing that are used as types but are not plain classes (or may not resolve to one).
    private static final Set<String> SPECIAL_FORMS = Set.of(
            "Annotated", "Any", "AnyStr", "Callable", "ClassVar", "Concatenate", "Final", "Generic",
            "Literal", "LiteralString", "Never", "NoReturn", "NotRequired", "Optional", "ParamSpec",
            "Protocol", "ReadOnly", "Required", "Self", "TypeAlias", "TypeGuard", "TypeIs", "TypeVar",
            "TypeVarTuple", "TypedDict", "NamedTuple", "Union", "Unpack", "NewType",
            "Tuple", "List", "Dict", "Set", "FrozenSet", "Type", "DefaultDict", "OrderedDict", "Counter",
            "Deque", "ChainMap", "Iterable", "Iterator", "Sequence", "MutableSequence", "Mapping",
            "MutableMapping", "AbstractSet", "MutableSet", "Collection", "Container", "Awaitable",
            "Coroutine", "AsyncIterable", "AsyncIterator", "Generator", "AsyncGenerator", "Hashable",
            "Sized", "Reversible", "SupportsInt", "SupportsFloat", "SupportsIndex", "Pattern", "Match");

    private static final Set<String> BUILTIN_TYPES = Set.of(
            "int", "float", "complex", "bool", "str", "bytes", "bytearray", "memoryview", "list", "dict",
            "set", "frozenset", "tuple", "type", "object", "range", "slice");

    // Calls whose result is a type: T = TypeVar("T"), UserId = NewType("UserId", int).
    private static final Set<String> TYPE_FACTORIES = Set.of(
            "TypeVar", "ParamSpec", "TypeVarTuple", "NewType", "TypeAliasType", "NamedTuple", "TypedDict");

    private TypeLike() {
    }

    /** {@code X = <type expression>} or {@code X: TypeAlias = ...}. */
    static boolean isAliasTarget(PyTargetExpression target) {
        return isAliasTarget(target, 0);
    }

    private static boolean isAliasTarget(PyTargetExpression target, int depth) {
        if (target.getQualifier() != null || depth > MAX_DEPTH) {
            return false;
        }
        String annotation = target.getAnnotationValue();
        if (annotation != null) {
            return annotation.endsWith("TypeAlias");
        }
        PyExpression value = target.findAssignedValue();
        if (value instanceof PyCallExpression call) {
            return call.getCallee() instanceof PyReferenceExpression callee
                    && TYPE_FACTORIES.contains(callee.getReferencedName());
        }
        // `X = Foo` alone is too ambiguous for builtins (`fmt = str`), so require a "type-shaped" value.
        if (value instanceof PyReferenceExpression ref) {
            return isTypeReference(ref, depth + 1) && !BUILTIN_TYPES.contains(ref.getReferencedName());
        }
        return value != null && isTypeExpression(value, depth + 1);
    }

    /** A reference to a typing special form, an alias or a class. */
    static boolean isTypeName(PyReferenceExpression ref) {
        return isTypingName(ref) || isAliasReference(ref, 0);
    }

    private static boolean isTypeExpression(PyExpression expr, int depth) {
        if (depth > MAX_DEPTH) {
            return false;
        }
        if (expr instanceof PyParenthesizedExpression parens) {
            PyExpression inner = parens.getContainedExpression();
            return inner != null && isTypeExpression(inner, depth + 1);
        }
        if (expr instanceof PySubscriptionExpression sub) {
            return isTypeExpression(sub.getOperand(), depth + 1);
        }
        if (expr instanceof PyBinaryExpression bin) {
            if (bin.getOperator() != PyTokenTypes.OR) {
                return false;
            }
            PyExpression left = bin.getLeftExpression();
            PyExpression right = bin.getRightExpression();
            return isUnionMember(left, depth) && isUnionMember(right, depth)
                    && (isTypeExpression(left, depth + 1) || isTypeExpression(right, depth + 1));
        }
        if (expr instanceof PyReferenceExpression ref) {
            return isTypeReference(ref, depth + 1);
        }
        return false;
    }

    private static boolean isUnionMember(PyExpression expr, int depth) {
        return expr instanceof PyNoneLiteralExpression || (expr != null && isTypeExpression(expr, depth + 1));
    }

    private static boolean isTypeReference(PyReferenceExpression ref, int depth) {
        String name = ref.getReferencedName();
        if (name == null) {
            return false;
        }
        if (ref.getQualifier() == null && BUILTIN_TYPES.contains(name)) {
            return true;
        }
        if (isTypingName(ref)) {
            return true;
        }
        PsiElement resolved = resolve(ref);
        if (resolved instanceof PyClass || resolved instanceof PyTypeAliasStatement) {
            return true;
        }
        return isAliasReference(ref, depth);
    }

    private static boolean isAliasReference(PyReferenceExpression ref, int depth) {
        PsiElement resolved = resolve(ref);
        if (resolved instanceof PyTypeAliasStatement) {
            return true;
        }
        if (resolved instanceof PyTargetExpression target) {
            return isAliasTarget(target, depth + 1);
        }
        // Resolution failed or went somewhere unexpected: fall back to a top-level definition by name.
        if (resolved == null && ref.getQualifier() == null && ref.getContainingFile() instanceof PyFile file) {
            PyTargetExpression target = file.findTopLevelAttribute(ref.getReferencedName());
            return target != null && isAliasTarget(target, depth + 1);
        }
        return false;
    }

    /** {@code Annotated} imported from typing, or {@code typing.Annotated} / {@code t.Annotated}. */
    private static boolean isTypingName(PyReferenceExpression ref) {
        String name = ref.getReferencedName();
        PsiFile psiFile = ref.getContainingFile();
        if (name == null || !(psiFile instanceof PyFile file)) {
            return false;
        }
        PyExpression qualifier = ref.getQualifier();
        if (qualifier == null) {
            return isImportedFromTyping(file, name);
        }
        if (qualifier instanceof PyReferenceExpression q && q.getQualifier() == null && SPECIAL_FORMS.contains(name)) {
            return isTypingModuleName(file, q.getReferencedName());
        }
        return false;
    }

    private static boolean isImportedFromTyping(PyFile file, String visibleName) {
        for (PyFromImportStatement statement : file.getFromImports()) {
            QualifiedName source = statement.getImportSourceQName();
            if (source == null || !TYPING_MODULES.contains(source.toString())) {
                continue;
            }
            if (statement.isStarImport() && SPECIAL_FORMS.contains(visibleName)) {
                return true;
            }
            for (PyImportElement element : statement.getImportElements()) {
                QualifiedName imported = element.getImportedQName();
                if (visibleName.equals(element.getVisibleName()) && imported != null
                        && SPECIAL_FORMS.contains(imported.getLastComponent())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isTypingModuleName(PyFile file, String visibleName) {
        if (visibleName == null) {
            return false;
        }
        for (PyImportElement element : file.getImportTargets()) {
            QualifiedName imported = element.getImportedQName();
            if (imported != null && TYPING_MODULES.contains(imported.toString())
                    && visibleName.equals(element.getVisibleName())) {
                return true;
            }
        }
        return false;
    }

    private static PsiElement resolve(PyReferenceExpression ref) {
        PsiReference reference = ref.getReference();
        return reference == null ? null : reference.resolve();
    }
}
