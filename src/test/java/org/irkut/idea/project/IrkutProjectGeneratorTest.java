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
        assertEquals("4\n", Files.readString(root.resolve("src/test/irk/example.stdout")));
    }

    @Test public void generatesLibraryWithoutEntry() throws IOException {
        Path root = temp.newFolder().toPath();
        IrkutProjectGenerator.generate(root, options("Библиотека", IrkutProjectGenerator.Kind.LIBRARY, true));
        String manifest = Files.readString(root.resolve("irk.toml"));
        assertTrue(manifest.contains("kind = \"library\""));
        assertFalse(manifest.contains("entry ="));
        assertTrue(Files.isRegularFile(root.resolve("src/main/irk/Example.irk")));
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
        assertTrue(Files.isRegularFile(root.resolve("gradlew")));
        assertTrue(Files.isRegularFile(root.resolve("gradlew.bat")));
        assertTrue(Files.isRegularFile(root.resolve("gradle/wrapper/gradle-wrapper.jar")));
        assertTrue(Files.readString(root.resolve("gradle/wrapper/gradle-wrapper.properties")).contains("gradle-9.8.2-bin.zip"));
        try (var wrapper = new java.util.jar.JarFile(root.resolve("gradle/wrapper/gradle-wrapper.jar").toFile())) {
            assertNotNull(wrapper.getJarEntry("org/gradle/wrapper/GradleWrapperMain.class"));
        }
    }

    @Test public void generatesSpecializedPresets() throws IOException {
        Path sdk = temp.newFolder().toPath();
        Files.createDirectories(sdk.resolve("dist"));
        Files.createDirectories(sdk.resolve("gradle-plugin"));
        Files.createFile(sdk.resolve("dist/irkut-compiler.jar"));
        Files.createFile(sdk.resolve("gradle-plugin/build.gradle.kts"));
        var cases = java.util.Map.of(
                IrkutProjectGenerator.Kind.JAVAFX, "org.openjfx:javafx-controls",
                IrkutProjectGenerator.Kind.GAME_2D, "gdx-backend-lwjgl3:1.14.2",
                IrkutProjectGenerator.Kind.GAME_3D, "gdx-backend-lwjgl3:1.14.2",
                IrkutProjectGenerator.Kind.SCIENCE, "commons-math3:3.6.1");
        for (var entry : cases.entrySet()) {
            var kind = entry.getKey();
            assertTrue(kind.requiresGradle());
            var project = temp.newFolder().toPath();
            var options = new IrkutProjectGenerator.Options("Тест", kind, IrkutProjectGenerator.Build.GRADLE, true, sdk);
            IrkutProjectGenerator.generate(project, options);
            assertTrue(Files.readString(project.resolve("build.gradle.kts")).contains(entry.getValue()));
            assertTrue(Files.readString(project.resolve("irk.toml")).contains("kind = \"application\""));
            var source = Files.readString(project.resolve("src/main/irk/main.irk"));
            assertFalse(source.isBlank());
            if (kind == IrkutProjectGenerator.Kind.GAME_2D || kind == IrkutProjectGenerator.Kind.GAME_3D) {
                assertTrue(source.startsWith("подключить com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application\n"));
                assertTrue(source.contains("новый Lwjgl3Application(новый Game(), configuration)"));
            }
            assertThrows(IllegalArgumentException.class, () -> IrkutProjectGenerator.files(
                    new IrkutProjectGenerator.Options("Тест", kind, IrkutProjectGenerator.Build.STANDALONE, true, sdk)));
        }
    }

    @Test public void generatesServerWithoutExternalDependencies() throws IOException {
        Path root = temp.newFolder().toPath();
        IrkutProjectGenerator.generate(root, options("Сервер", IrkutProjectGenerator.Kind.SERVER, true));
        var source = Files.readString(root.resolve("src/main/irk/main.irk"));
        assertTrue(source.contains("HttpServer.create"));
        assertTrue(source.contains("127.0.0.1"));
        assertFalse(Files.exists(root.resolve("build.gradle.kts")));
        assertFalse(Files.exists(root.resolve("gradlew")));
    }

    @Test public void wrapperCollisionDoesNotCreateProjectFiles() throws IOException {
        Path root = temp.newFolder().toPath();
        Path sdk = temp.newFolder().toPath();
        Files.createDirectories(sdk.resolve("dist"));
        Files.createDirectories(sdk.resolve("gradle-plugin"));
        Files.createFile(sdk.resolve("dist/irkut-compiler.jar"));
        Files.createFile(sdk.resolve("gradle-plugin/build.gradle.kts"));
        Files.writeString(root.resolve("gradlew"), "original");
        var options = new IrkutProjectGenerator.Options("Тест", IrkutProjectGenerator.Kind.APPLICATION, IrkutProjectGenerator.Build.GRADLE, true, sdk);
        assertThrows(IOException.class, () -> IrkutProjectGenerator.generate(root, options));
        assertEquals("original", Files.readString(root.resolve("gradlew")));
        assertFalse(Files.exists(root.resolve("irk.toml")));
    }

    @Test public void russianNamesKeepToolchainRoots() throws IOException {
        Path root = temp.newFolder().toPath();
        var options = new IrkutProjectGenerator.Options("Тест", IrkutProjectGenerator.Kind.APPLICATION,
                IrkutProjectGenerator.Build.STANDALONE, true, null,
                IrkutProjectGenerator.Naming.RUSSIAN, IrkutProjectGenerator.Layout.MINIMAL, true, true);
        IrkutProjectGenerator.generate(root, options);
        assertTrue(Files.isRegularFile(root.resolve("src/main/irk/главная.irk")));
        assertTrue(Files.isRegularFile(root.resolve("src/test/irk/пример.stdout")));
        assertTrue(Files.readString(root.resolve("irk.toml")).contains("entry = \"src/main/irk/главная.irk\""));
        assertFalse(Files.exists(root.resolve("src/main/irk/main.irk")));
        assertTrue(Files.isDirectory(root.resolve("src/main/resources")));
    }

    @Test public void bothLanguagesAndLayoutsForEveryProfile() throws IOException {
        Path sdk = temp.newFolder().toPath();
        Files.createDirectories(sdk.resolve("dist"));
        Files.createDirectories(sdk.resolve("gradle-plugin"));
        Files.createFile(sdk.resolve("dist/irkut-compiler.jar"));
        Files.createFile(sdk.resolve("gradle-plugin/build.gradle.kts"));
        for (var kind : IrkutProjectGenerator.Kind.values()) {
            for (var language : IrkutProjectGenerator.Naming.values()) {
                for (var layout : IrkutProjectGenerator.Layout.values()) {
                    Path root = temp.newFolder().toPath();
                    var build = kind.requiresGradle() ? IrkutProjectGenerator.Build.GRADLE : IrkutProjectGenerator.Build.STANDALONE;
                    var options = new IrkutProjectGenerator.Options("Project", kind, build, true, sdk,
                            language, layout, false, false);
                    IrkutProjectGenerator.generate(root, options);
                    for (String dir : IrkutProjectGenerator.directories(options))
                        assertTrue(dir, Files.isDirectory(root.resolve(dir)));
                    boolean russian = language == IrkutProjectGenerator.Naming.RUSSIAN;
                    String path = kind == IrkutProjectGenerator.Kind.LIBRARY
                            ? "src/main/irk/" + (russian ? "Пример.irk" : "Example.irk")
                            : IrkutProjectGenerator.entryPath(options);
                    var source = Files.readString(root.resolve(path));
                    assertFalse(source.isBlank());
                    assertFalse(Files.exists(root.resolve("README.md")));
                    assertFalse(Files.exists(root.resolve("src/test/irk/example.irk")));
                    assertFalse(Files.exists(root.resolve("src/test/irk/пример.irk")));
                    if (kind == IrkutProjectGenerator.Kind.GAME_2D || kind == IrkutProjectGenerator.Kind.GAME_3D) {
                        assertTrue(source.contains(russian ? "класс Игра" : "класс Game"));
                        assertTrue(source.contains("подключить com.badlogic.gdx.ApplicationAdapter"));
                        assertEquals(layout == IrkutProjectGenerator.Layout.EXTENDED,
                                Files.isDirectory(root.resolve("src/main/resources/" + (russian ? "текстуры" : "textures"))));
                    }
                }
            }
        }
    }

    @Test public void extendedScienceRussianResultsAndIndependentTestOption() throws IOException {
        Path sdk = temp.newFolder().toPath();
        Files.createDirectories(sdk.resolve("dist"));
        Files.createDirectories(sdk.resolve("gradle-plugin"));
        Files.createFile(sdk.resolve("dist/irkut-compiler.jar"));
        Files.createFile(sdk.resolve("gradle-plugin/build.gradle.kts"));
        Path root = temp.newFolder().toPath();
        var options = new IrkutProjectGenerator.Options("Тест", IrkutProjectGenerator.Kind.SCIENCE,
                IrkutProjectGenerator.Build.GRADLE, false, sdk, IrkutProjectGenerator.Naming.RUSSIAN,
                IrkutProjectGenerator.Layout.EXTENDED, true, true);
        IrkutProjectGenerator.generate(root, options);
        assertTrue(Files.isDirectory(root.resolve("результаты/графики")));
        assertTrue(Files.isDirectory(root.resolve("src/main/resources/наборы_данных")));
        assertTrue(Files.isRegularFile(root.resolve("src/test/irk/пример.irk")));
        assertFalse(Files.exists(root.resolve("src/main/irk/главная.irk")));
    }

    private static IrkutProjectGenerator.Options options(String name, IrkutProjectGenerator.Kind kind, boolean sample) {
        return new IrkutProjectGenerator.Options(name, kind, IrkutProjectGenerator.Build.STANDALONE, sample, null);
    }
}
