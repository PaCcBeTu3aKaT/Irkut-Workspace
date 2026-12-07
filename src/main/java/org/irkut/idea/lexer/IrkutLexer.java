package org.irkut.idea.lexer;

import com.intellij.lexer.LexerBase;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.Normalizer;
import java.util.Set;

public final class IrkutLexer extends LexerBase {
    public static final Set<String> KEYWORDS = Set.of(
            "модуль", "подключить", "класс", "интерфейс", "перечисление", "выбор", "наследует", "реализует",
            "функция", "вернуть", "пусть", "перем", "свойство", "создать", "это", "родитель", "новый", "если", "иначе", "инес", "иначеесли",
            "пока", "для", "прервать", "продолжить", "попробовать", "поймать",
            "наконец", "выбросить", "использовать", "где", "и", "или", "не"
    );
    public static final Set<String> MODIFIERS = Set.of(
            "внутренний", "абстрактный", "абстрактная", "абстрактное",
            "окончательный", "окончательная", "окончательное", "переопределить",
            "публичный", "публичная", "публичное", "приватный", "приватная", "приватное",
            "защищённый", "защищённая", "защищённое", "общий", "статический"
    );
    public static final Set<String> TYPES = Set.of(
            "байт", "целое16", "символ", "целое32", "целое64", "дробное32", "дробное64", "логическое",
            "строка", "ничего"
    );
    public static final Set<String> BUILTINS = Set.of("вывести");
    public static final Set<String> LITERALS = Set.of("истина", "ложь", "пусто");
    private static final String[] COMPOUND = {
            "!==", "===", "?.", "??", "//", "=>", "->", "<=", ">=", "==", "!=",
            "..", "::", "+=", "-=", "*=", "/=", "|=", "&=", "^=", "&&", "||"
    };

    private CharSequence buffer = "";
    private int start;
    private int end;
    private int offset;
    private int tokenStart;
    private int tokenEnd;
    private IElementType tokenType;

    @Override
    public void start(@NotNull CharSequence buffer, int startOffset, int endOffset, int initialState) {
        this.buffer = buffer;
        this.start = startOffset;
        this.end = endOffset;
        this.offset = startOffset;
        locate();
    }

    @Override
    public int getState() {
        return 0;
    }

    @Override
    public @Nullable IElementType getTokenType() {
        return tokenType;
    }

    @Override
    public int getTokenStart() {
        return tokenStart;
    }

    @Override
    public int getTokenEnd() {
        return tokenEnd;
    }

    @Override
    public void advance() {
        offset = tokenEnd;
        locate();
    }

    @Override
    public @NotNull CharSequence getBufferSequence() {
        return buffer;
    }

    @Override
    public int getBufferEnd() {
        return end;
    }

