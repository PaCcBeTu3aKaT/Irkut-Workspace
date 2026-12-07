package org.irkut.idea.project;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

final class IrkutProjectPreset {
    private static final String ROOT = "/projectTemplates/";

    private IrkutProjectPreset() {}

    static String profile(IrkutProjectGenerator.Kind kind) {
        return switch (kind) {
            case APPLICATION -> "console";
            case LIBRARY -> "library";
            case JAVAFX -> "desktop";
            case GAME_2D -> "game2d";
            case GAME_3D -> "game3d";
            case SCIENCE -> "science";
            case SERVER -> "server";
        };
    }

    static String source(IrkutProjectGenerator.Options options) {
        String language = options.naming() == IrkutProjectGenerator.Naming.RUSSIAN ? "ru" : "en";
        return read(profile(options.kind()) + "/" + language + ".irk");
    }

    static java.util.List<String> directories(IrkutProjectGenerator.Options options) {
        if (options.layout() == IrkutProjectGenerator.Layout.MINIMAL) return java.util.List.of();
        boolean russian = options.naming() == IrkutProjectGenerator.Naming.RUSSIAN;
        return read(profile(options.kind()) + "/directories.txt").lines()
                .filter(line -> !line.isBlank())
                .map(line -> line.split("\\|", -1))
                .map(pair -> pair[russian ? 1 : 0])
                .toList();
    }

    static String testSource() { return read("common/test.irk"); }
    static String testOutput() { return read("common/test.stdout"); }

    static String gradlePrelude(IrkutProjectGenerator.Kind kind) {
        if (kind != IrkutProjectGenerator.Kind.JAVAFX) return "";
        return """
                val fxVersion = "27.0.1"
                val hostOs = System.getProperty("os.name").lowercase(java.util.Locale.ROOT)
                val hostArch = System.getProperty("os.arch").lowercase(java.util.Locale.ROOT)
                val arm = hostArch in listOf("aarch64", "arm64")
                val fxPlatform = when {
                    hostOs.contains("linux") -> if (arm) "linux-aarch64" else "linux"
                    hostOs.contains("mac") -> if (arm) "mac-aarch64" else "mac"
                    hostOs.contains("windows") && !arm -> "win"
                    else -> error("Unsupported JavaFX platform: $hostOs / $hostArch")
                }

                """;
    }

    static String dependencies(IrkutProjectGenerator.Kind kind) {
        return switch (kind) {
            case JAVAFX -> """
                    implementation("org.openjfx:javafx-base:$fxVersion:$fxPlatform")
                    implementation("org.openjfx:javafx-graphics:$fxVersion:$fxPlatform")
                    implementation("org.openjfx:javafx-controls:$fxVersion:$fxPlatform")
                    """;
            case GAME_2D, GAME_3D -> """
                    implementation("com.badlogicgames.gdx:gdx:1.14.2")
                    implementation("com.badlogicgames.gdx:gdx-backend-lwjgl3:1.14.2")
                    runtimeOnly("com.badlogicgames.gdx:gdx-platform:1.14.2:natives-desktop")
                    """;
            case SCIENCE -> "implementation(\"org.apache.commons:commons-math3:3.6.1\")\n";
            default -> "";
        };
    }

    static String manifestExtras(IrkutProjectGenerator.Kind kind) {
        return switch (kind) {
            case JAVAFX, GAME_2D, GAME_3D -> "jvm_args = [\"--enable-native-access=ALL-UNNAMED\"]\n";
            default -> "";
        };
    }

    private static String read(String name) {
        try (InputStream input = IrkutProjectPreset.class.getResourceAsStream(ROOT + name)) {
            if (input == null) throw new IllegalStateException("Missing Irkut template: " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
