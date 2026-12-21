package io.github.shel2123.vscodepy;

import com.intellij.lang.ASTNode;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import com.jetbrains.python.PyTokenTypes;
import com.intellij.psi.util.PsiTreeUtil;
import com.jetbrains.python.psi.PyImportStatementBase;
import com.jetbrains.python.psi.PyNamedParameter;
import com.jetbrains.python.psi.PyReferenceExpression;
import com.jetbrains.python.psi.PyTargetExpression;
import com.jetbrains.python.psi.PyTypeAliasStatement;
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
