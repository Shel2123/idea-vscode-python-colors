package io.github.shel2123.vscodepy;

import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighter;
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory;
import com.intellij.openapi.options.colors.AttributesDescriptor;
import com.intellij.openapi.options.colors.ColorDescriptor;
import com.intellij.openapi.options.colors.ColorSettingsPage;
import com.jetbrains.python.PythonLanguage;
import java.util.Map;
import javax.swing.Icon;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Settings | Editor | Color Scheme | Python (VS Code extras). */
public final class VsCodePyColorSettingsPage implements ColorSettingsPage {

    private static final AttributesDescriptor[] DESCRIPTORS = {
        new AttributesDescriptor("Type alias / typing special form", VsCodePyAnnotator.TYPE_ALIAS),
        new AttributesDescriptor("Constant (ALL_CAPS)", VsCodePyAnnotator.CONSTANT),
        new AttributesDescriptor("'type' keyword", VsCodePyAnnotator.TYPE_KEYWORD),
        new AttributesDescriptor("Variable / attribute", VsCodePyAnnotator.VARIABLE),
        new AttributesDescriptor("Route path parameter", VsCodePyAnnotator.PATH_PARAMETER),
    };

    private static final Map<String, TextAttributesKey> TAGS = Map.of(
            "alias", VsCodePyAnnotator.TYPE_ALIAS,
            "const", VsCodePyAnnotator.CONSTANT,
            "kw", VsCodePyAnnotator.TYPE_KEYWORD,
            "var", VsCodePyAnnotator.VARIABLE,
            "path", VsCodePyAnnotator.PATH_PARAMETER);

    @Override
    public @Nullable Icon getIcon() {
        return null;
    }

    @Override
    public @NotNull SyntaxHighlighter getHighlighter() {
        return SyntaxHighlighterFactory.getSyntaxHighlighter(PythonLanguage.INSTANCE, null, null);
    }

    @Override
    public @NotNull String getDemoText() {
        return """
                <const>MAX_USERS</const> = 100

                <kw>type</kw> <alias>UserId</alias> = int
                <alias>Name</alias> = <alias>Annotated</alias>[str, "user name"]
                <var>app</var> = <var>settings</var>.<var>debug</var>


                @app.get("/users/<path>{user_id}</path>")
                def get(user_id: <alias>UserId</alias>) -> int:
                    return min(user_id, <const>MAX_USERS</const>)
                """;
    }

    @Override
    public @Nullable Map<String, TextAttributesKey> getAdditionalHighlightingTagToDescriptorMap() {
        return TAGS;
    }

    @Override
    public AttributesDescriptor @NotNull [] getAttributeDescriptors() {
        return DESCRIPTORS;
    }

    @Override
    public ColorDescriptor @NotNull [] getColorDescriptors() {
        return ColorDescriptor.EMPTY_ARRAY;
    }

    @Override
    public @NotNull String getDisplayName() {
        return "Python (VS Code extras)";
    }
}
