package org.irkut.idea.diagnostics;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public final class IrkutUtf8RangesTest {
    @Test
    public void mapsCyrillicNameToUtf16Range() {
        String text = "вывести(НетТакогоИмени)";
        IrkutUtf8Ranges.Range range = IrkutUtf8Ranges.fromBytes(text, 15, 43);
        assertNotNull(range);
        assertEquals("НетТакогоИмени", text.substring(range.start(), range.end()));
    }

    @Test
    public void mapsEmojiAsSurrogatePair() {
        String text = "a😀бz";
        assertEquals(new IrkutUtf8Ranges.Range(1, 3), IrkutUtf8Ranges.fromBytes(text, 1, 5));
        assertEquals(new IrkutUtf8Ranges.Range(3, 4), IrkutUtf8Ranges.fromBytes(text, 5, 7));
        assertEquals(new IrkutUtf8Ranges.Range(4, 5), IrkutUtf8Ranges.fromBytes(text, 7, 8));
    }

    @Test
    public void handlesEmptyRangesAndEndOfFile() {
        String text = "abc";
        assertEquals(new IrkutUtf8Ranges.Range(1, 2), IrkutUtf8Ranges.fromBytes(text, 1, 1));
        assertEquals(new IrkutUtf8Ranges.Range(2, 3), IrkutUtf8Ranges.fromBytes(text, 3, 3));
        assertNull(IrkutUtf8Ranges.fromBytes("", 0, 0));
        assertNull(IrkutUtf8Ranges.fromBytes(text, 0, 4));
        assertNull(IrkutUtf8Ranges.fromBytes(text, 3, 2));
    }

    @Test
    public void mapsMalformedSurrogateAsUtf8ReplacementByte() {
        String text = "\ud800а";
        assertEquals(new IrkutUtf8Ranges.Range(1, 2), IrkutUtf8Ranges.fromBytes(text, 1, 3));
    }

    @Test
    public void mapsCrLfMultiline() {
        String text = "модуль x\r\nвывести(Лишнее)\r\n";
        String before = "модуль x\r\nвывести(";
        int start = before.getBytes(StandardCharsets.UTF_8).length;
        int end = start + "Лишнее".getBytes(StandardCharsets.UTF_8).length;
        IrkutUtf8Ranges.Range range = IrkutUtf8Ranges.fromBytes(text, start, end);
        assertNotNull(range);
        assertEquals("Лишнее", text.substring(range.start(), range.end()));
    }
}
