package org.irkut.idea.diagnostics;

import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public final class IrkutDiagnosticCacheKeyTest {
    @Test public void keyChangesWithSourceCompilerAndJdk() throws Exception {
        Path dir = Files.createTempDirectory("irkut-cache-key");
        try {
            Path bin = Files.createDirectory(dir.resolve("bin"));
            Path java = Files.writeString(bin.resolve("java"), "runtime");
            Path release = Files.writeString(dir.resolve("release"), "JAVA_VERSION=\"27\"");
            Path jar = Files.writeString(dir.resolve("compiler.jar"), "jar");
            Path path = dir.resolve("test.irk");
            var key = IrkutDiagnosticCacheKey.create(path, "вывести(1)", jar, java);
            assertNotNull(key);
            assertEquals(key, IrkutDiagnosticCacheKey.create(path, "вывести(1)", jar, java));
            assertNotEquals(key, IrkutDiagnosticCacheKey.create(path, "вывести(2)", jar, java));
            assertNotEquals(key, IrkutDiagnosticCacheKey.create(dir.resolve("other.irk"), "вывести(1)", jar, java));
            Files.writeString(jar, "different compiler");
            var changed = IrkutDiagnosticCacheKey.create(path, "вывести(1)", jar, java);
            assertNotEquals(key, changed);
            Files.writeString(release, "JAVA_VERSION=\"27.1\"");
            assertNotEquals(changed, IrkutDiagnosticCacheKey.create(path, "вывести(1)", jar, java));
            assertNull(IrkutDiagnosticCacheKey.create(path, "a".repeat(100_001), jar, java));
            Files.delete(jar);
            assertNull(IrkutDiagnosticCacheKey.create(path, "вывести(1)", jar, java));
        } finally {
            try (var files = Files.walk(dir)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
