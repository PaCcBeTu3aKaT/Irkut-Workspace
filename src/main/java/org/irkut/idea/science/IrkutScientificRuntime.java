package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.jar.JarFile;

final class IrkutScientificRuntime {
    static final String COMMONS = "commons-math3-3.6.1.jar";
    private static final String OPTIONAL = "irkut-science-commons.jar";
    private static final String CORE = "irkut-science-core.jar";
    private static final String VECTOR = "jdk.incubator.vector";

    private IrkutScientificRuntime() {}

    static List<Path> classpath(Path selected, List<Path> artifacts) throws IOException {
        var paths = new LinkedHashSet<Path>();
        paths.add(selected.toAbsolutePath().normalize());
        for (Path artifact : artifacts) paths.add(artifact.toAbsolutePath().normalize());
        if (paths.stream().noneMatch(p -> named(p, OPTIONAL))) return List.copyOf(paths);

        var matches = new LinkedHashSet<Path>();
        var directories = new LinkedHashSet<Path>();
        for (Path artifact : paths) {
            if (named(artifact, COMMONS)) matches.add(artifact.toRealPath());
            if (named(artifact, OPTIONAL) || named(artifact, CORE) || named(artifact, "irkut-compiler.jar")) {
                Path parent = artifact.getParent();
                if (parent == null) continue;
                directories.add(parent);
                directories.add(parent.resolve("lib"));
                directories.add(parent.resolve("jars"));
                if (parent.getFileName() != null && List.of("dist", "lib", "libs", "jars").contains(parent.getFileName().toString())) {
                    Path root = parent.getParent();
                    if (root != null) {
                        directories.add(root);
                        directories.add(root.resolve("lib"));
                        directories.add(root.resolve("libs"));
                        directories.add(root.resolve("jars"));
                    }
                }
            }
        }
        for (Path dir : directories) {
            Path jar = dir.resolve(COMMONS);
            if (Files.isRegularFile(jar, LinkOption.NOFOLLOW_LINKS)) matches.add(jar.toRealPath());
        }
        if (matches.size() > 1) throw new IOException("Multiple Commons Math 3.6.1 JARs in SDK directories");
        if (matches.isEmpty()) {
            if (named(selected, OPTIONAL)) throw new IOException("Missing " + COMMONS + "; place it beside the scientific SDK JAR or in SDK lib");
            return List.copyOf(paths);
        }
        Path dependency = matches.iterator().next();
        try (var jar = new JarFile(dependency.toFile(), false)) {
            if (jar.getJarEntry("org/apache/commons/math3/linear/RealMatrix.class") == null)
                throw new IOException("Invalid Commons Math JAR: " + dependency);
        }
        paths.removeIf(p -> named(p, COMMONS));
        paths.add(dependency);
        return List.copyOf(paths);
    }

    static List<String> vectorOptions(Path javaHome, List<Path> artifacts) throws IOException {
        if (javaHome == null || artifacts.stream().noneMatch(p -> named(p, CORE))) return List.of();
        Path release = javaHome.resolve("release");
        if (!Files.isRegularFile(release)) return List.of();
        for (String line : Files.readAllLines(release)) {
            if (!line.startsWith("MODULES=")) continue;
            String value = line.substring("MODULES=".length()).replace("\"", "");
            if (List.of(value.split("\\s+")).contains(VECTOR))
                return List.of("--add-modules", VECTOR);
        }
        return List.of();
    }

    private static boolean named(Path path, String name) {
        return path.getFileName() != null && path.getFileName().toString().equals(name);
    }
}
