package org.irkut.idea.science;

import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificDataTest {
    @Test public void csvSupportsBomQuotesNewlinesAndEmptyCells() {
        var data = IrkutScientificData.parse("\ufeffx,y,name\r\n1,2,\"a,b\"\r\n3,,\"line\nwith \"\"quotes\"\"\"\r\n", ',');
        assertEquals(3, data.columns());
        assertEquals(3, data.rows().size());
        assertEquals("a,b", data.value(1, 2));
        assertEquals("", data.value(2, 1));
        assertEquals("line\nwith \"quotes\"", data.value(2, 2));
    }

    @Test public void tsvAndDecimalComma() {
        var data = IrkutScientificData.parse("t\tv\n1\t2,5\n2\t3,5\n3\tNaN\n", '\t');
        var stats = IrkutScientificData.statistics(data, true, 1, true);
        assertEquals(2, stats.count());
        assertEquals(1, stats.missing());
        assertEquals(3, stats.mean(), 1e-12);
        assertEquals(Math.sqrt(0.5), stats.sampleDeviation(), 1e-12);
    }

    @Test public void gapInLineDataAndRejectNonFinite() {
        var data = IrkutScientificData.parse("x;y\n1;2\n2;bad\n3;4\n", ';');
        var points = IrkutScientificData.points(data, true, 0, 1, false);
        assertEquals(3, points.size());
        assertTrue(Double.isNaN(points.get(1).x()));
        assertEquals(3, points.get(2).x(), 0);
        assertTrue(Double.isNaN(IrkutScientificData.number("Infinity", false)));
        assertTrue(Double.isNaN(IrkutScientificData.number("0x1p0", false)));
        assertEquals(-0.002, IrkutScientificData.number("-2e-3", false), 0);
    }

    @Test public void scaledStatisticsAvoidIntermediateOverflow() {
        var data = IrkutScientificData.parse("1e308\n1e308\n", ',');
        var stats = IrkutScientificData.statistics(data, false, 0, false);
        assertEquals(1e308, stats.mean(), 0);
        assertEquals(0, stats.sampleDeviation(), 0);
        assertEquals(0.5, IrkutScientificPlot.fraction(0, -Double.MAX_VALUE, Double.MAX_VALUE), 1e-12);
    }

    @Test public void rejectsMalformedQuotesAndOversizedData() {
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificData.parse("\"unclosed", ','));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificData.parse("\"closed\"garbage", ','));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificData.parse("x".repeat(IrkutScientificData.MAX_CHARS + 1), ','));
        var data = IrkutScientificData.parse("1\n".repeat(IrkutScientificData.MAX_ROWS + 2), ',');
        assertTrue(data.truncated());
    }
}
