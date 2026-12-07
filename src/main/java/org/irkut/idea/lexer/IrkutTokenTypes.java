package org.irkut.idea.lexer;

import com.intellij.psi.tree.IElementType;
import com.intellij.psi.tree.TokenSet;
import org.irkut.idea.lang.IrkutLanguage;
import org.jetbrains.annotations.NotNull;

public final class IrkutTokenTypes {
    public static final IElementType IDENTIFIER = new Kind("IDENTIFIER");
    public static final IElementType KEYWORD = new Kind("KEYWORD");
    public static final IElementType BUILTIN = new Kind("BUILTIN_FUNCTION");
    public static final IElementType TYPE = new Kind("TYPE");
    public static final IElementType MODIFIER = new Kind("MODIFIER");
    public static final IElementType LITERAL = new Kind("LITERAL");
    public static final IElementType NUMBER = new Kind("NUMBER");
    public static final IElementType CHARACTER = new Kind("CHARACTER");
    public static final IElementType STRING = new Kind("STRING");
    public static final IElementType INTERPOLATED_STRING = new Kind("INTERPOLATED_STRING");
    public static final IElementType LINE_COMMENT = new Kind("LINE_COMMENT");
    public static final IElementType BLOCK_COMMENT = new Kind("BLOCK_COMMENT");
    public static final IElementType OPERATOR = new Kind("OPERATOR");
    public static final IElementType PUNCTUATION = new Kind("PUNCTUATION");
    public static final IElementType LPAREN = new Kind("LPAREN");
    public static final IElementType RPAREN = new Kind("RPAREN");
    public static final IElementType LBRACE = new Kind("LBRACE");
    public static final IElementType RBRACE = new Kind("RBRACE");
    public static final IElementType LBRACKET = new Kind("LBRACKET");
    public static final IElementType RBRACKET = new Kind("RBRACKET");
    public static final TokenSet COMMENTS = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT);
    public static final TokenSet STRINGS = TokenSet.create(STRING, INTERPOLATED_STRING, CHARACTER);

    private IrkutTokenTypes() {
    }

    private static final class Kind extends IElementType {
        private Kind(@NotNull String name) {
            super(name, IrkutLanguage.INSTANCE);
        }
    }
}
