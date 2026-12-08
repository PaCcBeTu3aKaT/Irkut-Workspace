package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import static org.junit.Assert.*;

public class IrkutScientificTypedSdkTest {
    @Test public void restrictsSignaturesToKnownValueTypes() {
        var sig = IrkutScientificWire.signature("([D[[DIJZLjava/lang/String;[I)[[D");
        assertEquals(7, sig.parameterCount());
        assertEquals(double[][].class, sig.returnType());
        for (String invalid : List.of("(Ljava/lang/Object;)D", "([[[D)D", "(D)V",
                "(DDDDDDDDD)D", "(D)Ljava/lang/Runtime;", "(D)Dgarbage"))
            assertThrows(IllegalArgumentException.class, () -> IrkutScientificWire.signature(invalid));
    }

    @Test public void codecPreservesUnicodeAndFloatingPointSpecialValues() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var data = new DataOutputStream(out)) {
            data.writeInt(IrkutScientificWire.MAGIC);
            IrkutScientificWire.writeValue(data, String.class, "Иркут\nλ");
            IrkutScientificWire.writeValue(data, double[][].class,
                    new double[][]{{1, Double.NaN}, {Double.NEGATIVE_INFINITY, -0.0}});
        }
        try (var in = new DataInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            IrkutScientificWire.readMagic(in);
            assertEquals("Иркут\nλ", IrkutScientificWire.readValue(in, String.class));
            var matrix = (double[][]) IrkutScientificWire.readValue(in, double[][].class);
            assertArrayEquals(new double[]{1, Double.NaN}, matrix[0], 0);
            assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(matrix[1][1]));
            assertEquals(Double.NEGATIVE_INFINITY, matrix[1][0], 0);
            IrkutScientificWire.requireEnd(in);
        }
    }

    @Test public void rejectsOversizeWrongTypeAndTruncatedPayloads() throws Exception {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        assertThrows(IOException.class, () -> IrkutScientificWire.writeValue(out, int[].class,
                new int[IrkutScientificWire.MAX_ELEMENTS + 1]));
        assertThrows(IOException.class, () -> IrkutScientificWire.writeValue(out, double.class, 1));
        assertThrows(IOException.class, () -> IrkutScientificWire.writeValue(out, double[][].class,
                new double[][]{new double[32769], new double[32768]}));
        assertThrows(IOException.class, () -> IrkutScientificWire.writeValue(out, String.class, null));
        bytes.reset();
        out.writeInt(Integer.MAX_VALUE);
        assertThrows(IOException.class, () -> IrkutScientificWire.readValue(
                new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), double[].class));
        assertThrows(EOFException.class, () -> IrkutScientificWire.readValue(
                new DataInputStream(new ByteArrayInputStream(new byte[0])), double.class));
        assertThrows(IOException.class, () -> IrkutScientificWire.requireEnd(
                new DataInputStream(new ByteArrayInputStream(new byte[]{1}))));
    }

    @Test public void invokesStructuredMethodsInRealChildJvm() throws Exception {
        Path temp = Files.createTempDirectory("irkut-typed-test-");
        try {
            Path jar = temp.resolve("science.jar");
            try (var out = new JarOutputStream(Files.newOutputStream(jar));
                 var in = getClass().getResourceAsStream("/иркут/наука/Структуры.class")) {
                assertNotNull(in);
                out.putNextEntry(new JarEntry("иркут/наука/Структуры.class"));
                in.transferTo(out);
                out.closeEntry();
            }
            var catalog = IrkutSdkCatalog.read(List.of(jar));
            var methods = IrkutScientificTypedSdk.functions(catalog);
            assertEquals(9, methods.size());
            String jdk = System.getProperty("irkut.science.test.java.home", System.getProperty("java.home"));
            var scale = find(methods, "масштаб");
            assertArrayEquals(new double[]{2, 4, 6}, (double[]) IrkutScientificTypedSdk.invoke(scale, catalog, jdk,
                    new double[]{1, 2, 3}, 2.0), 0);
            var matrix = (double[][]) IrkutScientificTypedSdk.invoke(find(methods, "матрица"), catalog, jdk,
                    (Object) new double[][]{{1, 2}, {3, 4}});
            assertArrayEquals(new double[]{3, 4}, matrix[1], 0);
            assertArrayEquals(new int[]{-1, 2}, (int[]) IrkutScientificTypedSdk.invoke(find(methods, "индексы"),
                    catalog, jdk, new int[]{-1, 2}));
            assertEquals("Иркут:7:9223372036854775807:true", IrkutScientificTypedSdk.invoke(find(methods, "текст"),
                    catalog, jdk, "Иркут", 7, Long.MAX_VALUE, true));
            assertEquals(false, IrkutScientificTypedSdk.invoke(find(methods, "проверка"), catalog, jdk, true));
            assertEquals(42, IrkutScientificTypedSdk.invoke(find(methods, "число"), catalog, jdk, 42));
            assertEquals(Long.MAX_VALUE, IrkutScientificTypedSdk.invoke(find(methods, "длинное"), catalog, jdk, Long.MAX_VALUE));
            assertThrows(IllegalArgumentException.class, () -> IrkutScientificTypedSdk.invoke(scale, catalog, jdk, new double[]{1}));

            var counter = find(methods, "счётчик");
            var failure = find(methods, "ошибка");
            var session = IrkutScientificTypedSdk.openSession(counter, catalog, jdk);
            long pid;
            try (session) {
                pid = session.pid();
                assertEquals(1, session.invoke(counter));
                assertEquals(2, session.invoke(counter));
                assertArrayEquals(new double[]{3, 6}, (double[]) session.invoke(scale, new double[]{1, 2}, 3.0), 0);
                assertThrows(IllegalArgumentException.class, () -> session.invoke(failure, -1));
                assertEquals(42, session.invoke(failure, 42));
                assertEquals(3, session.invoke(counter));
                assertEquals(pid, session.pid());
            }
            assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
            assertThrows(IOException.class, () -> session.invoke(counter));
            session.close();

            try (var next = IrkutScientificTypedSdk.openSession(counter, catalog, jdk)) {
                assertEquals(1, next.invoke(counter));
                assertThrows(IOException.class, () -> next.invoke(scale, "wrong", 1.0));
                assertThrows(IOException.class, () -> next.invoke(counter));
            }
        } finally {
            try (var files = Files.walk(temp)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static IrkutScientificTypedSdk.Function find(List<IrkutScientificTypedSdk.Function> methods, String name) {
        return methods.stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }
}
