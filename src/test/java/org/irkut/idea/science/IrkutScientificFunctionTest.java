package org.irkut.idea.science;

import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificFunctionTest {
    @Test public void precedenceAndRightAssociativePower() {
        assertEquals(14, IrkutScientificFunction.compile("2 + 3*4").applyAsDouble(0), 0);
        assertEquals(-4, IrkutScientificFunction.compile("-2^2").applyAsDouble(0), 0);
        assertEquals(512, IrkutScientificFunction.compile("2^3^2").applyAsDouble(0), 0);
        assertEquals(0.25, IrkutScientificFunction.compile("2^-2").applyAsDouble(0), 0);
    }

    @Test public void functionsConstantsAndVariables() {
        assertEquals(1, IrkutScientificFunction.compile("sin(pi/2)").applyAsDouble(0), 1e-12);
        assertEquals(5.001, IrkutScientificFunction.compile("корень(х^2)+1e-3").applyAsDouble(-5), 1e-12);
        assertEquals(1, IrkutScientificFunction.compile("ln(e)").applyAsDouble(0), 1e-12);
    }

    @Test public void rejectsInvalidFormulasAndRange() {
        for (String expression : new String[]{"", "x+", "2x", "sin x", "java()", "1e", "1..2", "(".repeat(257)})
            assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.compile(expression));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.sample(x -> x, 1, 0, 100));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.sample(x -> x, 0, 1, 4097));
    }

    @Test public void samplesEndpointsAndMarksUndefinedValues() {
        var result = IrkutScientificFunction.sample(IrkutScientificFunction.compile("1/x"), -1, 1, 3);
        assertEquals(2, result.valid());
        assertEquals(1, result.missing());
        assertEquals(new IrkutScientificData.Point(-1, -1), result.points().get(0));
        assertTrue(Double.isNaN(result.points().get(1).y()));
        assertEquals(new IrkutScientificData.Point(1, 1), result.points().get(2));
    }

    @Test public void checksMidpointBetweenSamples() {
        var result = IrkutScientificFunction.sample(IrkutScientificFunction.compile("1/x"), -1, 1, 2);
        assertEquals(2, result.valid());
        assertEquals(3, result.points().size());
        assertTrue(Double.isNaN(result.points().get(1).y()));
    }
}
