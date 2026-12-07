package org.irkut.idea.sdk;

import org.irkut.idea.diagnostics.IrkutCompilerLocator;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

public final class IrkutSdkRootLocator {
    private IrkutSdkRootLocator() {}

    public static Path find(String projectBasePath, String configuredSdk) {
        if (configuredSdk != null && !configuredSdk.isBlank()) return directory(configuredSdk);
        Path home = directory(System.getenv("IRKUT_HOME"));
        if (home != null) return home;
        return IrkutSdkCatalog.sdkRoot(IrkutCompilerLocator.find(projectBasePath));
    }

    static Path directory(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            Path path = Path.of(value.strip()).toAbsolutePath().normalize();
            if (Files.isDirectory(path)) return path;
            if (Files.isRegularFile(path)) return IrkutSdkCatalog.sdkRoot(path);
        } catch (InvalidPathException ignored) {}
        return null;
    }
}
