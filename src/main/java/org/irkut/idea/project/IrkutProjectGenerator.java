package org.irkut.idea.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class IrkutProjectGenerator {
    public enum Kind {
        APPLICATION(false), LIBRARY(false), JAVAFX(true), GAME_2D(true), GAME_3D(true), SCIENCE(true), SERVER(false);

        private final boolean gradleRequired;
        Kind(boolean gradleRequired) { this.gradleRequired = gradleRequired; }
        public boolean requiresGradle() { return gradleRequired; }
    }
    public enum Build { STANDALONE, GRADLE }

    public enum Naming { RUSSIAN, ENGLISH }
    public enum Layout { MINIMAL, EXTENDED }

    public record Options(String name, Kind kind, Build build, boolean sample, Path sdk,
                          Naming naming, Layout layout, boolean tests, boolean readme) {
        public Options(String name, Kind kind, Build build, boolean sample, Path sdk) {
            this(name, kind, build, sample, sdk, Naming.ENGLISH, Layout.MINIMAL, sample, true);
        }
        public Options {
            java.util.Objects.requireNonNull(kind);
            java.util.Objects.requireNonNull(build);
            java.util.Objects.requireNonNull(naming);
            java.util.Objects.requireNonNull(layout);
        }
    }

    public static String entryPath(Options options) {
        return "src/main/irk/" + (options.naming() == Naming.RUSSIAN ? "главная.irk" : "main.irk");
    }

    private static String libraryPath(Options options) {
        return "src/main/irk/" + (options.naming() == Naming.RUSSIAN ? "Пример.irk" : "Example.irk");
    }

    private static String testStem(Options options) {
        return "src/test/irk/" + (options.naming() == Naming.RUSSIAN ? "пример" : "example");
    }

    public static List<String> directories(Options options) {
        var dirs = new java.util.ArrayList<>(List.of("src/main/irk", "src/main/resources", "src/test/irk"));
        dirs.addAll(IrkutProjectPreset.directories(options));
        return List.copyOf(dirs);
    }

    private static final List<String> WRAPPER_FILES = List.of(
            "gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties");

    private IrkutProjectGenerator() {}

    public static Map<String, String> files(Options options) {
        String name = options.name();
        if (name == null || name.isBlank() || name.chars().anyMatch(c -> c < 32 || c == '"' || c == '\\' || c == '/'))
            throw new IllegalArgumentException("Invalid Irkut project name");
        boolean app = options.kind() != Kind.LIBRARY;
        boolean gradle = options.build() == Build.GRADLE;
        if (options.kind().requiresGradle() && !gradle)
            throw new IllegalArgumentException("The selected template requires Gradle");
        var files = new LinkedHashMap<String, String>();
        StringBuilder manifest = new StringBuilder("[project]\nname = \"").append(name)
                .append("\"\nversion = \"0.1.0\"\nkind = \"").append(app ? "application" : "library")
                .append("\"\n\n[build]\ntarget = \"jvm\"\njvm_target = 27\n");
        if (app) manifest.append("entry = \"").append(entryPath(options)).append("\"\n");
        manifest.append(IrkutProjectPreset.manifestExtras(options.kind()));
        if (gradle) {
            Path sdk = options.sdk();
            if (sdk == null || !Files.isRegularFile(sdk.resolve("dist/irkut-compiler.jar"))
                    || !Files.isRegularFile(sdk.resolve("gradle-plugin/build.gradle.kts")))
                throw new IllegalArgumentException("Gradle requires a full Irkut SDK with dist/irkut-compiler.jar and gradle-plugin/");
            String root = kotlinString(sdk.toAbsolutePath().normalize().toString().replace('\\', '/'));
            manifest.append("gradle_integration = \"managed\"\n");
            files.put("settings.gradle.kts", "pluginManagement {\n    includeBuild(\"" + root
                    + "/gradle-plugin\")\n}\nrootProject.name = \"" + kotlinString(name) + "\"\n");
            String extraDependencies = IrkutProjectPreset.dependencies(options.kind()).stripTrailing();
            String dependencies = extraDependencies.isEmpty() ? "" : extraDependencies.indent(4);
            files.put("build.gradle.kts", """
                    plugins {
                        id("org.irkut.jvm")
                    }

                    version = "0.1.0"

                    repositories {
                        mavenCentral()
                    }

                    %sdependencies {
                        irkutCompiler(files("%s/dist/irkut-compiler.jar"))
                    %s}

                    java {
                        toolchain.languageVersion = JavaLanguageVersion.of(27)
                    }
                    """.formatted(IrkutProjectPreset.gradlePrelude(options.kind()), root, dependencies));
        }
        files.put("irk.toml", manifest.toString());
        files.put(".gitignore", ".idea/\n*.iml\n.gradle/\n.irkut/\nbuild/\nout/\n");
        if (options.sample()) files.put(app ? entryPath(options) : libraryPath(options), IrkutProjectPreset.source(options));
        if (options.tests()) {
            files.put(testStem(options) + ".irk", IrkutProjectPreset.testSource());
            files.put(testStem(options) + ".stdout", IrkutProjectPreset.testOutput());
        }
        if (options.readme()) {
            String command = gradle ? "./gradlew build" : "irkut build";
            String text = options.naming() == Naming.RUSSIAN
                    ? "# " + name + "\n\nПрофиль: " + IrkutProjectPreset.profile(options.kind()) + "\n\nJDK 27, Иркут SDK.\n\nСборка: " + command + "\n"
                    : "# " + name + "\n\nProfile: " + IrkutProjectPreset.profile(options.kind()) + "\n\nJDK 27, Irkut SDK.\n\nBuild: " + command + "\n";
            files.put("README.md", text);
        }
        return java.util.Collections.unmodifiableMap(files);
    }

    public static void generate(Path directory, Options options) throws IOException {
        Path root = directory.toAbsolutePath().normalize();
        Map<String, String> files = files(options);
        List<String> dirs = directories(options);
        for (String relative : dirs) checkPath(root, root.resolve(relative), false);
        for (String relative : files.keySet()) {
            Path target = root.resolve(relative);
            if (optionalExisting(relative, target)) continue;
            checkPath(root, target, true);
        }
        Map<String, byte[]> wrapper = options.build() == Build.GRADLE ? wrapperFiles() : Map.of();
        for (String relative : wrapper.keySet()) checkPath(root, root.resolve(relative), true);
        Files.createDirectories(root);
        for (String relative : dirs) Files.createDirectories(root.resolve(relative));
        for (var entry : files.entrySet()) {
            Path file = root.resolve(entry.getKey());
            if (optionalExisting(entry.getKey(), file)) continue;
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        }
        for (var entry : wrapper.entrySet()) {
            Path file = root.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.write(file, entry.getValue(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            if (entry.getKey().equals("gradlew") && Files.getFileStore(file).supportsFileAttributeView("posix")) {
                var permissions = Files.getPosixFilePermissions(file);
                permissions.add(java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE);
                Files.setPosixFilePermissions(file, permissions);
            }
        }
    }

    private static boolean optionalExisting(String relative, Path file) {
        return (relative.equals(".gitignore") || relative.equals("README.md"))
                && Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    private static Map<String, byte[]> wrapperFiles() throws IOException {
        var result = new LinkedHashMap<String, byte[]>();
        for (String path : WRAPPER_FILES) {
            try (var input = IrkutProjectGenerator.class.getResourceAsStream("/projectTemplates/gradle/" + path)) {
                if (input == null) throw new IOException("Missing Gradle Wrapper resource: " + path);
                result.put(path, input.readAllBytes());
            }
        }
        return result;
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
