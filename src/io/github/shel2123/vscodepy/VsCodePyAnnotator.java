package io.github.shel2123.vscodepy;

import com.intellij.lang.ASTNode;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import com.jetbrains.python.PyTokenTypes;
import com.intellij.psi.util.PsiTreeUtil;
import com.jetbrains.python.psi.PyArgumentList;
import com.jetbrains.python.psi.PyCallExpression;
import com.jetbrains.python.psi.PyDecorator;
import com.jetbrains.python.psi.PyImportStatementBase;
import com.jetbrains.python.psi.PyKeywordArgument;
import com.jetbrains.python.psi.PyNamedParameter;
import com.jetbrains.python.psi.PyReferenceExpression;
import com.jetbrains.python.psi.PyStringElement;
import com.jetbrains.python.psi.PyStringLiteralExpression;
import com.jetbrains.python.psi.PyTargetExpression;
import com.jetbrains.python.psi.PyTypeAliasStatement;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;

/** Adds VS Code (Pylance/Pyrefly) style highlighting: type-like names, ALL_CAPS constants, variables. */
public final class VsCodePyAnnotator implements Annotator {

    // Everything that denotes a type but is not a class: aliases, typing special forms, TypeVars.
    public static final TextAttributesKey TYPE_ALIAS = TextAttributesKey.createTextAttributesKey(
            "VSCPY.TYPE_ALIAS", DefaultLanguageHighlighterColors.CLASS_REFERENCE);

    public static final TextAttributesKey CONSTANT = TextAttributesKey.createTextAttributesKey(
            "VSCPY.CONSTANT", DefaultLanguageHighlighterColors.CONSTANT);

    // IntelliJ leaves module-level variables and attributes as plain text; VS Code paints them as variables.
    public static final TextAttributesKey VARIABLE = TextAttributesKey.createTextAttributesKey(
            "VSCPY.VARIABLE", DefaultLanguageHighlighterColors.GLOBAL_VARIABLE);

    public static final TextAttributesKey TYPE_KEYWORD = TextAttributesKey.createTextAttributesKey(
            "VSCPY.TYPE_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD);

    // {user_id} in @app.get("/users/{user_id}"): VS Code paints format placeholders keyword blue.
    public static final TextAttributesKey PATH_PARAMETER = TextAttributesKey.createTextAttributesKey(
            "VSCPY.PATH_PARAMETER", DefaultLanguageHighlighterColors.KEYWORD);

    private static final Set<String> ROUTE_DECORATORS = Set.of(
            "get", "post", "put", "patch", "delete", "head", "options", "trace", "api_route", "route", "websocket");

    // Calls whose prefix= argument is a route path: APIRouter(prefix=...), app.include_router(r, prefix=...).
    private static final Set<String> PREFIX_CALLS = Set.of("APIRouter", "include_router");

    // {name} or {name:converter}, e.g. {file_path:path}.
    private static final Pattern PATH_PLACEHOLDER = Pattern.compile("\\{[A-Za-z_]\\w*(?::[A-Za-z_]\\w*)?}");

    // Pylance treats ALL_CAPS names as constants. Single letters are skipped: they are usually TypeVars.
    private static final Pattern CONSTANT_NAME = Pattern.compile("_*[A-Z][A-Z0-9_]+");

    @Override
    public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (element instanceof PyTypeAliasStatement alias) {
            annotateAlias(alias, holder);
        } else if (element instanceof PyTargetExpression target) {
            paint(holder, target.getNameIdentifier(), classifyTarget(target));
        } else if (element instanceof PyReferenceExpression ref) {
            annotateReference(ref, holder);
        } else if (element instanceof PyStringLiteralExpression literal
                && (isRoutePath(literal) || isRouterPrefix(literal))) {
            annotatePathParameters(literal, holder);
        }
    }

    /** The first positional or the {@code path=} argument of a route decorator. */
    private static boolean isRoutePath(PyStringLiteralExpression literal) {
        PsiElement argument = literal;
        if (literal.getParent() instanceof PyKeywordArgument keyword) {
            if (!"path".equals(keyword.getKeyword())) {
                return false;
            }
            argument = keyword;
        }
        if (!(argument.getParent() instanceof PyArgumentList arguments)
                || !(arguments.getParent() instanceof PyCallExpression call)
                || !(call.getCallee() instanceof PyReferenceExpression callee)) {
            return false;
        }
        // `@app.get("/")` is a PyDecorator wrapping a PyCallExpression, which owns the arguments.
        if (!(call instanceof PyDecorator) && !(call.getParent() instanceof PyDecorator)) {
            return false;
        }
        String method = callee.getReferencedName();
        if (callee.getQualifier() == null || method == null || !ROUTE_DECORATORS.contains(method)) {
            return false;
        }
        return argument instanceof PyKeywordArgument || arguments.getArguments()[0] == argument;
    }

