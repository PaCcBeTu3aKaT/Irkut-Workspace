package org.irkut.idea.diagnostics;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

public final class IrkutCompilerLocator {
    private IrkutCompilerLocator() {
    }

    public static Path find(String projectBasePath) {
        return find(projectBasePath, "");
    }

    public static Path find(String projectBasePath, String configuredSdk) {
        if (configuredSdk != null && !configuredSdk.isBlank()) {
            try {
                Path sdk = Path.of(configuredSdk.strip()).toAbsolutePath().normalize();
                Path jar = Files.isDirectory(sdk) ? sdk.resolve("dist/irkut-compiler.jar") : sdk;
                if (Files.isRegularFile(jar)) {
                    return jar;
                }
            } catch (InvalidPathException ignored) {
                return null;
            }
            return null;
        }

        Path explicit = locate(System.getProperty("irkut.compiler.jar"));
        if (explicit != null) {
            return explicit;
        }
        explicit = locate(System.getenv("IRKUT_COMPILER_JAR"));
        if (explicit != null) {
            return explicit;
        }
        String home = System.getenv("IRKUT_HOME");
        if (home != null && !home.isBlank()) {
            try {
                Path jar = locate(Path.of(home).resolve("dist").resolve("irkut-compiler.jar").toString());
                if (jar != null) {
                    return jar;
                }
            } catch (InvalidPathException ignored) {
                return null;
            }
        }
        if (projectBasePath != null && !projectBasePath.isBlank()) {
            try {
                Path directory = Path.of(projectBasePath).toAbsolutePath().normalize();
                for (int i = 0; i < 4 && directory != null; i++) {
                    Path jar = locate(directory.resolve("dist").resolve("irkut-compiler.jar").toString());
                    if (jar != null) {
                        return jar;
                    }
                    directory = directory.getParent();
                }
            } catch (InvalidPathException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Path locate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            Path path = Path.of(value).toAbsolutePath().normalize();
            return Files.isRegularFile(path) ? path : null;
        } catch (InvalidPathException ex) {
            return null;
        }
    }
}
