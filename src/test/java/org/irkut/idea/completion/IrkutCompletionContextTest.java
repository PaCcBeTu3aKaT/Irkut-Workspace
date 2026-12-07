package org.irkut.idea.completion;

import junit.framework.TestCase;

public final class IrkutCompletionContextTest extends TestCase {
    public void testEmptyMemberPrefix() {
        IrkutCompletionContext context = IrkutCompletionContext.at("пусть игрок = новый Игрок()\nигрок.", "пусть игрок = новый Игрок()\nигрок.".length());
        assertEquals("игрок", context.receiver());
        assertEquals("", context.prefix());
        assertTrue(context.afterDot());
    }

    public void testPartialMember() {
        String text = "игрок.пол";
        IrkutCompletionContext context = IrkutCompletionContext.at(text, text.length());
        assertEquals("игрок", context.receiver());
        assertEquals("пол", context.prefix());
    }

    public void testOrdinaryIdentifier() {
        IrkutCompletionContext context = IrkutCompletionContext.at("выве", 4);
        assertNull(context.receiver());
        assertEquals("выве", context.prefix());
        assertFalse(context.afterDot());
    }

    public void testUnicodeCodePoint() {
        String text = "игрок.𐐀";
        IrkutCompletionContext context = IrkutCompletionContext.at(text, text.length());
        assertEquals("игрок", context.receiver());
        assertEquals("𐐀", context.prefix());
    }
    public void testCallChain() {
        String text = "вывести(коробка.получить().далее().им";
        var context = IrkutCompletionContext.at(text, text.length());
        assertEquals("коробка.получить().далее()", context.receiver());
        assertEquals("им", context.prefix());
    }

    public void testIndexedSafeReceiver() {
        String text = "пусть имя = список[0]?.";
        var context = IrkutCompletionContext.at(text, text.length());
        assertEquals("список[0]", context.receiver());
        assertTrue(context.afterDot());
    }

    public void testGenericConstructorReceiver() {
        String text = "новый Коробка<Список<целое32>>().";
        assertEquals("новый Коробка<Список<целое32>>()", IrkutCompletionContext.at(text, text.length()).receiver());
    }
}
