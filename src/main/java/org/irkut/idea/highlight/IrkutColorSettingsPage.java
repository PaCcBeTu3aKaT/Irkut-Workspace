package org.irkut.idea.highlight;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighter;
import com.intellij.openapi.options.colors.AttributesDescriptor;
import com.intellij.openapi.options.colors.ColorDescriptor;
import com.intellij.openapi.options.colors.ColorSettingsPage;
import org.irkut.idea.ui.IrkutIcons;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Icon;
import java.util.Map;

public final class IrkutColorSettingsPage implements ColorSettingsPage {
    private static AttributesDescriptor[] attributes() { return new AttributesDescriptor[]{
            new AttributesDescriptor(IrkutBundle.message("color.0"), IrkutSyntaxHighlighter.KEYWORD),
            new AttributesDescriptor(IrkutBundle.message("color.1"), IrkutSyntaxHighlighter.TYPE),
            new AttributesDescriptor(IrkutBundle.message("color.2"), IrkutSyntaxHighlighter.BUILTIN),
            new AttributesDescriptor(IrkutBundle.message("color.3"), IrkutSyntaxHighlighter.MODIFIER),
            new AttributesDescriptor(IrkutBundle.message("color.4"), IrkutSyntaxHighlighter.LITERAL),
            new AttributesDescriptor(IrkutBundle.message("color.5"), IrkutSyntaxHighlighter.NUMBER),
            new AttributesDescriptor(IrkutBundle.message("color.6"), IrkutSyntaxHighlighter.STRING),
            new AttributesDescriptor(IrkutBundle.message("color.7"), IrkutSyntaxHighlighter.COMMENT),
            new AttributesDescriptor(IrkutBundle.message("color.8"), IrkutSyntaxHighlighter.OPERATOR),
            new AttributesDescriptor(IrkutBundle.message("color.9"), IrkutSyntaxHighlighter.CLASS_DECLARATION),
            new AttributesDescriptor(IrkutBundle.message("color.10"), IrkutSyntaxHighlighter.CLASS_REFERENCE),
            new AttributesDescriptor(IrkutBundle.message("color.11"), IrkutSyntaxHighlighter.METHOD_DECLARATION),
            new AttributesDescriptor(IrkutBundle.message("color.12"), IrkutSyntaxHighlighter.METHOD_CALL),
            new AttributesDescriptor(IrkutBundle.message("color.13"), IrkutSyntaxHighlighter.FIELD),
            new AttributesDescriptor(IrkutBundle.message("color.14"), IrkutSyntaxHighlighter.VARIABLE),
            new AttributesDescriptor(IrkutBundle.message("color.15"), IrkutSyntaxHighlighter.PARAMETER)
    }; }

    @Override
    public @Nullable Icon getIcon() {
        return IrkutIcons.FILE;
    }

    @Override
    public @NotNull SyntaxHighlighter getHighlighter() {
        return new IrkutSyntaxHighlighter();
    }

    @Override
    public @NotNull String getDemoText() {
        return """
                модуль игра
                подключить java.util.ArrayList

                ### Пример класса ###
                класс Игрок {
                    свойство здоровье целое32 перем = 100

                    функция удар(урон целое32) {
                        если урон > 0 {
                            здоровье -= урон
                        }
                    }
                }

                пусть игрок = новый Игрок()
                игрок.удар(25)
                вывести(ф"Здоровье: {игрок.здоровье}")
                """;
    }

    @Override
    public @Nullable Map<String, TextAttributesKey> getAdditionalHighlightingTagToDescriptorMap() {
        return null;
    }

    @Override
    public AttributesDescriptor @NotNull [] getAttributeDescriptors() {
        return attributes();
    }

    @Override
    public ColorDescriptor @NotNull [] getColorDescriptors() {
        return ColorDescriptor.EMPTY_ARRAY;
    }

    @Override
    public @NotNull String getDisplayName() {
        return "Irkut";
    }
}
