package org.irkut.idea.highlight;

import com.intellij.lexer.Lexer;
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.HighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;

public final class IrkutSyntaxHighlighter extends SyntaxHighlighterBase {
    public static final TextAttributesKey KEYWORD = TextAttributesKey.createTextAttributesKey(
            "IRKUT_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD);
    public static final TextAttributesKey BUILTIN = TextAttributesKey.createTextAttributesKey(
            "IRKUT_BUILTIN", DefaultLanguageHighlighterColors.KEYWORD);
    public static final TextAttributesKey TYPE = TextAttributesKey.createTextAttributesKey(
            "IRKUT_TYPE", DefaultLanguageHighlighterColors.CLASS_NAME);
    public static final TextAttributesKey MODIFIER = TextAttributesKey.createTextAttributesKey(
            "IRKUT_MODIFIER", DefaultLanguageHighlighterColors.KEYWORD);
    public static final TextAttributesKey NUMBER = TextAttributesKey.createTextAttributesKey(
            "IRKUT_NUMBER", DefaultLanguageHighlighterColors.NUMBER);
    public static final TextAttributesKey STRING = TextAttributesKey.createTextAttributesKey(
            "IRKUT_STRING", DefaultLanguageHighlighterColors.STRING);
    public static final TextAttributesKey COMMENT = TextAttributesKey.createTextAttributesKey(
            "IRKUT_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT);
    public static final TextAttributesKey LITERAL = TextAttributesKey.createTextAttributesKey(
            "IRKUT_LITERAL", DefaultLanguageHighlighterColors.KEYWORD);
    public static final TextAttributesKey OPERATOR = TextAttributesKey.createTextAttributesKey(
            "IRKUT_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN);
    public static final TextAttributesKey BAD = TextAttributesKey.createTextAttributesKey(
            "IRKUT_BAD", HighlighterColors.BAD_CHARACTER);

    public static final TextAttributesKey CLASS_DECLARATION = TextAttributesKey.createTextAttributesKey(
            "IRKUT_CLASS_DECLARATION", DefaultLanguageHighlighterColors.CLASS_NAME);
    public static final TextAttributesKey CLASS_REFERENCE = TextAttributesKey.createTextAttributesKey(
            "IRKUT_CLASS_REFERENCE", DefaultLanguageHighlighterColors.CLASS_REFERENCE);
    public static final TextAttributesKey METHOD_DECLARATION = TextAttributesKey.createTextAttributesKey(
            "IRKUT_METHOD_DECLARATION", DefaultLanguageHighlighterColors.FUNCTION_DECLARATION);
    public static final TextAttributesKey METHOD_CALL = TextAttributesKey.createTextAttributesKey(
            "IRKUT_METHOD_CALL", DefaultLanguageHighlighterColors.FUNCTION_CALL);
    public static final TextAttributesKey FIELD = TextAttributesKey.createTextAttributesKey(
            "IRKUT_FIELD", DefaultLanguageHighlighterColors.INSTANCE_FIELD);
    public static final TextAttributesKey VARIABLE = TextAttributesKey.createTextAttributesKey(
            "IRKUT_VARIABLE", DefaultLanguageHighlighterColors.LOCAL_VARIABLE);
    public static final TextAttributesKey PARAMETER = TextAttributesKey.createTextAttributesKey(
            "IRKUT_PARAMETER", DefaultLanguageHighlighterColors.PARAMETER);

    private static final TextAttributesKey[] EMPTY = {};

    @Override
    public @NotNull Lexer getHighlightingLexer() {
        return new IrkutLexer();
    }

    @Override
    public TextAttributesKey @NotNull [] getTokenHighlights(IElementType type) {
        if (type == IrkutTokenTypes.KEYWORD) return pack(KEYWORD);
        if (type == IrkutTokenTypes.MODIFIER) return pack(MODIFIER);
        if (type == IrkutTokenTypes.BUILTIN) return pack(BUILTIN);
        if (type == IrkutTokenTypes.TYPE) return pack(TYPE);
        if (type == IrkutTokenTypes.LITERAL) return pack(LITERAL);
        if (type == IrkutTokenTypes.NUMBER) return pack(NUMBER);
        if (type == IrkutTokenTypes.CHARACTER || type == IrkutTokenTypes.STRING || type == IrkutTokenTypes.INTERPOLATED_STRING) return pack(STRING);
        if (type == IrkutTokenTypes.LINE_COMMENT || type == IrkutTokenTypes.BLOCK_COMMENT) return pack(COMMENT);
        if (type == IrkutTokenTypes.OPERATOR) return pack(OPERATOR);
        if (type == TokenType.BAD_CHARACTER) return pack(BAD);
        return EMPTY;
    }
}
