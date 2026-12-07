package org.irkut.idea.sdk;

import org.irkut.idea.diagnostics.IrkutDiagnosticsJson;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;

public final class IrkutSdkCatalog {
    private static final String METADATA = "META-INF/irkut/api.json";
    private static final int MAX_METADATA = 16_000_000;
    public record Member(String name, String kind, boolean isStatic, List<String> parameters, String result, String descriptor) {
        public Member { parameters = List.copyOf(parameters); }
    }
    public record Type(String qualifiedName, String packageName, String name, List<Member> members, Path artifact, boolean metadata) {
        public Type { members = List.copyOf(members); }
    }
    public record Catalog(List<Path> artifacts, Map<String, Type> types, List<String> problems) {
        public Catalog {
            artifacts = List.copyOf(artifacts);
            types = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(types));
            problems = List.copyOf(problems);
        }

        public boolean hasTarget(String path) {
            if (types.containsKey(path)) return true;
            if (!path.endsWith(".*")) return false;
            String packageName = path.substring(0, path.length() - 2);
            return types.values().stream().anyMatch(type -> type.packageName().equals(packageName));
        }

        public boolean hasPrefix(String prefix) {
            return types.keySet().stream().anyMatch(name -> name.startsWith(prefix));
        }

        public List<String> importChildren(String parent, String prefix) {
            String base = parent.isEmpty() ? "" : parent + ".";
            Set<String> result = new java.util.TreeSet<>();
            for (String name : types.keySet()) {
                if (!name.startsWith(base + prefix)) continue;
                String rest = name.substring(base.length());
                int dot = rest.indexOf('.');
                result.add(dot < 0 ? rest : rest.substring(0, dot));
            }
            return List.copyOf(result);
        }
    }

    private IrkutSdkCatalog() {}

    public static Catalog empty() { return new Catalog(List.of(), Map.of(), List.of()); }

    public static Path sdkRoot(Path compiler) {
        if (compiler == null) return null;
        Path parent = compiler.toAbsolutePath().normalize().getParent();
        return parent != null && parent.getFileName() != null && parent.getFileName().toString().equals("dist")
                ? parent.getParent() : parent;
    }

    public static List<Path> discover(Path compiler) {
        Path root = sdkRoot(compiler);
        if (root == null) return List.of();
        var paths = new LinkedHashSet<Path>();
        if (Files.isRegularFile(compiler)) paths.add(compiler.toAbsolutePath().normalize());
        for (Path candidate : candidates(root)) if (isIrkutArtifact(candidate)) paths.add(candidate);
        return List.copyOf(paths);
    }

    public static List<Path> candidates(Path sdk) {
        if (sdk == null || !Files.isDirectory(sdk, LinkOption.NOFOLLOW_LINKS)) return List.of();
        var result = new ArrayList<Path>();
        Path root = sdk.toAbsolutePath().normalize();
        try {
            Files.walkFileTree(root, new java.nio.file.SimpleFileVisitor<Path>() {
                @Override public java.nio.file.FileVisitResult preVisitDirectory(Path dir, java.nio.file.attribute.BasicFileAttributes attrs) {
                    if (!dir.equals(root)) {
                        String name = dir.getFileName().toString();
                        if (name.startsWith(".") || Set.of("src", "build", "out", "gradle", "gradle-plugin", "examples", "tests", "docs", "jmods", "bin", "include", "legal").contains(name))
                            return java.nio.file.FileVisitResult.SKIP_SUBTREE;
                    }
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
                @Override public java.nio.file.FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                    if (attrs.isRegularFile() && libraryJar(file)) result.add(file.toAbsolutePath().normalize());
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
                @Override public java.nio.file.FileVisitResult visitFileFailed(Path file, IOException error) {
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {}
        result.sort(Comparator.comparing(Path::toString));
        return List.copyOf(result);
    }

    private static boolean libraryJar(Path path) {
        String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".jar") && !name.endsWith("-sources.jar")
                && !name.endsWith("-javadoc.jar") && !name.endsWith("-tests.jar");
    }

    public static boolean isIrkutArtifact(Path path) {
        try (var jar = new JarFile(path.toFile(), false)) {
            return jar.getJarEntry(METADATA) != null || jar.stream().anyMatch(entry ->
                    entry.getName().startsWith("иркут/") && entry.getName().endsWith(".class"));
        } catch (IOException ex) {
            return false;
        }
    }

    public static Catalog combine(Collection<Catalog> catalogs) {
        var artifacts = new LinkedHashSet<Path>();
        var types = new LinkedHashMap<String, Type>();
        var problems = new ArrayList<String>();
        for (Catalog catalog : catalogs) {
            artifacts.addAll(catalog.artifacts());
            for (Type type : catalog.types().values()) merge(types, type);
            problems.addAll(catalog.problems());
        }
        return new Catalog(List.copyOf(artifacts), types, problems);
    }

    public static Catalog read(Collection<Path> paths) {
        var types = new LinkedHashMap<String, Type>();
        var artifacts = new ArrayList<Path>();
        var problems = new ArrayList<String>();
        for (Path path : paths.stream().distinct().toList()) {
            try (var jar = new JarFile(path.toFile(), false)) {
                artifacts.add(path);
                boolean catalogRead = false;
                var entry = jar.getJarEntry(METADATA);
                if (entry != null) {
                    try (var input = jar.getInputStream(entry)) {
                        byte[] bytes = input.readNBytes(MAX_METADATA + 1);
                        if (bytes.length > MAX_METADATA) throw new IOException("Metadata too large");
                        var parsed = metadata(new String(bytes, StandardCharsets.UTF_8), path);
                        for (Type type : parsed) merge(types, type);
                        catalogRead = true;
                    } catch (IOException | IllegalArgumentException ex) {
                        problems.add(path.getFileName() + ": " + ex.getMessage());
                    }
                }
                if (!catalogRead) {
                    var entries = jar.stream().filter(entryClass -> entryClass.getName().startsWith("иркут/")
                            && entryClass.getName().endsWith(".class") && !entryClass.getName().contains("$"))
                            .toList();
                    for (var classEntry : entries) {
                        if (classEntry.getSize() > 4_000_000) continue;
                        try (var input = new DataInputStream(jar.getInputStream(classEntry))) {
                            Type type = classHeader(input, path);
                            if (type != null) merge(types, type);
                        } catch (IOException | IllegalArgumentException ex) {
                            if (problems.size() < 128) problems.add(path.getFileName() + ": " + classEntry.getName());
                        }
                    }
                }
            } catch (IOException ex) {
                problems.add(path.getFileName() + ": " + ex.getMessage());
            }
        }
        return new Catalog(artifacts, types, problems);
    }

    private static void merge(Map<String, Type> types, Type type) {
        types.merge(type.qualifiedName(), type, (first, second) -> second.metadata() && !first.metadata() ? second : first);
    }

    static List<Type> metadata(String json, Path path) {
        var root = object(IrkutDiagnosticsJson.parseMetadata(json));
        if (!Long.valueOf(1).equals(root.get("schemaVersion"))) throw new IllegalArgumentException("Unsupported API schema");
        var types = new ArrayList<Type>();
        for (Object module : array(root.get("modules"))) {
            for (Object item : array(object(module).get("types"))) {
                var type = object(item);
                String qualified = string(type.get("qualifiedName"));
                String pkg = string(type.get("package"));
                if (!qualified.startsWith("иркут.") || !qualified.startsWith(pkg + ".")
                        || !array(type.get("modifiers")).contains("public")) continue;
                if (Boolean.TRUE.equals(type.get("nested"))) continue;
                if (type.get("irkutMetadata") instanceof Map<?, ?> meta && Boolean.TRUE.equals(meta.get("moduleInternal"))) continue;
                var members = new ArrayList<Member>();
                for (Object m : array(type.get("members"))) {
                    var member = object(m);
                    var flags = array(member.get("flags"));
                    if (!flags.contains("public") || Boolean.TRUE.equals(member.get("synthetic"))) continue;
                    var parameters = new ArrayList<String>();
                    for (Object param : array(member.get("parameters"))) parameters.add(string(object(param).get("displayType")));
                    members.add(new Member(string(member.get("name")), string(member.get("kind")),
                            flags.contains("static"), parameters, string(member.get("returnDisplayType")), string(member.get("descriptor"))));
                }
                types.add(new Type(qualified, pkg, string(type.get("simpleName")), members, path, true));
            }
        }
        return List.copyOf(types);
    }

    private static Map<?, ?> object(Object value) {
        if (value instanceof Map<?, ?> map) return map;
        throw new IllegalArgumentException("Expected API object");
    }
    private static List<?> array(Object value) { return value instanceof List<?> list ? list : List.of(); }
    private static String string(Object value) { return value instanceof String text ? text : ""; }

    static Type classHeader(DataInputStream in, Path path) throws IOException {
        if (in.readInt() != 0xcafebabe) throw new IOException("Invalid class header");
        in.readUnsignedShort();
        in.readUnsignedShort();
        int count = in.readUnsignedShort();
        var pool = new Object[count];
        for (int i = 1; i < count; i++) {
            switch (in.readUnsignedByte()) {
                case 1 -> pool[i] = in.readUTF();
                case 3, 4 -> in.skipNBytes(4);
                case 5, 6 -> { in.skipNBytes(8); i++; }
                case 7 -> pool[i] = in.readUnsignedShort();
                case 8, 16, 19, 20 -> in.skipNBytes(2);
                case 9, 10, 11, 12, 17, 18 -> in.skipNBytes(4);
                case 15 -> in.skipNBytes(3);
                default -> throw new IOException("Unsupported constant pool tag");
            }
        }
        int access = in.readUnsignedShort();
        int index = in.readUnsignedShort();
        if ((access & 1) == 0 || index >= count || !(pool[index] instanceof Integer nameIndex)
                || nameIndex >= count || !(pool[nameIndex] instanceof String name)) return null;
        String qualified = name.replace('/', '.');
        int dot = qualified.lastIndexOf('.');
        if (!qualified.startsWith("иркут.") || qualified.contains("$") || dot < 0) return null;
        in.readUnsignedShort();
        int interfaces = in.readUnsignedShort();
        in.skipNBytes(2L * interfaces);
        var members = new ArrayList<Member>();
        readMembers(in, pool, members, "field");
        readMembers(in, pool, members, "method");
        return new Type(qualified, qualified.substring(0, dot), qualified.substring(dot + 1), members, path, false);
    }

    private static void readMembers(DataInputStream in, Object[] pool, List<Member> out, String kind) throws IOException {
        int count = in.readUnsignedShort();
        for (int i = 0; i < count; i++) {
            int flags = in.readUnsignedShort();
            String name = utf(pool, in.readUnsignedShort());
            String descriptor = utf(pool, in.readUnsignedShort());
            if ((flags & 1) != 0 && (flags & 0x1000) == 0 && !name.equals("<clinit>"))
                out.add(new Member(name, name.equals("<init>") ? "constructor" : kind, (flags & 8) != 0, List.of(), "", descriptor));
            int attributes = in.readUnsignedShort();
            for (int j = 0; j < attributes; j++) {
                in.readUnsignedShort();
                in.skipNBytes(Integer.toUnsignedLong(in.readInt()));
            }
        }
    }

    private static String utf(Object[] pool, int index) throws IOException {
        if (index > 0 && index < pool.length && pool[index] instanceof String text) return text;
        throw new IOException("Invalid constant pool index");
    }
}
