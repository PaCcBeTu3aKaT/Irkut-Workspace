package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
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
        var internal = new IrkutSdkCatalog.Type("иркут.наука.внутреннее.Ядро", "иркут.наука.внутреннее", "Ядро",
                List.of(one), path, true);
        var catalog = new IrkutSdkCatalog.Catalog(List.of(path),
                Map.of(type.qualifiedName(), type, internal.qualifiedName(), internal), List.of());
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
            Path jar = temp.resolve("science.jar");
            try (var out = new JarOutputStream(Files.newOutputStream(jar));
                 var in = IrkutScientificSdkTest.class.getResourceAsStream("/иркут/наука/Пример.class")) {
                assertNotNull("Compiled fixture missing", in);
                out.putNextEntry(new JarEntry("иркут/наука/Пример.class"));
                in.transferTo(out);
                out.closeEntry();
            }
            var catalog = IrkutSdkCatalog.read(List.of(jar));
            var functions = IrkutScientificSdk.functions(catalog);
            assertEquals(3, functions.size());
            var square = functions.stream().filter(f -> f.name().equals("квадрат")).findFirst().orElseThrow();
            var sum = functions.stream().filter(f -> f.name().equals("сумма")).findFirst().orElseThrow();
            var root = functions.stream().filter(f -> f.name().equals("корень")).findFirst().orElseThrow();
            assertEquals(21, IrkutScientificSdk.requiredVersion(square));
            String javaHome = System.getProperty("irkut.science.test.java.home", System.getenv("JAVA_HOME"));
            if (javaHome == null) javaHome = System.getProperty("java.home");
            final String jdk = javaHome;
            var executable = IrkutJavaExecutable.find(javaHome, 21, null);
            assertNotNull("Test JVM must have a usable java launcher", executable);
            assertEquals(49.0, IrkutScientificSdk.invoke(square, catalog, jdk, 7), 0);
            assertEquals(3.75, IrkutScientificSdk.invoke(sum, catalog, jdk, 1.25, 2.5), 0);
            assertTrue(Double.isNaN(IrkutScientificSdk.invoke(root, catalog, jdk, -1)));
            assertEquals(List.of(0.0, 4.0, 49.0), IrkutScientificSdk.invokeBatch(square, catalog, jdk,
                    List.of(new double[]{0}, new double[]{2}, new double[]{7})));
            assertEquals(List.of(3.0, 7.0), IrkutScientificSdk.invokeBatch(sum, catalog, jdk,
                    List.of(new double[]{1, 2}, new double[]{3, 4})));
            assertThrows(IllegalArgumentException.class, () -> IrkutScientificSdk.invokeBatch(square, catalog, jdk, List.of()));
            assertThrows(IllegalArgumentException.class, () -> IrkutScientificSdk.invoke(sum, catalog, jdk, 1));
        } finally {
            try (var files = Files.walk(temp)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    @Test public void identifiersAreAsciiOnProcessCommandLine() {
        String encoded = IrkutScientificSdk.encodeIdentifier("иркут.математика.Математика");
        assertTrue(encoded.chars().allMatch(c -> c < 128));
        assertEquals("иркут.математика.Математика", new String(java.util.Base64.getDecoder().decode(encoded),
                java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test public void protocolRequiresExactlyOneNumericResult() throws Exception {
        assertEquals(2.5, IrkutScientificSdk.decode("log\nIRKUT_SCIENCE_RESULT=2.5\n"), 0);
        assertTrue(Double.isNaN(IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=NaN")));
        assertEquals(List.of(1.0, 2.0), IrkutScientificSdk.decodeBatch("IRKUT_SCIENCE_RESULT=1\nIRKUT_SCIENCE_RESULT=2", 2));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decodeBatch("IRKUT_SCIENCE_RESULT=1", 2));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("empty"));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=oops"));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=1\nIRKUT_SCIENCE_RESULT=2"));
    }
}
