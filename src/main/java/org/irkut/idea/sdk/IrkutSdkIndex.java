package org.irkut.idea.sdk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;

final class IrkutSdkIndex {
    private record Stamp(long size, FileTime modified, Object fileKey) {}
    private record Entry(Stamp stamp, IrkutSdkCatalog.Catalog catalog) {}
    private Path root;
    private Map<Path, Entry> entries = Map.of();
    private IrkutSdkCatalog.Catalog catalog = IrkutSdkCatalog.empty();

    synchronized IrkutSdkCatalog.Catalog refresh(Path requested) {
        Path normalized = requested == null ? null : requested.toAbsolutePath().normalize();
        boolean sameRoot = Objects.equals(root, normalized);
        var next = new LinkedHashMap<Path, Entry>();
        for (Path file : IrkutSdkCatalog.candidates(normalized)) {
            try {
                var attrs = Files.readAttributes(file, BasicFileAttributes.class);
                var stamp = new Stamp(attrs.size(), attrs.lastModifiedTime(), attrs.fileKey());
                Entry previous = sameRoot ? entries.get(file) : null;
                if (previous != null && previous.stamp().equals(stamp)) {
                    next.put(file, previous);
                    continue;
                }
                var scanned = IrkutSdkCatalog.isIrkutArtifact(file)
                        ? IrkutSdkCatalog.read(List.of(file)) : IrkutSdkCatalog.empty();
                next.put(file, new Entry(stamp, scanned));
            } catch (IOException ignored) {}
        }
        if (sameRoot && entries.equals(next)) return catalog;
        root = normalized;
        entries = java.util.Collections.unmodifiableMap(next);
        catalog = IrkutSdkCatalog.combine(next.values().stream().map(Entry::catalog).toList());
        return catalog;
    }
}
