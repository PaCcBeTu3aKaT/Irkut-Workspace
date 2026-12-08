package org.irkut.idea.science;

import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificViewportTest {
    @Test public void zoomKeepsCursorAnchor() {
        var axis = IrkutScientificViewport.Axis.full().zoom(0.5, 0.8);
        assertEquals(0.4, axis.start(), 1e-12);
        assertEquals(0.5, axis.span(), 1e-12);
        assertEquals(0.8, axis.valueAt(0.8), 1e-12);
        assertEquals(0.8, axis.project(0.8), 1e-12);
    }

    @Test public void panStaysInsideDataBounds() {
        var axis = IrkutScientificViewport.Axis.full().zoom(0.5, 0.5);
        assertEquals(0, axis.pan(-10).start(), 0);
        assertEquals(0.5, axis.pan(10).start(), 0);
        assertEquals(0.375, axis.pan(0.25).start(), 1e-12);
    }

    @Test public void zoomHasStableLimits() {
        var axis = IrkutScientificViewport.Axis.full().zoom(1e-12, 0.5);
        assertEquals(1e-4, axis.span(), 0);
        assertEquals(0.5, axis.valueAt(0.5), 1e-12);
        assertEquals(IrkutScientificViewport.Axis.full(), axis.zoom(1e12, 0.5));
    }

    @Test public void projectionDoesNotClampInvisiblePoints() {
        var axis = IrkutScientificViewport.Axis.full().zoom(0.5, 0.5);
        assertEquals(-0.5, axis.project(0), 0);
        assertEquals(1.5, axis.project(1), 0);
    }
}
