package org.irkut.idea.science;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class IrkutScientificSparseTest {
    @Test public void acceptsHugeShapeWithoutDenseAllocation() {
        var matrix=IrkutScientificSparse.parse("1000000 1000000\n1 1 2\n1000000 1000000 -4");
        var stats=matrix.stats(0);
        assertEquals(1_000_000_000_000L,stats.cells());
        assertEquals(2L,stats.nonzero());
        assertEquals(999_999_999_998L,stats.zero());
        assertEquals(2e-12,stats.density(),1e-25);
        assertEquals(999999,matrix.entries().get(1).column());
    }

    @Test public void countsThresholdZerosAndNonfiniteSeparately() {
        var matrix=IrkutScientificSparse.dense(new double[][]{{0,-0.0,Double.NaN},{-2,0.01,Double.POSITIVE_INFINITY}});
        var stats=matrix.stats(0);
        assertEquals(2L,stats.nonzero());
        assertEquals(2L,stats.invalid());
        assertEquals(2L,stats.zero());
        assertEquals(1L,matrix.stats(0.01).nonzero());
        assertEquals(3L,matrix.stats(0.01).zero());
        assertThrows(IllegalArgumentException.class,()->matrix.stats(Double.NaN));
        assertThrows(IllegalArgumentException.class,()->matrix.stats(-1));
    }

    @Test public void rejectsDuplicateOutsideRaggedAndInvalidShape() {
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.parse("2 2\n1 1 0\n1 1 3"));
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.parse("2 2\n0 1 2"));
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.parse("2 2\n3 1 2"));
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.parse("1000001 2"));
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.dense(new double[][]{{1,2},{3}}));
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.parse("2 2\n1 1"));
    }

    @Test public void binsPreserveBoundaryCoordinatesAndOffsets() {
        assertEquals(0,IrkutScientificSparse.bin(100,100,1000,10));
        assertEquals(0,IrkutScientificSparse.bin(199,100,1000,10));
        assertEquals(1,IrkutScientificSparse.bin(200,100,1000,10));
        assertEquals(9,IrkutScientificSparse.bin(1099,100,1000,10));
        assertEquals(511,IrkutScientificSparse.bin(999999,0,1000000,512));
        assertThrows(IllegalArgumentException.class,()->IrkutScientificSparse.bin(1100,100,1000,10));
    }

    @Test public void handlesAllZeroAndCoordinateInputWithoutMutatingSource() {
        var matrix=IrkutScientificSparse.parse("2 3\n1,1,0\n2;3;-0.0");
        assertTrue(matrix.entries().isEmpty());
        assertEquals(6L,matrix.stats(0).zero());
        var cells=new java.util.ArrayList<>(List.of(new IrkutScientificSparse.Cell(0,0,2)));
        var copy=new IrkutScientificSparse(2,2,cells);
        cells.clear();
        assertEquals(1,copy.entries().size());
        assertThrows(UnsupportedOperationException.class,()->copy.entries().clear());
    }
}
