package org.irkut.idea.diagnostics;

import org.junit.Test;
import org.irkut.idea.IrkutCompilerTestEnvironment;
import java.nio.file.Path;

import static org.junit.Assert.*;

public final class IrkutCompilerRunnerTest {
    @Test
    public void checksUnsavedSourceWithoutModifyingProjectFiles() throws Exception {
        Path jar = IrkutCompilerTestEnvironment.compilerJar();
        Path java = IrkutCompilerTestEnvironment.javaFor(jar);
        String text = "вывести(НетТакогоИмени)\n";
        IrkutDiagnosticsJson.Result result = IrkutCompilerRunner.check(jar, text, java, () -> {});
        assertFalse(result.success());
        assertEquals(1, result.problems().size());
        assertEquals("ИРК-ИМЯ-0001", result.problems().get(0).code());
        IrkutUtf8Ranges.Range range = IrkutUtf8Ranges.fromBytes(text, result.problems().get(0).startByte(), result.problems().get(0).endByte());
        assertNotNull(range);
        assertEquals("НетТакогоИмени", text.substring(range.start(), range.end()));
    }

    @Test
    public void succeedsOnValidSource() throws Exception {
        Path jar = IrkutCompilerTestEnvironment.compilerJar();
        Path java = IrkutCompilerTestEnvironment.javaFor(jar);
        IrkutDiagnosticsJson.Result result = IrkutCompilerRunner.check(jar, "вывести(42)", java, () -> {});
        assertTrue(result.success());
        assertTrue(result.problems().isEmpty());
    }
    @Test
    public void checksManagedProjectWithExplicitClasspath() throws Exception {
        Path jar = IrkutCompilerTestEnvironment.compilerJar();
        Path javaExecutable = IrkutCompilerTestEnvironment.javaFor(jar);
        Path root = java.nio.file.Files.createTempDirectory("irkut-idea-managed-");
        try {
            Path src = root.resolve("src/main/irk/main.irk");
            java.nio.file.Files.createDirectories(src.getParent());
            java.nio.file.Files.writeString(root.resolve("build.gradle"), "plugins { id 'java' }\n");
            java.nio.file.Files.writeString(root.resolve("irk.toml"), """
                    [project]
                    name = "DiagnosticTest"
                    version = "2.0.0"
                    kind = "library"
                    [build]
                    target = "jvm"
                    jvm_target = 27
                    gradle_integration = "managed"
                    """);
            Path classes = root.resolve("java-classes");
            java.nio.file.Files.createDirectories(classes);
            Path helper = root.resolve("Addition.java");
            java.nio.file.Files.writeString(helper, "package fixture; public class Addition { public static int add(int a, int b) { return a+b; } }");
            String javacName = javaExecutable.getFileName().toString().endsWith(".exe") ? "javac.exe" : "javac";
            Path javac = javaExecutable.resolveSibling(javacName);
            var process = new ProcessBuilder(javac.toString(), "-d", classes.toString(), helper.toString()).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(output, 0, process.waitFor());
            String text = """
                    модуль интеграция
                    подключить fixture.Addition
                    класс Калькулятор {
                        общий функция ответ() целое32 { вернуть Addition.add(40, 2) }
                    }
                    """;
            java.nio.file.Files.writeString(src, text);
            var correct = IrkutCompilerRunner.checkProject(jar, text, javaExecutable, root, src, classes.toString(), () -> {});
            assertTrue(correct.problems().toString(), correct.success());
            assertFalse(IrkutCompilerRunner.checkProject(jar, text, javaExecutable, root, src, "", () -> {}).success());
            assertTrue(IrkutCompilerRunner.checkProject(jar, text + "\n", javaExecutable, root, src, classes.toString(), () -> {}).problems().isEmpty());
        } finally {
            try (var paths = java.nio.file.Files.walk(root)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) java.nio.file.Files.deleteIfExists(path);
            }
        }
    }
}
