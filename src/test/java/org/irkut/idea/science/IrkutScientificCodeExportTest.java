package org.irkut.idea.science;

import org.junit.Test;
import static org.junit.Assert.*;

public class IrkutScientificCodeExportTest {
    @Test public void preservesPrecedenceAndAssociativity() {
        assertEquals("(-Math.pow(x, 2.0))", IrkutScientificFunction.irkutExpression("-x^2"));
        assertEquals("Math.pow(2.0, Math.pow(3.0, 2.0))", IrkutScientificFunction.irkutExpression("2^3^2"));
        assertEquals("((x - 2.0) - 3.0)", IrkutScientificFunction.irkutExpression("x-2-3"));
        assertEquals("(x / (2.0 / 3.0))", IrkutScientificFunction.irkutExpression("x/(2/3)"));
        assertEquals(512.0, IrkutScientificFunction.compile("2^3^2").applyAsDouble(0),0);
    }

    @Test public void translatesNamesConstantsAndNumericLiterals() {
        assertEquals("Math.sin(x)", IrkutScientificFunction.irkutExpression("син(х)"));
        assertEquals("Math.log(Math.E)", IrkutScientificFunction.irkutExpression("ln(e)"));
        assertEquals("Math.log10(100.0)", IrkutScientificFunction.irkutExpression("log(100)"));
        assertEquals("Math.sqrt(Math.PI)", IrkutScientificFunction.irkutExpression("корень(π)"));
        assertEquals("1.0E-12", IrkutScientificFunction.irkutExpression("1e-12"));
    }

    @Test public void generatesStandaloneProgramWithCurrentSamplingParameters() {
        String code = IrkutScientificFunction.irkutProgram("exp(-0.15*x)*cos(3*x)",0,30,4096);
        assertTrue(code.startsWith("подключить java.lang.Math\n\nфункция график(x: дробное64): дробное64"));
        assertTrue(code.contains("Math.exp(((-0.15) * x)) * Math.cos((3.0 * x))"));
        assertTrue(code.contains("для i в 0..4095"));
        assertTrue(code.contains("пусть f = i / 4095.0"));
        assertTrue(code.contains("(0.0) * (1.0 - f) + (30.0) * f"));
        assertTrue(code.contains("вывести(\"\" + x + \",\" + y)"));
    }

    @Test public void rejectsUnknownExpressionsAndInvalidRanges() {
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.irkutExpression("Runtime.exec(x)"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.irkutExpression("x; вывести(1)"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.irkutProgram("x",1,1,100));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificFunction.irkutProgram("x",0,1,4097));
    }
}
