package org.irkut.idea;

import org.irkut.idea.codeInsight.IrkutLiteralTypes;
import org.junit.Test;
import static org.junit.Assert.*;

public final class IrkutLiteralTypesTest {
    @Test public void actualReleaseNumericTypes() {
        assertEquals("целое32", IrkutLiteralTypes.numeric("42"));
        assertEquals("целое64", IrkutLiteralTypes.numeric("2147483648"));
        assertEquals("целое32", IrkutLiteralTypes.numeric("0xFF"));
        assertEquals("дробное64", IrkutLiteralTypes.numeric("2.5e-2"));
        assertNull(IrkutLiteralTypes.numeric("1L"));
        assertNull(IrkutLiteralTypes.numeric("1 + 2"));
    }
}
