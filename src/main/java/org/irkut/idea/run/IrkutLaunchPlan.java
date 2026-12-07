package org.irkut.idea.run;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class IrkutLaunchPlan {
    public enum Mode {
        RUN("Run Irkut"), BUILD("Build Irkut"), CHECK("Check Irkut"), TEST("Test Irkut"), GRADLE_BUILD("Gradle build"), GRADLE_RUN("Gradle runIrkut"), GRADLE_TEST("Gradle testIrkut");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public record Command(List<String> arguments, Path directory) {
        public Command {
            arguments = List.copyOf(arguments);
            Objects.requireNonNull(directory);
        }
    }

    public static boolean gradleMode(Mode mode) {
        return mode == Mode.GRADLE_BUILD || mode == Mode.GRADLE_RUN || mode == Mode.GRADLE_TEST;
    }

    private IrkutLaunchPlan() {
    }

    public static Path source(String value, String projectBasePath) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Select an Irkut source file or a directory containing irk.toml");
        }
        try {
            Path path = Path.of(value.strip());
            if (!path.isAbsolute()) {
                if (projectBasePath == null || projectBasePath.isBlank()) {
                    throw new IllegalArgumentException("Relative source path requires a project directory");
                }
                path = Path.of(projectBasePath).resolve(path);
            }
            path = path.toAbsolutePath().normalize();
            if (Files.isDirectory(path)) {
                if (!Files.isRegularFile(path.resolve("irk.toml"))) {
                    throw new IllegalArgumentException("Irkut project is missing irk.toml: " + path);
                }
            } else if (!Files.isRegularFile(path) || !path.getFileName().toString().endsWith(".irk")) {
                throw new IllegalArgumentException("Source must be an existing .irk file: " + path);
            }
            return path;
        } catch (InvalidPathException ex) {
            throw new IllegalArgumentException("Invalid source path", ex);
        }
    }

    public static Command create(Mode mode, Path input, Path compilerJar, Path javaExecutable, Path gradleExecutable) {
        return create(mode, input, compilerJar, javaExecutable, gradleExecutable, "", false);
    }

    public static Command create(Mode mode, Path input, Path compilerJar, Path javaExecutable, Path gradleExecutable,
                                 String classpath, boolean noOpt) {
        return create(mode, input, compilerJar, javaExecutable, gradleExecutable, classpath, noOpt, "", "");
    }

    public static Command create(Mode mode, Path input, Path compilerJar, Path javaExecutable, Path gradleExecutable,
                                 String classpath, boolean noOpt, String modulePath, String addModules) {
        Objects.requireNonNull(mode);
        Objects.requireNonNull(input);
        Path normalized = input.toAbsolutePath().normalize();
        boolean project = Files.isDirectory(normalized);
        Path directory = project ? normalized : normalized.getParent();
        if (directory == null) {
            throw new IllegalArgumentException("Source has no parent directory");
        }
        List<String> args = new ArrayList<>();
        if (gradleMode(mode)) {
            if (!project || !(Files.isRegularFile(directory.resolve("build.gradle"))
                    || Files.isRegularFile(directory.resolve("build.gradle.kts")))) {
                throw new IllegalArgumentException("Gradle mode needs an Irkut project with a Gradle build file");
            }
            if (gradleExecutable == null || !Files.isRegularFile(gradleExecutable)) {
                throw new IllegalArgumentException("Gradle executable or project wrapper not found");
            }
            String name = gradleExecutable.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean bat = name.endsWith(".bat") || name.endsWith(".cmd");
            if (bat && !System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                throw new IllegalArgumentException("Windows Gradle launcher cannot run on this OS");
            }
            args.add(gradleExecutable.toString());
            args.add("--console=plain");
            args.add(switch (mode) {
                case GRADLE_BUILD -> "build";
                case GRADLE_RUN -> "runIrkut";
                case GRADLE_TEST -> "testIrkut";
                default -> throw new IllegalArgumentException("Unsupported Gradle mode");
            });
            if (javaExecutable != null) {
                Path home = org.irkut.idea.sdk.IrkutJavaExecutable.home(javaExecutable);
                if (home != null) args.add("-Dorg.gradle.java.home=" + home);
            }
        } else {
            if (compilerJar == null || !Files.isRegularFile(compilerJar)) {
                throw new IllegalArgumentException("Irkut compiler JAR not found: configure Settings > Languages & Frameworks > Irkut");
            }
            if (javaExecutable == null || !Files.isRegularFile(javaExecutable)) {
                throw new IllegalArgumentException("Java executable not found");
            }
            args.add(javaExecutable.toString());
            args.add("-Dfile.encoding=UTF-8");
            args.add("-Dstdout.encoding=UTF-8");
            args.add("-Dstderr.encoding=UTF-8");
            args.add("-jar");
            args.add(compilerJar.toString());
            args.add(switch (mode) {
                case RUN -> "run";
                case BUILD -> "build";
                case CHECK -> "check";
                case TEST -> "test";
                default -> throw new IllegalArgumentException("Unsupported mode");
            });
            if (mode == Mode.TEST && !project) throw new IllegalArgumentException("Test requires an Irkut project directory");
            if (project) {
                args.add("--project");
            }
            args.add(normalized.toString());
            if (classpath != null && !classpath.isBlank()) {
                args.add("--classpath");
                args.add(classpath.strip());
            }
            if (modulePath != null && !modulePath.isBlank()) {
                args.add("--module-path");
                args.add(modulePath.strip());
            }
            if (addModules != null && !addModules.isBlank()) {
                args.add("--add-modules");
                args.add(addModules.strip());
            }
            if (noOpt) args.add("--no-opt");
        }
        return new Command(args, directory);
    }

    public static boolean managedProject(Path directory) {
        if (directory == null || !(Files.isRegularFile(directory.resolve("build.gradle"))
                || Files.isRegularFile(directory.resolve("build.gradle.kts")))) return false;
        try {
            boolean build = false;
            for (String line : Files.readAllLines(directory.resolve("irk.toml"))) {
                String value = line.strip();
                if (value.startsWith("[")) build = value.matches("\\[build\\]\\s*(?:#.*)?");
                else if (build && value.matches("gradle_integration\\s*=\\s*\"managed\"\\s*(?:#.*)?")) return true;
            }
        } catch (java.io.IOException ignored) {}
        return false;
    }

    public static Path findGradle(Path project, String configuredExecutable) {
        Path wrapper = project.resolve(System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT).contains("win") ? "gradlew.bat" : "gradlew");
        if (Files.isRegularFile(wrapper)) {
            return wrapper.toAbsolutePath().normalize();
        }
        if (configuredExecutable != null && !configuredExecutable.isBlank()) {
            try {
                Path gradle = Path.of(configuredExecutable.strip()).toAbsolutePath().normalize();
                return Files.isRegularFile(gradle) ? gradle : null;
            } catch (InvalidPathException ex) {
                return null;
            }
        }
        String path = System.getenv("PATH");
        if (path != null) for (String part : path.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            if (part.isBlank()) continue;
            try {
                Path candidate = Path.of(part).resolve(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "gradle.bat" : "gradle");
                if (Files.isRegularFile(candidate)) return candidate.toAbsolutePath().normalize();
            } catch (InvalidPathException ignored) {}
        }
        return null;
    }
}
