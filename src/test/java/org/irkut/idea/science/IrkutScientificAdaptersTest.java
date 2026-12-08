package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import static org.junit.Assert.*;

public class IrkutScientificAdaptersTest {
    private static final String PREFIX = "иркут.математика.";

    @Test public void mapsExactObjectDescriptorsAndRejectsOtherClasses() {
        String desc = "(Lиркут/математика/Вектор;D)Lиркут/математика/Матрица;";
        assertEquals(List.of(PREFIX + "Вектор", "double"), IrkutScientificWire.parameterNames(desc));
        assertEquals(PREFIX + "Матрица", IrkutScientificWire.returnName(desc));
        assertEquals(3, IrkutScientificWire.inputSignature(PREFIX+"Вектор", desc, true).parameterCount());
        assertEquals(double[][].class, IrkutScientificWire.signature(desc).returnType());
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificWire.signature("([Lиркут/математика/Вектор;)D"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificWire.inputSignature(PREFIX+"Неизвестный", "()D", true));
    }

    @Test public void validatesObjectInputRepresentations() {
        var t = (double[][]) IrkutScientificValues.parse(PREFIX+"Тензор", double[][].class, "2, 3\n1 2 3 4 5 6");
        assertArrayEquals(new double[]{2,3}, t[0], 0);
        assertArrayEquals(new double[]{1,2,3,4,5,6}, t[1], 0);
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(PREFIX+"Тензор", double[][].class, "2.5\n1 2"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(PREFIX+"Тензор", double[][].class, "2 3\n1 2"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(PREFIX+"Комплексное", double[].class, "1 2 3"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(PREFIX+"Вектор", double[].class, ""));
    }

    @Test public void invokesObjectAdaptersInChildJvm() throws Exception {
        Path temp = Files.createTempDirectory("irkut-object-adapter-test-");
        try {
            Path jar = temp.resolve("science.jar");
            try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
                for (String name : List.of("Вектор", "Матрица", "Тензор", "Комплексное", "Выражение")) {
                    String path = "иркут/математика/"+name+".class";
                    try (var in = getClass().getResourceAsStream("/"+path)) {
                        assertNotNull(in);
                        out.putNextEntry(new JarEntry(path));
                        in.transferTo(out);
                        out.closeEntry();
                    }
                }
            }
            var catalog = IrkutSdkCatalog.read(List.of(jar));
            var functions = IrkutScientificTypedSdk.functions(catalog);
            var aliases = IrkutScientificAliases.parse("Класс\tИсходное имя\tАльтернатива\tПараметры\nВектор\tсложить\tadd\tиркут.математика.Вектор\n");
            var grouped = IrkutScientificAliases.group(functions, aliases);
            assertTrue(grouped.stream().anyMatch(e -> e.names().equals(List.of("сложить","add")) && e.function().instance()));
            String jdk = System.getProperty("irkut.science.test.java.home", System.getProperty("java.home"));
            var add = find(functions, "Вектор", "сложить");
            try (var session = IrkutScientificTypedSdk.openSession(add, catalog, jdk)) {
                assertArrayEquals(new double[]{4,6}, (double[]) session.invoke(add, new double[]{1,2}, new double[]{3,4}), 0);
                assertEquals(5.0, session.invoke(find(functions,"Вектор","длина"), new double[]{3,4}));
                var transposed = (double[][]) session.invoke(find(functions,"Матрица","транспонировать"),
                        (Object)new double[][]{{1,2,3},{4,5,6}});
                assertArrayEquals(new double[]{3,6}, transposed[2], 0);
                var factory = find(functions,"Матрица","из_строк");
                assertFalse(factory.instance());
                var matrix = (double[][]) session.invoke(factory, (Object)new double[][]{{2,1},{1,3}});
                assertArrayEquals(new double[]{2,1}, matrix[0], 0);
                assertArrayEquals(new double[]{2,-3}, (double[]) session.invoke(find(functions,"Комплексное","сопряжённое"), new double[]{2,3}), 0);
                var mul = find(functions,"Тензор","умножить");
                var tensor = (double[][]) session.invoke(mul, new double[][]{{2,2},{1,2,3,4}}, 2.0);
                assertArrayEquals(new double[]{2,2}, tensor[0], 0);
                assertArrayEquals(new double[]{2,4,6,8}, tensor[1], 0);
                assertThrows(IllegalArgumentException.class, () -> session.invoke(mul, new double[][]{{2,3},{1}}, 1.0));
                assertArrayEquals(new double[]{1,2}, (double[]) session.invoke(add, new double[]{1,2}, new double[]{0,0}), 0);
                var derivative=find(functions,"Выражение","производная");
                assertEquals(String.class,IrkutScientificWire.inputSignature(derivative.owner(),derivative.descriptor(),true).parameterType(0));
                assertEquals("3.0*x^2",session.invoke(derivative,"x^3",1));
                var sampled=session.symbolic(derivative,-2,2,5,"x^3",1);
                assertEquals("3.0*x^2",sampled.expression());
                assertArrayEquals(new double[]{-2,-1,0,1,2},sampled.samples()[0],0);
                assertArrayEquals(new double[]{-8,-1,0,1,8},sampled.samples()[1],0);
                assertArrayEquals(new double[]{12,3,0,3,12},sampled.samples()[2],0);
                var integral=session.symbolic(find(functions,"Выражение","первообразная"),-2,2,5,"x^3");
                assertArrayEquals(new double[]{4,.25,0,.25,4},integral.samples()[2],0);
                assertThrows(IllegalArgumentException.class,()->session.symbolic(derivative,0,1,4097,"x^3",1));
                assertThrows(IllegalArgumentException.class,()->session.symbolic(derivative,0,1,5,"bad",1));
                assertEquals("6.0*x^1",session.invoke(derivative,"x^3",2));
            }
        } finally {
            try (var files = Files.walk(temp)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static IrkutScientificTypedSdk.Function find(List<IrkutScientificTypedSdk.Function> functions, String owner, String name) {
        return functions.stream().filter(f->f.owner().equals(PREFIX+owner)&&f.name().equals(name)).findFirst().orElseThrow();
    }
}
