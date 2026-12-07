package org.irkut.idea.sdk;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.*;

public final class IrkutJavaDiscoveryTest {
    @Test
    public void findsCompatibleJdkInNestedInstallationRoot() throws Exception {
        Path root = Files.createTempDirectory("irkut-jdk-discovery-");
        try {
            fakeJdk(root.resolve("a-old"), 21);
            Path expected = fakeJdk(root.resolve("b-vendor").resolve("jdk-27"), 27);
            assertEquals(expected.toRealPath(), IrkutJavaExecutable.findInstalled(27, List.of(root)));
            assertNull(IrkutJavaExecutable.findInstalled(28, List.of(root)));
            assertNull(IrkutJavaExecutable.find(root.resolve("a-old").toString(), 27, expected.toString()));
        } finally {
            try (var stream = Files.walk(root)) {
                for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private Path fakeJdk(Path home, int version) throws Exception {
        Path bin = Files.createDirectories(home.resolve("bin"));
        Files.writeString(home.resolve("release"), "JAVA_VERSION=\"" + version + ".0.1\"\n");
        Path java = Files.writeString(bin.resolve(System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
                .contains("win") ? "java.exe" : "java"), "test");
        java.toFile().setExecutable(true);
        return java;
    }
}
