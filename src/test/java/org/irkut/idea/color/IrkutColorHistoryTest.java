package org.irkut.idea.color;

import junit.framework.TestCase;

public final class IrkutColorHistoryTest extends TestCase {
    public void testAlphaIndependentOfRgb() { IrkutColorHistoryChecks.alphaIndependentOfRgb(); }
    public void testSameRgbDifferentAlpha() { IrkutColorHistoryChecks.sameRgbDifferentAlpha(); }
    public void testBoundedAndDeduplicated() { IrkutColorHistoryChecks.boundedAndDeduplicated(); }
    public void testAlphaWidgetsSynchronize() { IrkutColorHistoryChecks.alphaWidgetsSynchronize(); }
    public void testCorruptAndLegacyHistory() { IrkutColorHistoryChecks.corruptAndLegacyHistory(); }
}
