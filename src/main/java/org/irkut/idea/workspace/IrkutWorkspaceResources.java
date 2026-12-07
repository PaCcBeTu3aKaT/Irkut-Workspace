package org.irkut.idea.workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class IrkutWorkspaceResources {
    public static final List<String> ROOTS = List.of("src/main/resources", "src/test/resources", "assets", "resources");

    private IrkutWorkspaceResources() {}

    static Path destination(Path project, Path directory) throws IOException {
        Path base = project.toAbsolutePath().normalize();
        Path target = directory.toAbsolutePath().normalize();
        if (ROOTS.stream().map(base::resolve).noneMatch(target::startsWith))
            throw new IOException("Destination is outside project resource roots");
        for (Path parent = target; parent != null && parent.startsWith(base); parent = parent.getParent()) {
            if (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Not a regular resource directory: " + parent);
        }
        return target;
    }

    static String name(String value) {
        String name = value.strip();
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.endsWith(".")
                || name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?")
                || name.chars().anyMatch(c -> c < 32 || "<>:\"/\\|?*".indexOf(c) >= 0))
            throw new IllegalArgumentException("Invalid resource name");
        return name;
    }

    public static Path createFolder(Path project, Path directory, String folder) throws IOException {
        return Files.createDirectory(destination(project, directory).resolve(name(folder)));
    }

    public static List<Path> copyFiles(Path project, Path directory, List<Path> sources) throws IOException {
        Path target = destination(project, directory);
        var names = new HashSet<String>();
        var normalized = new ArrayList<Path>();
        for (Path source : sources) {
            Path path = source.toAbsolutePath().normalize();
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular file: " + path);
            String filename = name(path.getFileName().toString());
            if (!filename.equals(path.getFileName().toString()) || !names.add(filename.toLowerCase(java.util.Locale.ROOT))
                    || Files.exists(target.resolve(filename), LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Resource already exists or has an invalid name: " + filename);
            normalized.add(path);
        }
        var created = new ArrayList<Path>();
        try {
            for (Path source : normalized) {
                Path temp = Files.createTempFile(target, ".irkut-import-", ".tmp");
                try {
                    Files.copy(source, temp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    Path file = target.resolve(source.getFileName());
                    Files.move(temp, file);
                    created.add(file);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            return List.copyOf(created);
        } catch (IOException error) {
            for (Path file : created) {
                try { Files.deleteIfExists(file); }
                catch (IOException rollback) { error.addSuppressed(rollback); }
            }
            throw error;
        }
    }
}
