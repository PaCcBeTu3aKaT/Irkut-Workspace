package org.irkut.idea.run;

import org.irkut.idea.sdk.IrkutJavaExecutable;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import static org.junit.Assert.*;

public final class IrkutJavaExecutableTest {
    @Test public void detectsCompilerClassVersionAndRejectsOldJdk() throws Exception {
        Path tmp = Files.createTempDirectory("irkut-java-version-");
        try {
            Path jar = tmp.resolve("compiler.jar");
            Manifest manifest = new Manifest();
            manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
            manifest.getMainAttributes().putValue("Main-Class", "irkut.cli.Main");
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
                out.putNextEntry(new JarEntry("irkut/cli/Main.class"));
                out.write(new byte[]{(byte)0xca, (byte)0xfe, (byte)0xba, (byte)0xbe, 0, 0, 0, 71});
                out.closeEntry();
            }
            assertEquals(27, IrkutJavaExecutable.requiredVersion(jar));
            Path old = fakeJdk(tmp.resolve("old"), "21.0.1");
            Path current = fakeJdk(tmp.resolve("new"), "27.0.1");
            assertNull(IrkutJavaExecutable.find(old.toString(), 27, current.toString()));
            assertEquals(current.toRealPath(), IrkutJavaExecutable.find(current.toString(), 27, null));
            assertEquals(27, IrkutJavaExecutable.version(current));
        } finally {
            try (var stream = Files.walk(tmp)) {
                for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
    private Path fakeJdk(Path home, String version) throws Exception {
        Path bin = Files.createDirectories(home.resolve("bin"));
        Files.writeString(home.resolve("release"), "JAVA_VERSION=\"" + version + "\"\n");
        Path file = Files.writeString(bin.resolve(System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win") ? "java.exe" : "java"), "test");
        file.toFile().setExecutable(true);
        return file;
    }
}
