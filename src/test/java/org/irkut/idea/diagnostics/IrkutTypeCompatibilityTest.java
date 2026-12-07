package org.irkut.idea.diagnostics;

import org.irkut.idea.types.IrkutType;
import org.junit.Test;
import static org.junit.Assert.*;

public final class IrkutTypeCompatibilityTest {
    @Test public void incompatiblePrimitivePairs() {
        assertTrue(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("строка"), new IrkutType("целое32")));
        assertTrue(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("логическое"), new IrkutType("строка")));
        assertTrue(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("пусто").optional(), new IrkutType("целое32")));
    }
    @Test public void wideningAndContextualConversions() {
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("целое32"), new IrkutType("байт")));
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("дробное64"), new IrkutType("дробное32")));
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("байт"), new IrkutType("целое64")));
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("пусто").optional(), new IrkutType("строка").optional()));
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("целое32"), new IrkutType("целое64")));
    }
    @Test public void unknownTypesAreNotErrors() {
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(null, new IrkutType("строка")));
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("Узел"), new IrkutType("строка")));
        assertFalse(IrkutTypeCompatibility.definitelyIncompatible(new IrkutType("строка").optional(), new IrkutType("строка")));
    }
}
