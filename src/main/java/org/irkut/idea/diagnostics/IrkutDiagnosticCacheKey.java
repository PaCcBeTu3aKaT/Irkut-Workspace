package org.irkut.idea.diagnostics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;

record IrkutDiagnosticCacheKey(Path sourcePath, String source, Stamp jar, Stamp java, Stamp release) {
    private record Stamp(Path path, long size, FileTime modified, Object fileKey) {
        static Stamp of(Path path) throws IOException {
            Path real = path.toRealPath();
            var attrs = Files.readAttributes(real, BasicFileAttributes.class);
            return new Stamp(real, attrs.size(), attrs.lastModifiedTime(), attrs.fileKey());
        }
    }

    static IrkutDiagnosticCacheKey create(Path sourcePath, String source, Path jar, Path java) {
        if (source.length() > 100_000 || java == null || sourcePath == null) return null;
        try {
            Path home = org.irkut.idea.sdk.IrkutJavaExecutable.home(java.toRealPath());
            if (home == null) return null;
            return new IrkutDiagnosticCacheKey(sourcePath.toAbsolutePath().normalize(), source,
                    Stamp.of(jar), Stamp.of(java), Stamp.of(home.resolve("release")));
        } catch (IOException | RuntimeException ex) { return null; }
    }
}
