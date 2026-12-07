package org.irkut.idea.smartinput;

import org.junit.Test;
import static org.junit.Assert.*;
import static org.irkut.idea.smartinput.IrkutSmartInputNames.Kind.*;

public final class IrkutSmartInputNamesTest {
    @Test public void keyboardLayout() {
        assertEquals("hello", IrkutSmartInputNames.convert("руддщ", LAYOUT));
        assertEquals("world", IrkutSmartInputNames.convert("цщкдв", LAYOUT));
        assertEquals("Color", IrkutSmartInputNames.convert("Сщдщк", LAYOUT));
        assertEquals("getX", IrkutSmartInputNames.convert("пуеЧ", LAYOUT));
        assertEquals("ArrayList", IrkutSmartInputNames.convert("ФккфнДшые", LAYOUT));
        assertEquals("com.badlogic.gdx.graphics.Color", IrkutSmartInputNames.convert("сщь.badlogic.gdx.graphics.Сщдщк", LAYOUT));
        assertEquals("getX_2", IrkutSmartInputNames.convert("пуеЧ_2", LAYOUT));
    }
    @Test public void homoglyphsAreNotKeyboardLayout() {
        assertEquals("x", IrkutSmartInputNames.convert("х", HOMOGLYPH));
        assertEquals("y", IrkutSmartInputNames.convert("у", HOMOGLYPH));
        assertEquals("X", IrkutSmartInputNames.convert("Х", HOMOGLYPH));
        assertEquals("Y", IrkutSmartInputNames.convert("У", HOMOGLYPH));
        assertEquals("Color", IrkutSmartInputNames.convert("Соlоr", HOMOGLYPH));
        assertNull(IrkutSmartInputNames.convert("ч", HOMOGLYPH));
        assertEquals("x", IrkutSmartInputNames.convert("ч", LAYOUT));
    }
    @Test public void flagsAndAmbiguity() {
        assertTrue(IrkutSmartInputNames.variants("у", false, false).isEmpty());
        assertEquals("e", IrkutSmartInputNames.variants("у", true, false).getFirst().name());
        assertEquals("y", IrkutSmartInputNames.variants("у", false, true).getFirst().name());
        assertEquals(2, IrkutSmartInputNames.variants("у", true, true).size());
        assertEquals(1, IrkutSmartInputNames.variants("с", true, true).size());
        assertTrue(IrkutSmartInputNames.variants("x", true, true).isEmpty());
    }
    @Test public void rejectBrokenIdentifiers() {
        assertNull(IrkutSmartInputNames.convert("б", LAYOUT));
        assertNull(IrkutSmartInputNames.convert("фъ", LAYOUT));
        assertNull(IrkutSmartInputNames.convert("скорость", HOMOGLYPH));
        assertTrue(IrkutSmartInputNames.variants("1руддщ", true, true).isEmpty());
        assertTrue(IrkutSmartInputNames.variants("руддщ цщкдв", true, true).isEmpty());
        assertTrue(IrkutSmartInputNames.variants("у".repeat(257), true, true).isEmpty());
        assertTrue(IrkutSmartInputNames.validPath("java.awt.*"));
        assertFalse(IrkutSmartInputNames.validPath("java..awt"));
    }
    @Test public void classPrefixRankingAvoidsAlphabeticalCrowding() {
        var names = new java.util.ArrayList<String>();
        for (int i = 0; i < 80; i++) names.add("CollationData_" + i);
        names.addAll(java.util.List.of("Color", "Color", "Col", "Column", "Other"));
        String[] sorted = names.stream().sorted().toArray(String[]::new);
        assertEquals(java.util.List.of("Col", "Color", "Column"),
                IrkutSmartInputNames.rankedClassPrefixes(sorted, "Col", 3, () -> {}));
    }
    @Test public void classPrefixRankingBoundedAndCancelable() {
        String[] sorted = {"Abc", "Col", "Col", "Color", "Colt", "Column", "Zoo"};
        var checked = new java.util.concurrent.atomic.AtomicInteger();
        assertEquals(java.util.List.of("Col", "Colt", "Color"),
                IrkutSmartInputNames.rankedClassPrefixes(sorted, "Col", 3, checked::incrementAndGet));
        assertEquals(5, checked.get());
        assertTrue(IrkutSmartInputNames.rankedClassPrefixes(sorted, "Missing", 3, () -> {}).isEmpty());
        assertTrue(IrkutSmartInputNames.rankedClassPrefixes(sorted, "Col", 0, () -> {}).isEmpty());
        assertThrows(IllegalStateException.class, () -> IrkutSmartInputNames.rankedClassPrefixes(sorted, "Col", 3,
                () -> { throw new IllegalStateException(); }));
    }
    @Test public void importAutoPopupUsesPartialSegments() {
        assertEquals("java", IrkutSmartInputNames.convert("офмф", LAYOUT));
        assertEquals("java.util", IrkutSmartInputNames.convert("офмф.гешд", LAYOUT));
        assertTrue(IrkutSmartInputNames.shouldAutoPopupImport("подключить оф", true, true));
        assertTrue(IrkutSmartInputNames.shouldAutoPopupImport("подключить офмф", true, true));
        assertTrue(IrkutSmartInputNames.shouldAutoPopupImport("подключить java.геш", true, true));
        assertTrue(IrkutSmartInputNames.shouldAutoPopupImport("подключить java.awt.Сщд", true, true));
    }
    @Test public void importAutoPopupRespectsContextAndSettings() {
        assertFalse(IrkutSmartInputNames.shouldAutoPopupImport("подключить о", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopupImport("подключить офмф", false, false));
        assertFalse(IrkutSmartInputNames.shouldAutoPopupImport("подключить java", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopupImport("# подключить офмф", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopupImport("вывести(офмф", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopupImport("подключить java..геш", true, true));
    }
    @Test public void autoPopupIncludesMembersAndTypes() {
        assertTrue(IrkutSmartInputNames.shouldAutoPopup("пусть значение = новый Сщд", true, true));
        assertTrue(IrkutSmartInputNames.shouldAutoPopup("точка.х", true, true));
        assertTrue(IrkutSmartInputNames.shouldAutoPopup("точка.пуе", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopup("пусть скорость", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopup("модуль офмф", true, true));
        assertFalse(IrkutSmartInputNames.shouldAutoPopup("точка.х", false, false));
    }
    @Test public void alphabetAndUnicode() {
        assertEquals("latin", IrkutSmartInputNames.alphabet("x"));
        assertEquals("cyrillic", IrkutSmartInputNames.alphabet("х"));
        assertEquals("mixed", IrkutSmartInputNames.alphabet("Соlоr"));
        assertEquals("U+0445", IrkutSmartInputNames.codePoints("х"));
        assertEquals("U+0078", IrkutSmartInputNames.codePoints("x"));
        assertTrue(IrkutSmartInputNames.labelAlphabet("x"));
        assertTrue(IrkutSmartInputNames.labelAlphabet("х"));
        assertFalse(IrkutSmartInputNames.labelAlphabet("скорость"));
    }
}
