package org.irkut.idea.color;

import junit.framework.TestCase;

public final class IrkutColorCodecTest extends TestCase {
    public void testRgb() { IrkutColorCodecChecks.rgb(); }
    public void testHex() { IrkutColorCodecChecks.hex(); }
    public void testWebAndHsv() { IrkutColorCodecChecks.webAndHsv(); }
    public void testConstantArithmetic() { IrkutColorCodecChecks.constantArithmetic(); }
    public void testInvalid() { IrkutColorCodecChecks.invalid(); }
    public void testFormatAndAlpha() { IrkutColorCodecChecks.formatAndAlpha(); }
    public void testRoundTrips() { IrkutColorCodecChecks.roundTrips(); }
    public void testRegistry() { IrkutColorCodecChecks.registry(); }
}
