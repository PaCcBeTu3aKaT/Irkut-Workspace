package org.irkut.idea.project;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

import static org.junit.Assert.*;

public class IrkutProjectGeneratorTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void generatesConsoleProject() throws IOException {
        Path root = temp.newFolder().toPath();
        IrkutProjectGenerator.generate(root, options("Тест", IrkutProjectGenerator.Kind.APPLICATION, true));
        String manifest = Files.readString(root.resolve("irk.toml"));
        assertTrue(manifest.contains("kind = \"application\""));
        assertTrue(manifest.contains("jvm_target = 27"));
        assertTrue(manifest.contains("entry = \"src/main/irk/main.irk\""));
        assertTrue(Files.isRegularFile(root.resolve("src/main/irk/main.irk")));
        assertEquals("4\n", Files.readString(root.resolve("src/test/irk/пример.stdout")));
    }

    @Test public void generatesLibraryWithoutEntry() throws IOException {
        Path root = temp.newFolder().toPath();
        IrkutProjectGenerator.generate(root, options("Библиотека", IrkutProjectGenerator.Kind.LIBRARY, true));
        String manifest = Files.readString(root.resolve("irk.toml"));
        assertTrue(manifest.contains("kind = \"library\""));
        assertFalse(manifest.contains("entry ="));
        assertTrue(Files.isRegularFile(root.resolve("src/main/irk/Пример.irk")));
    }

    @Test public void createsEmptyLayoutWithoutSample() throws IOException {
        Path root = temp.newFolder().toPath();
        IrkutProjectGenerator.generate(root, options("Пустой", IrkutProjectGenerator.Kind.APPLICATION, false));
        assertTrue(Files.isDirectory(root.resolve("src/main/irk")));
        assertTrue(Files.isDirectory(root.resolve("src/test/irk")));
        assertFalse(Files.exists(root.resolve("src/main/irk/main.irk")));
    }

    @Test public void refusesToOverwriteExistingFiles() throws IOException {
        Path root = temp.newFolder().toPath();
        Files.writeString(root.resolve("irk.toml"), "original");
        assertThrows(IOException.class, () -> IrkutProjectGenerator.generate(root, options("Тест", IrkutProjectGenerator.Kind.APPLICATION, true)));
        assertEquals("original", Files.readString(root.resolve("irk.toml")));
        assertFalse(Files.exists(root.resolve("src")));
    }

    @Test public void preservesExistingGitIgnore() throws IOException {
        Path root = temp.newFolder().toPath();
        Files.writeString(root.resolve(".gitignore"), "custom/\n");
        IrkutProjectGenerator.generate(root, options("Тест", IrkutProjectGenerator.Kind.APPLICATION, true));
        assertEquals("custom/\n", Files.readString(root.resolve(".gitignore")));
        assertTrue(Files.isRegularFile(root.resolve("irk.toml")));
    }

    @Test public void requiresFullSdkForGradle() throws IOException {
        Path root = temp.newFolder().toPath();
        var options = new IrkutProjectGenerator.Options("Тест", IrkutProjectGenerator.Kind.APPLICATION, IrkutProjectGenerator.Build.GRADLE, true, root);
        assertThrows(IllegalArgumentException.class, () -> IrkutProjectGenerator.files(options));
    }

    @Test public void generatesManagedGradleConfiguration() throws IOException {
        Path root = temp.newFolder().toPath();
        Path sdk = temp.newFolder().toPath();
        Files.createDirectories(sdk.resolve("dist"));
        Files.createDirectories(sdk.resolve("gradle-plugin"));
        Files.createFile(sdk.resolve("dist/irkut-compiler.jar"));
        Files.createFile(sdk.resolve("gradle-plugin/build.gradle.kts"));
        var options = new IrkutProjectGenerator.Options("Тест", IrkutProjectGenerator.Kind.APPLICATION, IrkutProjectGenerator.Build.GRADLE, true, sdk);
        IrkutProjectGenerator.generate(root, options);
        assertTrue(Files.readString(root.resolve("irk.toml")).contains("gradle_integration = \"managed\""));
        assertTrue(Files.readString(root.resolve("settings.gradle.kts")).contains("includeBuild("));
        assertTrue(Files.readString(root.resolve("build.gradle.kts")).contains("JavaLanguageVersion.of(27)"));
        assertFalse(Files.exists(root.resolve("irk.lock")));
    }

    private static IrkutProjectGenerator.Options options(String name, IrkutProjectGenerator.Kind kind, boolean sample) {
        return new IrkutProjectGenerator.Options(name, kind, IrkutProjectGenerator.Build.STANDALONE, sample, null);
    }
}