    private void locate() {
        tokenStart = offset;
        if (offset >= end) {
            tokenEnd = end;
            tokenType = null;
            return;
        }
        char c = buffer.charAt(offset);
        if (Character.isWhitespace(c)) {
            do {
                offset++;
            } while (offset < end && Character.isWhitespace(buffer.charAt(offset)));
            tokenType = TokenType.WHITE_SPACE;
        } else if (matches("###")) {
            offset += 3;
            while (offset < end && !matchesAt(offset, "###")) {
                offset++;
            }
            if (matchesAt(offset, "###")) offset += 3;
            tokenType = IrkutTokenTypes.BLOCK_COMMENT;
        } else if (c == '#') {
            while (offset < end && buffer.charAt(offset) != '\r' && buffer.charAt(offset) != '\n') offset++;
            tokenType = IrkutTokenTypes.LINE_COMMENT;
        } else if (c == '"' || (c == 'ф' && offset + 1 < end && buffer.charAt(offset + 1) == '"')) {
            boolean interpolated = c == 'ф';
            if (interpolated) offset++;
            boolean triple = matchesAt(offset, "\"\"\"");
            offset += triple ? 3 : 1;
            int interpolationDepth = 0;
            boolean expressionString = false;
            boolean expressionEscaped = false;
            while (offset < end) {
                char current = buffer.charAt(offset);
                if (interpolated && interpolationDepth > 0) {
                    if (expressionString) {
                        if (expressionEscaped) expressionEscaped = false;
                        else if (current == '\\') expressionEscaped = true;
                        else if (current == '"') expressionString = false;
                    } else if (current == '"') {
                        expressionString = true;
                    } else if (current == '{') {
                        interpolationDepth++;
                    } else if (current == '}') {
                        interpolationDepth--;
                    }
                    offset++;
                } else if (interpolated && (matchesAt(offset, "{{") || matchesAt(offset, "}}"))) {
                    offset += 2;
                } else if (interpolated && current == '{') {
                    interpolationDepth = 1;
                    offset++;
                } else if (current == '\\') {
                    offset = Math.min(end, offset + 2);
                } else if (triple && matchesAt(offset, "\"\"\"")) {
                    offset += 3;
                    break;
                } else if (!triple && current == '"') {
                    offset++;
                    break;
                } else if (!triple && (current == '\n' || current == '\r')) {
                    break;
                } else {
                    offset++;
                }
            }
            tokenType = interpolated ? IrkutTokenTypes.INTERPOLATED_STRING : IrkutTokenTypes.STRING;
        } else if (c == '\'') {
            offset++;
            boolean escaped = false;
            while (offset < end) {
                char current = buffer.charAt(offset);
                if (current == '\n' || current == '\r') break;
                offset++;
                if (escaped) escaped = false;
                else if (current == '\\') escaped = true;
                else if (current == '\'') break;
            }
            tokenType = IrkutTokenTypes.CHARACTER;
        } else if (Character.isUnicodeIdentifierStart(Character.codePointAt(buffer, offset)) || c == '_') {
            int codePoint = Character.codePointAt(buffer, offset);
            offset += Character.charCount(codePoint);
            while (offset < end) {
                codePoint = Character.codePointAt(buffer, offset);
                if (!Character.isUnicodeIdentifierPart(codePoint) && codePoint != '_') break;
                offset += Character.charCount(codePoint);
            }
            String word = Normalizer.normalize(buffer.subSequence(tokenStart, offset).toString(), Normalizer.Form.NFC);
            if (KEYWORDS.contains(word)) tokenType = IrkutTokenTypes.KEYWORD;
            else if (MODIFIERS.contains(word)) tokenType = IrkutTokenTypes.MODIFIER;
            else if (TYPES.contains(word)) tokenType = IrkutTokenTypes.TYPE;
            else if (LITERALS.contains(word)) tokenType = IrkutTokenTypes.LITERAL;
            else if (BUILTINS.contains(word)) tokenType = IrkutTokenTypes.BUILTIN;
            else tokenType = IrkutTokenTypes.IDENTIFIER;
        } else if (c >= '0' && c <= '9') {
            if (matchesAt(offset, "0x") || matchesAt(offset, "0X")) {
                offset += 2;
                while (offset < end && (Character.digit(buffer.charAt(offset), 16) >= 0 || buffer.charAt(offset) == '_')) offset++;
            } else if (matchesAt(offset, "0b") || matchesAt(offset, "0B")) {
                offset += 2;
                while (offset < end && (buffer.charAt(offset) == '0' || buffer.charAt(offset) == '1' || buffer.charAt(offset) == '_')) offset++;
            } else {
                while (offset < end && (Character.isDigit(buffer.charAt(offset)) || buffer.charAt(offset) == '_')) offset++;
                if (offset < end && buffer.charAt(offset) == '.' && !matchesAt(offset, "..")) {
                    offset++;
                    while (offset < end && (Character.isDigit(buffer.charAt(offset)) || buffer.charAt(offset) == '_')) offset++;
                }
                if (offset < end && (buffer.charAt(offset) == 'e' || buffer.charAt(offset) == 'E')) {
                    offset++;
                    if (offset < end && (buffer.charAt(offset) == '+' || buffer.charAt(offset) == '-')) offset++;
                    while (offset < end && (Character.isDigit(buffer.charAt(offset)) || buffer.charAt(offset) == '_')) offset++;
                }
                if (offset < end && (buffer.charAt(offset) == 'f' || buffer.charAt(offset) == 'F')
                        && (offset + 1 == end || !Character.isUnicodeIdentifierPart(Character.codePointAt(buffer, offset + 1)))) offset++;
            }
            tokenType = IrkutTokenTypes.NUMBER;
        } else {
            String compound = null;
            for (String operator : COMPOUND) {
                if (matches(operator)) {
                    compound = operator;
                    break;
                }
            }
            if (compound != null) {
                offset += compound.length();
                tokenType = IrkutTokenTypes.OPERATOR;
            } else {
                offset++;
                switch (c) {
                    case '(' -> tokenType = IrkutTokenTypes.LPAREN;
                    case ')' -> tokenType = IrkutTokenTypes.RPAREN;
                    case '{' -> tokenType = IrkutTokenTypes.LBRACE;
                    case '}' -> tokenType = IrkutTokenTypes.RBRACE;
                    case '[' -> tokenType = IrkutTokenTypes.LBRACKET;
                    case ']' -> tokenType = IrkutTokenTypes.RBRACKET;
                    default -> {
                        if (";:,".indexOf(c) >= 0) tokenType = IrkutTokenTypes.PUNCTUATION;
                        else if ("+-*/%=<>.!?@|&^~".indexOf(c) >= 0) tokenType = IrkutTokenTypes.OPERATOR;
                        else tokenType = TokenType.BAD_CHARACTER;
                    }
                }
            }
        }
        tokenEnd = offset;
    }

    private boolean matches(String value) {
        return matchesAt(offset, value);
    }

    private boolean matchesAt(int index, String value) {
        if (index < start || index + value.length() > end) return false;
        for (int i = 0; i < value.length(); i++) {
            if (buffer.charAt(index + i) != value.charAt(i)) return false;
        }
        return true;
    }
}
