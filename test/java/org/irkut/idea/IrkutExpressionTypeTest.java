package org.irkut.idea;

import junit.framework.TestCase;
import org.irkut.idea.types.IrkutTypeSystem;

public final class IrkutExpressionTypeTest extends TestCase {
    private void type(String expression, String expected) {
        var result = IrkutTypeSystem.infer(null, expression, 0);
        assertEquals(expression, expected, result == null ? null : result.toString());
    }

    public void testNumericAndBooleanExpressions() {
        type("1 + 2 * 3", "целое32");
        type("10 / 4", "дробное64");
        type("-7 // 3", "целое32");
        type("1 + 4000000000", "целое64");
        type("1 + 2.5", "дробное64");
        type("4000000000 + 2.5", null);
        type("1 < 2 и истина", "логическое");
        type("\"abc\" + 1", "строка");
    }

    public void testIrkut2PrimitiveExpressions() {
        type("2.5f", "дробное32");
        type("'И'", "символ");
        type("байт(12)", "байт");
        type("целое16(1024)", "целое16");
    }

    public void testCollectionsAndIndexing() {
        type("[[1, 2], [3, 4]]", "Список<Список<целое32>>");
        type("[[1, 2], [3, 4]][1][0]", "целое32");
        type("[пусто, 8]", null);
        type("[1, 2.5]", null);
        type("новый Словарь<строка, Список<целое32>>()", "Словарь<строка, Список<целое32>>");
        type("(новый Список<целое32>()).размер()", "целое32");
    }

    public void testNullableTypesAndFallback() {
        assertEquals("Словарь<строка, Список<целое32?>?>?", IrkutTypeSystem.parseType("Словарь<строка, Список<целое32?>?>?").toString());
        type("пусто ?? \"нет\"", "строка");
        type("(новый Словарь<строка, Список<целое32>>()).найти(\"a\") ?? новый Список<целое32>()", "Список<целое32>");
    }

    public void testUnknownOrIncompleteExpressions() {
        type("1 + неизвестно", null);
        type("новый Список<целое32>(", null);
        type("[]", null);
        assertNull(IrkutTypeSystem.parseType("Список<целое32"));
    }
}
