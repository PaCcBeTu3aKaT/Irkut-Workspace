package org.irkut.idea.science;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificSeriesTest {
    @Test public void seriesShareXButHaveIndependentGapsAndStatistics() {
        var data = IrkutScientificData.parse("x,a,b\n1,2,10\n2,,20\n3,6,30\n", ',');
        var result = IrkutScientificData.series(data, true, 0, List.of(1, 2), false);
        assertEquals(2, result.size());
        assertTrue(Double.isNaN(result.get(0).points().get(1).y()));
        assertEquals(new IrkutScientificData.Point(2, 20), result.get(1).points().get(1));
        assertEquals(4, result.get(0).statistics().mean(), 1e-12);
        assertEquals(20, result.get(1).statistics().mean(), 1e-12);
        assertEquals(1, result.get(0).statistics().missing());
    }

    @Test public void duplicateColumnsAreRemovedInSelectionOrder() {
        var data = IrkutScientificData.parse("1,2,3\n", ',');
        var result = IrkutScientificData.series(data, false, -1, List.of(2, 0, 2), false);
        assertEquals(List.of(2, 0), result.stream().map(IrkutScientificData.Series::column).toList());
        assertEquals(new IrkutScientificData.Point(1, 3), result.get(0).points().get(0));
    }

    @Test public void invalidColumnsAndOversizedSelectionAreRejected() {
        var data = IrkutScientificData.parse("0,1,2,3,4,5,6,7,8\n", ',');
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificData.series(data, false, 9, List.of(1), false));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificData.series(data, false, -1, List.of(-1), false));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificData.series(data, false, -1,
                List.of(0, 1, 2, 3, 4, 5, 6, 7, 8), false));
    }
}
