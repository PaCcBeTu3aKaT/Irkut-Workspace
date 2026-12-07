package org.irkut.idea.workspace;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class IrkutResourceIndex {
    public enum Kind {
        ALL, IMAGE, VECTOR, AUDIO, VIDEO, MODEL, SHADER, INTERFACE, DATA, OTHER
    }

    public record Entry(Path path, String relative, Kind kind) {}
    public record Result(List<Entry> entries, boolean truncated) {
        public Result { entries = List.copyOf(entries); }
    }

    private IrkutResourceIndex() {}

    public static Kind kind(String filename) {
        int dot = filename.lastIndexOf('.');
        String extension = dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "png", "jpg", "jpeg", "gif", "bmp", "webp", "tiff", "tif", "avif", "exr", "ora", "ico", "tga" -> Kind.IMAGE;
            case "svg", "svgz" -> Kind.VECTOR;
            case "wav", "ogg", "mp3", "flac", "aac", "m4a", "opus" -> Kind.AUDIO;
            case "mp4", "webm", "mkv", "avi", "mov", "m4v" -> Kind.VIDEO;
            case "gltf", "glb", "obj", "fbx", "dae", "stl", "ply", "g3db", "g3dj" -> Kind.MODEL;
            case "glsl", "vert", "frag", "comp", "geom", "tesc", "tese", "spv", "hlsl" -> Kind.SHADER;
            case "irkui", "fxml", "css" -> Kind.INTERFACE;
            case "json", "xml", "yaml", "yml", "toml", "csv", "tsv", "txt", "md", "properties", "tmx", "tsx", "atlas" -> Kind.DATA;
            default -> Kind.OTHER;
        };
    }

    public static boolean textPreview(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        return Set.of("svg", "gltf", "obj", "dae", "g3dj", "glsl", "vert", "frag", "comp", "geom", "tesc", "tese",
                "hlsl", "irkui", "fxml", "css", "json", "xml", "yaml", "yml", "toml", "csv", "tsv", "txt",
                "md", "properties", "tmx", "tsx", "atlas", "irk").contains(ext);
    }

    public static Result search(Path project, String query, Kind filter, int limit) throws IOException {
        if (limit < 1) throw new IllegalArgumentException("Invalid result limit");
        if (project == null) return new Result(List.of(), false);
        Path base = project.toAbsolutePath().normalize();
        if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) return new Result(List.of(), false);
        String[] words = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        var result = new ArrayList<Entry>();
        boolean[] truncated = {false};
        for (String rootName : IrkutWorkspaceResources.ROOTS) {
            Path root = base.resolve(rootName);
            try {
                IrkutWorkspaceResources.destination(base, root);
            } catch (IOException ignored) { continue; }
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attrs) {
                    if (Thread.currentThread().isInterrupted()) return FileVisitResult.TERMINATE;
                    return !directory.equals(root) && directory.getFileName().toString().startsWith(".")
                            ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (Thread.currentThread().isInterrupted()) return FileVisitResult.TERMINATE;
                    if (!attrs.isRegularFile() || file.getFileName().toString().startsWith(".")) return FileVisitResult.CONTINUE;
                    Kind kind = kind(file.getFileName().toString());
                    if (filter != Kind.ALL && filter != kind) return FileVisitResult.CONTINUE;
                    String relative = base.relativize(file).toString().replace('\\', '/');
                    String lower = relative.toLowerCase(Locale.ROOT);
                    for (String word : words) if (!lower.contains(word)) return FileVisitResult.CONTINUE;
                    if (result.size() == limit) {
                        truncated[0] = true;
                        return FileVisitResult.TERMINATE;
                    }
                    result.add(new Entry(file, relative, kind));
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFileFailed(Path file, IOException error) {
                    return Thread.currentThread().isInterrupted() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                }
            });
            if (truncated[0] || Thread.currentThread().isInterrupted()) break;
        }
        result.sort(Comparator.comparing(Entry::relative));
        return new Result(result, truncated[0]);
    }
}
