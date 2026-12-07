package org.irkut.idea.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class IrkutProjectGenerator {
    public enum Kind { APPLICATION, LIBRARY }
    public enum Build { STANDALONE, GRADLE }

    public record Options(String name, Kind kind, Build build, boolean sample, Path sdk) {}

    private IrkutProjectGenerator() {}

    public static Map<String, String> files(Options options) {
        String name = options.name();
        if (name == null || name.isBlank() || name.chars().anyMatch(c -> c < 32 || c == '"' || c == '\\' || c == '/'))
            throw new IllegalArgumentException("Invalid Irkut project name");
        boolean app = options.kind() == Kind.APPLICATION;
        boolean gradle = options.build() == Build.GRADLE;
        var files = new LinkedHashMap<String, String>();
        StringBuilder manifest = new StringBuilder("[project]\nname = \"").append(name)
                .append("\"\nversion = \"0.1.0\"\nkind = \"").append(app ? "application" : "library")
                .append("\"\n\n[build]\ntarget = \"jvm\"\njvm_target = 27\n");
        if (app) manifest.append("entry = \"src/main/irk/main.irk\"\n");
        if (gradle) {
            Path sdk = options.sdk();
            if (sdk == null || !Files.isRegularFile(sdk.resolve("dist/irkut-compiler.jar"))
                    || !Files.isRegularFile(sdk.resolve("gradle-plugin/build.gradle.kts")))
                throw new IllegalArgumentException("Gradle requires a full Irkut SDK with dist/irkut-compiler.jar and gradle-plugin/");
            String root = kotlinString(sdk.toAbsolutePath().normalize().toString().replace('\\', '/'));
            manifest.append("gradle_integration = \"managed\"\n");
            files.put("settings.gradle.kts", "pluginManagement {\n    includeBuild(\"" + root
                    + "/gradle-plugin\")\n}\nrootProject.name = \"" + kotlinString(name) + "\"\n");
            files.put("build.gradle.kts", """
                    plugins {
                        id("org.irkut.jvm")
                    }

                    version = "0.1.0"

                    repositories {
                        mavenCentral()
                    }

                    dependencies {
                        irkutCompiler(files("%s/dist/irkut-compiler.jar"))
                    }

                    java {
                        toolchain.languageVersion = JavaLanguageVersion.of(27)
                    }
                    """.formatted(root));
        }
        files.put("irk.toml", manifest.toString());
        files.put(".gitignore", ".idea/\n*.iml\n.gradle/\n.irkut/\nbuild/\nout/\n");
        if (options.sample()) {
            if (app) files.put("src/main/irk/main.irk", "вывести(\"Привет, Иркут!\")\n");
            else files.put("src/main/irk/Пример.irk", "класс Пример {\n    функция удвоить(число целое32) целое32 {\n        вернуть число * 2\n    }\n}\n");
            files.put("src/test/irk/пример.irk", "вывести(2 + 2)\n");
            files.put("src/test/irk/пример.stdout", "4\n");
        }
        return Map.copyOf(files);
    }

    public static void generate(Path directory, Options options) throws IOException {
        Path root = directory.toAbsolutePath().normalize();
        Map<String, String> files = files(options);
        List<String> dirs = List.of("src/main/irk", "src/main/resources", "src/test/irk");
        for (String relative : dirs) checkPath(root, root.resolve(relative), false);
        for (String relative : files.keySet()) {
            Path target = root.resolve(relative);
            if (relative.equals(".gitignore") && Files.isRegularFile(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) continue;
            checkPath(root, target, true);
        }
        Files.createDirectories(root);
        for (String relative : dirs) Files.createDirectories(root.resolve(relative));
        for (var entry : files.entrySet()) {
            Path file = root.resolve(entry.getKey());
            if (entry.getKey().equals(".gitignore") && Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) continue;
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        }
    }

    private static void checkPath(Path root, Path target, boolean file) throws IOException {
        if (file && Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            if (target.equals(root.resolve(".gitignore"))) throw new IOException("Project already contains .gitignore");
            throw new IOException("Project file already exists: " + target);
        }
        for (Path parent = file ? target.getParent() : target; parent != null && parent.startsWith(root); parent = parent.getParent()) {
            if (Files.isSymbolicLink(parent) || Files.exists(parent) && !Files.isDirectory(parent))
                throw new IOException("Invalid project directory: " + parent);
        }
    }

    private static String kotlinString(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$");
    }
}