    /** The {@code prefix=} argument of {@code APIRouter(...)} or {@code include_router(...)}. */
    private static boolean isRouterPrefix(PyStringLiteralExpression literal) {
        return literal.getParent() instanceof PyKeywordArgument keyword
                && "prefix".equals(keyword.getKeyword())
                && keyword.getParent() instanceof PyArgumentList arguments
                && arguments.getParent() instanceof PyCallExpression call
                && call.getCallee() instanceof PyReferenceExpression callee
                && callee.getReferencedName() != null
                && PREFIX_CALLS.contains(callee.getReferencedName());
    }

    private static void annotatePathParameters(PyStringLiteralExpression literal, AnnotationHolder holder) {
        for (PyStringElement part : literal.getStringElements()) {
            // Braces in an f-string are Python expressions, not path parameters.
            if (part.isFormatted()) {
                continue;
            }
            int start = part.getTextRange().getStartOffset();
            Matcher matcher = PATH_PLACEHOLDER.matcher(part.getText());
            while (matcher.find()) {
                holder.newSilentAnnotation(HighlightSeverity.TEXT_ATTRIBUTES)
                        .range(new TextRange(start + matcher.start(), start + matcher.end()))
                        .textAttributes(PATH_PARAMETER)
                        .create();
            }
        }
    }

    private static void annotateAlias(PyTypeAliasStatement alias, AnnotationHolder holder) {
        paint(holder, alias.getNameIdentifier(), TYPE_ALIAS);
        ASTNode keyword = alias.getNode().findChildByType(PyTokenTypes.TYPE_KEYWORD);
        if (keyword == null) {
            PsiElement first = alias.getFirstChild();
            if (first != null && "type".equals(first.getText())) {
                paint(holder, first, TYPE_KEYWORD);
            }
        } else {
            paint(holder, keyword.getPsi(), TYPE_KEYWORD);
        }
    }

    private static void annotateReference(PyReferenceExpression ref, AnnotationHolder holder) {
        String name = ref.getReferencedName();
        ASTNode nameNode = ref.getNameElement();
        if (name == null || name.isEmpty() || nameNode == null) {
            return;
        }
        // Import lines are painted by the theme; painting them here could hide "unused import" graying.
        if (PsiTreeUtil.getParentOfType(ref, PyImportStatementBase.class) != null) {
            return;
        }
        if (TypeLike.isTypeName(ref)) {
            paint(holder, nameNode.getPsi(), TYPE_ALIAS);
            return;
        }
        if (isConstantName(name)) {
            paint(holder, nameNode.getPsi(), CONSTANT);
            return;
        }
        PsiReference reference = ref.getReference();
        PsiElement resolved = reference == null ? null : reference.resolve();
        if (resolved instanceof PyTargetExpression
                || (resolved instanceof PyNamedParameter param && !param.isSelf())) {
            paint(holder, nameNode.getPsi(), VARIABLE);
        }
    }

    private static TextAttributesKey classifyTarget(PyTargetExpression target) {
        if (TypeLike.isAliasTarget(target)) {
            return TYPE_ALIAS;
        }
        boolean constant = target.getQualifier() == null && isConstantName(target.getName());
        return constant ? CONSTANT : VARIABLE;
    }

    private static boolean isConstantName(String name) {
        return name != null && CONSTANT_NAME.matcher(name).matches();
    }

    private static void paint(AnnotationHolder holder, PsiElement element, TextAttributesKey key) {
        if (element == null || element.getTextLength() == 0) {
            return;
        }
        // INFORMATION lands on layer 3000, the same as the VSCode theme's own annotator, so the winner
        // would depend on run order. TEXT_ATTRIBUTES lands on 3750: above the theme, below warnings.
        // Variables stay on 3000 so they do not hide "unused symbol" graying (weak warnings, 3750).
        HighlightSeverity severity = key == VARIABLE ? HighlightSeverity.INFORMATION : HighlightSeverity.TEXT_ATTRIBUTES;
        holder.newSilentAnnotation(severity)
                .range(element)
                .textAttributes(key)
                .create();
    }
}
