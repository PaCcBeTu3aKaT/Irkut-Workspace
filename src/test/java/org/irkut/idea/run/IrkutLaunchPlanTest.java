package org.irkut.idea.run;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.*;

public final class IrkutLaunchPlanTest {
    @Test
    public void runAndBuildFile() throws Exception {
        Path tmp = Files.createTempDirectory("irkut-launch-");
        Path file = tmp.resolve("пример.irk");
        Path jar = tmp.resolve("compiler.jar");
        Path java = tmp.resolve("java.exe");
        try {
            Files.writeString(file, "вывести(42)");
            Files.writeString(jar, "test");
            Files.writeString(java, "test");
            IrkutLaunchPlan.Command run = IrkutLaunchPlan.create(
                    IrkutLaunchPlan.Mode.RUN, file, jar, java, null);
            assertEquals("run", run.arguments().get(6));
            assertEquals(file.toAbsolutePath().toString(), run.arguments().get(7));
            assertEquals(tmp, run.directory());
            assertEquals("build", IrkutLaunchPlan.create(
                    IrkutLaunchPlan.Mode.BUILD, file, jar, java, null).arguments().get(6));
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(jar);
            Files.deleteIfExists(java);
            Files.deleteIfExists(tmp);
        }
    }

    @Test
    public void projectAndGradleBuild() throws Exception {
        Path tmp = Files.createTempDirectory("irkut-gradle-");
        Path java = tmp.resolve("java");
        Path jar = tmp.resolve("compiler.jar");
        Path gradle = tmp.resolve("gradle");
        try {
            Files.writeString(tmp.resolve("irk.toml"), "[project]\nname=\"Test\"\n");
            Files.writeString(tmp.resolve("build.gradle"), "plugins {}\n");
            Files.writeString(java, "test");
            Files.writeString(jar, "test");
            Files.writeString(gradle, "test");
            IrkutLaunchPlan.Command build = IrkutLaunchPlan.create(
                    IrkutLaunchPlan.Mode.BUILD, tmp, jar, java, null);
            assertEquals("--project", build.arguments().get(7));
            assertEquals(tmp.toString(), build.arguments().get(8));
            IrkutLaunchPlan.Command gradleBuild = IrkutLaunchPlan.create(
                    IrkutLaunchPlan.Mode.GRADLE_BUILD, tmp, null, null, gradle);
            assertEquals(List.of(gradle.toString(), "--console=plain", "build"), gradleBuild.arguments());
            assertEquals("runIrkut", IrkutLaunchPlan.create(
                    IrkutLaunchPlan.Mode.GRADLE_RUN, tmp, null, null, gradle).arguments().get(2));
        } finally {
            Files.deleteIfExists(tmp.resolve("irk.toml"));
            Files.deleteIfExists(tmp.resolve("build.gradle"));
            Files.deleteIfExists(java);
            Files.deleteIfExists(jar);
            Files.deleteIfExists(gradle);
            Files.deleteIfExists(tmp);
        }
    }

    @Test
    public void invalidArgumentsRejected() throws Exception {
        Path directory = Files.createTempDirectory("irkut-bad-");
        try {
            assertThrows(IllegalArgumentException.class, () -> IrkutLaunchPlan.source("", directory.toString()));
            assertThrows(IllegalArgumentException.class, () -> IrkutLaunchPlan.source(directory.toString(), null));
            assertThrows(IllegalArgumentException.class, () -> IrkutLaunchPlan.create(
                    IrkutLaunchPlan.Mode.GRADLE_BUILD, directory, null, null, null));
        } finally {
            Files.deleteIfExists(directory);
        }
    }

    @Test
    public void relativeFileAndGradleWrapper() throws Exception {
        Path root = Files.createTempDirectory("irkut-wrapper-");
        String old = System.getProperty("os.name");
        try {
            Path source = root.resolve("hello.irk");
            Path wrapper = root.resolve("gradlew.bat");
            Files.writeString(source, "вывести(42)");
            Files.writeString(wrapper, "@echo off");
            assertEquals(source, IrkutLaunchPlan.source("hello.irk", root.toString()));
            System.setProperty("os.name", "Windows 11");
            assertEquals(wrapper, IrkutLaunchPlan.findGradle(root, ""));
        } finally {
            if (old == null) System.clearProperty("os.name");
            else System.setProperty("os.name", old);
            Files.deleteIfExists(root.resolve("hello.irk"));
            Files.deleteIfExists(root.resolve("gradlew.bat"));
            Files.deleteIfExists(root);
        }
    }

    @Test
    public void configuredSdkTakesPrecedence() throws Exception {
        Path sdk = Files.createTempDirectory("irkut-sdk-");
        try {
            Path dist = Files.createDirectories(sdk.resolve("dist"));
            Path jar = dist.resolve("irkut-compiler.jar");
            Files.writeString(jar, "compiler");
            assertEquals(jar, org.irkut.idea.diagnostics.IrkutCompilerLocator.find(null, sdk.toString()));
        } finally {
            Files.deleteIfExists(sdk.resolve("dist/irkut-compiler.jar"));
            Files.deleteIfExists(sdk.resolve("dist"));
            Files.deleteIfExists(sdk);
        }
    }

    @Test
    public void moduleFlagsAndManagedGradleTask() throws Exception {
        Path tmp = Files.createTempDirectory("irkut-2-launch-");
        try {
            Path file = Files.writeString(tmp.resolve("main.irk"), "вывести(42)");
            Path jar = Files.writeString(tmp.resolve("compiler.jar"), "test");
            Path java = Files.writeString(Files.createDirectories(tmp.resolve("jdk/bin")).resolve("java"), "test");
            var run = IrkutLaunchPlan.create(IrkutLaunchPlan.Mode.RUN, file, jar, java, null,
                    "libs/a.jar", false, "Java FX/lib", "javafx.controls,javafx.fxml");
            assertEquals(List.of("--classpath", "libs/a.jar", "--module-path", "Java FX/lib", "--add-modules", "javafx.controls,javafx.fxml"),
                    run.arguments().subList(8, run.arguments().size()));
            Files.writeString(tmp.resolve("irk.toml"), "[build]\ngradle_integration = \"managed\"\n");
            Files.writeString(tmp.resolve("build.gradle.kts"), "plugins {}\n");
            assertTrue(IrkutLaunchPlan.managedProject(tmp));
            Path gradle = Files.writeString(tmp.resolve("gradle"), "test");
            var test = IrkutLaunchPlan.create(IrkutLaunchPlan.Mode.GRADLE_TEST, tmp, jar, java, gradle);
            assertTrue(test.arguments().contains("testIrkut"));
            assertTrue(test.arguments().contains("-Dorg.gradle.java.home=" + tmp.resolve("jdk")));
        } finally {
            try (var stream = Files.walk(tmp)) {
                for (Path path : stream.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
