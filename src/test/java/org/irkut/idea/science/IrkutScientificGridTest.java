package org.irkut.idea.science;

import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificGridTest {
    @Test public void resizePreservesIntersectionAndInitializesNewCells() {
        var grid=new IrkutScientificGrid(2,2,0,0);
        grid.set(0,0,"1.25");
        grid.set(1,1,"-3");
        grid.resize(3,3);
        assertEquals("1.25",grid.get(0,0));
        assertEquals("-3",grid.get(1,1));
        assertEquals("0",grid.get(2,2));
        grid.resize(1,1);
        assertEquals("1.25",grid.text());
    }

    @Test public void pasteRectangularDataAtOffset() {
        var grid=new IrkutScientificGrid(1,1,0,0);
        grid.paste("1\t2\r\n3\t4",1,1);
        assertEquals(3,grid.rows());
        assertEquals(3,grid.columns());
        assertEquals("0 0 0\n0 1 2\n0 3 4",grid.text());
        var matrix=(double[][])IrkutScientificValues.parse(double[][].class,grid.text());
        assertArrayEquals(new double[]{0,3,4},matrix[2],0);
    }

    @Test public void rejectsRaggedOversizedAndFixedShapeChanges() {
        var grid=new IrkutScientificGrid(2,2,0,0);
        String original=grid.text();
        assertThrows(IllegalArgumentException.class,()->grid.paste("1 2\n3",0,0));
        assertThrows(IllegalArgumentException.class,()->grid.resize(1024,512));
        assertThrows(IllegalArgumentException.class,()->grid.resize(1,513));
        assertEquals(original,grid.text());
        var complex=IrkutScientificGrid.from(new double[]{2,3},true);
        assertThrows(IllegalArgumentException.class,()->complex.resize(1,3));
        assertThrows(IllegalArgumentException.class,()->complex.paste("1 2 3",0,0));
        assertEquals("2.0 3.0",complex.text());
    }

    @Test public void validatesCellsAndPreservesIntegerValues() {
        var grid=IrkutScientificGrid.from(new int[]{Integer.MIN_VALUE,Integer.MAX_VALUE},false);
        assertArrayEquals(new int[]{Integer.MIN_VALUE,Integer.MAX_VALUE},
                (int[])IrkutScientificValues.parse(int[].class,grid.text()));
        grid.set(0,0,"1 2");
        assertThrows(IllegalArgumentException.class,grid::text);
        grid.set(0,0,"invalid");
        assertThrows(IllegalArgumentException.class,()->IrkutScientificValues.parse(int[].class,grid.text()));
    }

    @Test public void heatmapNormalizationHandlesExtremeAndConstantRanges() {
        assertEquals(0,IrkutScientificResultView.normalized(-Double.MAX_VALUE,-Double.MAX_VALUE,Double.MAX_VALUE),0);
        assertEquals(.5,IrkutScientificResultView.normalized(0,-Double.MAX_VALUE,Double.MAX_VALUE),0);
        assertEquals(1,IrkutScientificResultView.normalized(Double.MAX_VALUE,-Double.MAX_VALUE,Double.MAX_VALUE),0);
        assertEquals(.5,IrkutScientificResultView.normalized(4,4,4),0);
        assertTrue(Double.isNaN(IrkutScientificResultView.normalized(Double.NaN,0,1)));
        assertTrue(Double.isNaN(IrkutScientificResultView.normalized(0,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY)));
    }
}
