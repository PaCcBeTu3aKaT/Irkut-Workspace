package org.irkut.idea;

import com.intellij.lexer.Lexer;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public final class IrkutLexerTest {
    @Test
    public void classAndFunctionHaveStableTokenRanges() {
        String code = "класс Игрок {\n  функция удар(а целое32) { вывести(а + 42) }\n}";
        List<TokenInfo> tokens = tokenize(code);
        assertContains(tokens, "класс", IrkutTokenTypes.KEYWORD);
        assertContains(tokens, "Игрок", IrkutTokenTypes.IDENTIFIER);
        assertContains(tokens, "функция", IrkutTokenTypes.KEYWORD);
        assertContains(tokens, "целое32", IrkutTokenTypes.TYPE);
        assertContains(tokens, "вывести", IrkutTokenTypes.BUILTIN);
        assertContains(tokens, "42", IrkutTokenTypes.NUMBER);
        assertEquals(code.length(), tokens.get(tokens.size() - 1).end);
        int end = 0;
        for (TokenInfo token : tokens) {
            assertEquals(end, token.start);
            assertTrue(token.end > token.start);
            end = token.end;
        }
    }

    @Test
    public void releaseTypesAndContextualNames() {
        List<TokenInfo> tokens = tokenize("целое32 целое64 дробное32 дробное64 целое длинное дробное число получить");
        for (String type : List.of("целое32", "целое64", "дробное32", "дробное64")) assertContains(tokens, type, IrkutTokenTypes.TYPE);
        for (String name : List.of("целое", "длинное", "дробное", "число", "получить")) assertContains(tokens, name, IrkutTokenTypes.IDENTIFIER);
    }

    @Test
    public void irkut2Tokens() {
        var tokens = tokenize("байт целое16 символ 'А' 2.5f перечисление выбор Math::abs | & ^ ~");
        for (String name : List.of("байт", "целое16", "символ")) assertContains(tokens, name, IrkutTokenTypes.TYPE);
        assertContains(tokens, "'А'", IrkutTokenTypes.CHARACTER);
        assertContains(tokens, "2.5f", IrkutTokenTypes.NUMBER);
        assertContains(tokens, "перечисление", IrkutTokenTypes.KEYWORD);
        assertContains(tokens, "выбор", IrkutTokenTypes.KEYWORD);
        assertContains(tokens, "::", IrkutTokenTypes.OPERATOR);
        for (String op : List.of("|", "&", "^", "~")) assertContains(tokens, op, IrkutTokenTypes.OPERATOR);
    }

    @Test
    public void commentsStringsAndOperatorsRemainDistinct() {
        String code = "# строка\n### много\nстрок ###\nф\"Здоровье: {игрок.здоровье}\"\n" +
                "\"\"\"Две\nстроки\"\"\"\n1..3 ?? пусто // 2";
        List<TokenInfo> tokens = tokenize(code);
        assertContains(tokens, "# строка", IrkutTokenTypes.LINE_COMMENT);
        assertContains(tokens, "### много\nстрок ###", IrkutTokenTypes.BLOCK_COMMENT);
        assertContains(tokens, "ф\"Здоровье: {игрок.здоровье}\"", IrkutTokenTypes.INTERPOLATED_STRING);
        assertContains(tokens, "\"\"\"Две\nстроки\"\"\"", IrkutTokenTypes.STRING);
        assertContains(tokens, "..", IrkutTokenTypes.OPERATOR);
        assertContains(tokens, "??", IrkutTokenTypes.OPERATOR);
        assertContains(tokens, "//", IrkutTokenTypes.OPERATOR);
        assertContains(tokens, "пусто", IrkutTokenTypes.LITERAL);
        List<TokenInfo> nested = tokenize("вывести(ф\"{{поле}}: {\"Иркут\"}\")");
        assertContains(nested, "ф\"{{поле}}: {\"Иркут\"}\"", IrkutTokenTypes.INTERPOLATED_STRING);
    }

    @Test
    public void incompleteCodeAndUnicodeDoNotCrash() {
        String code = "внутренний класс Ёж {\n  пусть " + new String(Character.toChars(0x10348)) + " = ф\"незакрытая\n  ### тест";
        List<TokenInfo> tokens = tokenize(code);
        assertContains(tokens, "внутренний", IrkutTokenTypes.MODIFIER);
        assertContains(tokens, "Ёж", IrkutTokenTypes.IDENTIFIER);
        assertContains(tokens, new String(Character.toChars(0x10348)), IrkutTokenTypes.IDENTIFIER);
        assertContains(tokens, "### тест", IrkutTokenTypes.BLOCK_COMMENT);
    }

    @Test
    public void decomposedUnicodeKeywordIsRecognized() {
        assertContains(tokenize("защищ\u0435\u0308нный"), "защищ\u0435\u0308нный", IrkutTokenTypes.MODIFIER);
    }

    @Test
    public void pairedBracesUseDistinctTokenTypes() {
        List<TokenInfo> tokens = tokenize("вывести((1 + 2), [3], {4})");
        assertContains(tokens, "(", IrkutTokenTypes.LPAREN);
        assertContains(tokens, ")", IrkutTokenTypes.RPAREN);
        assertContains(tokens, "[", IrkutTokenTypes.LBRACKET);
        assertContains(tokens, "]", IrkutTokenTypes.RBRACKET);
        assertContains(tokens, "{", IrkutTokenTypes.LBRACE);
        assertContains(tokens, "}", IrkutTokenTypes.RBRACE);
    }

    @Test
    public void unknownCharacterIsNotHidden() {
        List<TokenInfo> tokens = tokenize("пусть а = €");
        assertContains(tokens, "€", TokenType.BAD_CHARACTER);
    }

    private void assertContains(List<TokenInfo> tokens, String text, IElementType type) {
        assertTrue("Missing " + text + " as " + type,
                tokens.stream().anyMatch(t -> t.text.equals(text) && t.type == type));
    }

    private List<TokenInfo> tokenize(String code) {
        Lexer lexer = new IrkutLexer();
        lexer.start(code, 0, code.length(), 0);
        List<TokenInfo> result = new ArrayList<>();
        while (lexer.getTokenType() != null) {
            result.add(new TokenInfo(code.substring(lexer.getTokenStart(), lexer.getTokenEnd()),
                    lexer.getTokenType(), lexer.getTokenStart(), lexer.getTokenEnd()));
            lexer.advance();
        }
        return result;
    }

    private record TokenInfo(String text, IElementType type, int start, int end) {
    }
}
