package org.irkut.idea.science;

import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import static org.junit.Assert.*;

public class IrkutScientificRuntimeTest {
    @Test public void resolvesOnlyExactCommonsDependencyAndKeepsCoreUsableWithoutIt() throws Exception {
        Path root = Files.createTempDirectory("science-runtime-");
        try {
            Path core = Files.createFile(root.resolve("irkut-science-core.jar"));
            Path optional = Files.createFile(root.resolve("irkut-science-commons.jar"));
            assertEquals(List.of(core, optional), IrkutScientificRuntime.classpath(core, List.of(core, optional)));
            assertThrows(java.io.IOException.class, () -> IrkutScientificRuntime.classpath(optional, List.of(core, optional)));
            Path lib = Files.createDirectory(root.resolve("lib"));
            Path commons = lib.resolve(IrkutScientificRuntime.COMMONS);
            try (var out = new JarOutputStream(Files.newOutputStream(commons))) {
                out.putNextEntry(new JarEntry("org/apache/commons/math3/linear/RealMatrix.class"));
                out.write(0);
                out.closeEntry();
            }
            assertEquals(List.of(optional, core, commons.toRealPath()), IrkutScientificRuntime.classpath(optional, List.of(core, optional)));
            Files.copy(commons, root.resolve(IrkutScientificRuntime.COMMONS));
            assertThrows(java.io.IOException.class, () -> IrkutScientificRuntime.classpath(optional, List.of(core, optional)));
        } finally { cleanup(root); }
    }

    @Test public void enablesVectorOnlyWhenCoreAndModuleArePresent() throws Exception {
        Path root = Files.createTempDirectory("science-jdk-");
        try {
            Path core = root.resolve("irkut-science-core.jar");
            Files.writeString(root.resolve("release"), "MODULES=\"java.base jdk.incubator.vector\"\n");
            assertEquals(List.of("--add-modules", "jdk.incubator.vector"), IrkutScientificRuntime.vectorOptions(root, List.of(core)));
            assertEquals(List.of(), IrkutScientificRuntime.vectorOptions(root, List.of()));
            Files.writeString(root.resolve("release"), "MODULES=\"java.base\"\n");
            assertEquals(List.of(), IrkutScientificRuntime.vectorOptions(root, List.of(core)));
        } finally { cleanup(root); }
    }

    private static void cleanup(Path root) throws Exception {
        try (var files = Files.walk(root)) {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
