package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import org.irkut.idea.sdk.IrkutJavaExecutable;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class IrkutScientificSdkTest {
    @Test public void onlySupportedPublicCatalogSignaturesAreOffered() {
        var path = Path.of("sdk.jar");
        var one = new IrkutSdkCatalog.Member("sin", "method", true, List.of(), "", "(D)D");
        var two = new IrkutSdkCatalog.Member("pow", "method", true, List.of(), "", "(DD)D");
        var bad = new IrkutSdkCatalog.Member("other", "method", false, List.of(), "", "(D)D");
        var array = new IrkutSdkCatalog.Member("array", "method", true, List.of(), "", "([D)D");
        var type = new IrkutSdkCatalog.Type("иркут.мат.Мат", "иркут.мат", "Мат", List.of(one, two, bad, array), path, true);
        var catalog = new IrkutSdkCatalog.Catalog(List.of(path), Map.of(type.qualifiedName(), type), List.of());
        var result = IrkutScientificSdk.functions(catalog);
        assertEquals(2, result.size());
        assertEquals("pow", result.get(0).name());
        assertEquals(2, result.get(0).arity());
        assertEquals("sin", result.get(1).name());
        assertTrue(IrkutScientificSdk.functions(IrkutSdkCatalog.empty()).isEmpty());
    }

    @Test public void discoversAndInvokesCompiledJarInSeparateJvm() throws Exception {
        Path temp = Files.createTempDirectory("irkut-sdk-integration-");
        try {
            Path src = temp.resolve("Пример.java");
            Path classes = Files.createDirectory(temp.resolve("classes"));
            Files.writeString(src, """
                    package иркут.наука;
                    public class Пример {
                        public static double квадрат(double x) { return x * x; }
                        public static double сумма(double x, double y) { return x + y; }
                        public static double корень(double x) { return Math.sqrt(x); }
                        private static double скрытая(double x) { return x; }
                        public double объект(double x) { return x; }
                    }
                    """);
            var compiler = ToolProvider.getSystemJavaCompiler();
            assertNotNull("Tests require a JDK, not a JRE", compiler);
            assertEquals(0, compiler.run(null, null, null, "-encoding", "UTF-8", "--release", "21",
                    "-d", classes.toString(), src.toString()));
            Path jar = temp.resolve("science.jar");
            try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
                out.putNextEntry(new JarEntry("иркут/наука/Пример.class"));
                Files.copy(classes.resolve("иркут/наука/Пример.class"), out);
                out.closeEntry();
            }
            var catalog = IrkutSdkCatalog.read(List.of(jar));
            var functions = IrkutScientificSdk.functions(catalog);
            assertEquals(3, functions.size());
            var square = functions.stream().filter(f -> f.name().equals("квадрат")).findFirst().orElseThrow();
            var sum = functions.stream().filter(f -> f.name().equals("сумма")).findFirst().orElseThrow();
            var root = functions.stream().filter(f -> f.name().equals("корень")).findFirst().orElseThrow();
            assertEquals(21, IrkutScientificSdk.requiredVersion(square));
            String javaHome = System.getProperty("java.home");
            var executable = IrkutJavaExecutable.find(javaHome, 21, null);
            assertNotNull("Test JVM must have a usable java launcher", executable);
            assertEquals(49.0, IrkutScientificSdk.invoke(square, catalog, javaHome, 7), 0);
            assertEquals(3.75, IrkutScientificSdk.invoke(sum, catalog, javaHome, 1.25, 2.5), 0);
            assertTrue(Double.isNaN(IrkutScientificSdk.invoke(root, catalog, javaHome, -1)));
            assertThrows(IllegalArgumentException.class, () -> IrkutScientificSdk.invoke(sum, catalog, javaHome, 1));
        } finally {
            try (var files = Files.walk(temp)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    @Test public void protocolRequiresExactlyOneNumericResult() throws Exception {
        assertEquals(2.5, IrkutScientificSdk.decode("log\nIRKUT_SCIENCE_RESULT=2.5\n"), 0);
        assertTrue(Double.isNaN(IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=NaN")));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("empty"));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=oops"));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=1\nIRKUT_SCIENCE_RESULT=2"));
    }
}
