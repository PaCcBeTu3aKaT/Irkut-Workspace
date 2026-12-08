package org.irkut.idea.science;

import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificTensorTest {
    @Test public void extractsRowMajorSlicesOnArbitraryAxes() {
        var t = new IrkutScientificTensor(new double[][]{{2,3,2},{0,1,2,3,4,5,6,7,8,9,10,11}});
        assertArrayEquals(new int[]{2,3,2},t.shape());
        assertEquals(12,t.count());
        var a=t.slice(0,1,new int[]{0,0,1});
        assertArrayEquals(new double[]{1,3,5},a[0],0);
        assertArrayEquals(new double[]{7,9,11},a[1],0);
        var b=t.slice(2,0,new int[]{0,1,0});
        assertArrayEquals(new double[]{2,8},b[0],0);
        assertArrayEquals(new double[]{3,9},b[1],0);
    }

    @Test public void supportsRankOneAndDoesNotMutateSource() {
        double[][] source={{3},{1,2,3}};
        var t=new IrkutScientificTensor(source);
        source[1][0]=42;
        t.shape()[0]=99;
        var a=t.slice(0,-1,new int[]{0});
        assertEquals(3,a.length);
        assertArrayEquals(new double[]{1},a[0],0);
        assertArrayEquals(new double[]{3},a[2],0);
        a[0][0]=99;
        assertEquals(1,t.get(0),0);
    }

    @Test public void validatesShapeAndCoordinates() {
        assertThrows(IllegalArgumentException.class,()->new IrkutScientificTensor(new double[][]{{2,2},{1,2,3}}));
        assertThrows(IllegalArgumentException.class,()->new IrkutScientificTensor(new double[][]{{1.5},{1}}));
        assertThrows(IllegalArgumentException.class,()->new IrkutScientificTensor(new double[][]{{65536,65536},{}}));
        var t=new IrkutScientificTensor(new double[][]{{2,2},{1,2,3,4}});
        assertThrows(IllegalArgumentException.class,()->t.slice(0,0,new int[]{0,0}));
        assertThrows(IllegalArgumentException.class,()->t.slice(0,-1,new int[]{0,2}));
        assertThrows(IllegalArgumentException.class,()->t.slice(0,1,new int[]{0}));
    }

    @Test public void rejectsOversizePreviewWithoutTruncation() {
        var t=new IrkutScientificTensor(new double[][]{{1025,2},new double[2050]});
        assertThrows(IllegalArgumentException.class,()->t.slice(0,1,new int[2]));
        assertEquals(1025,t.slice(1,0,new int[2])[0].length);
    }
}
