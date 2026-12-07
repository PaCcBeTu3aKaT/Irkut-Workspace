package org.irkut.idea.sdk;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

public final class IrkutJavaExecutable {
    private IrkutJavaExecutable() {}

    public static int requiredVersion(Path jar) {
        if (jar == null) return 27;
        try (JarFile archive = new JarFile(jar.toFile())) {
            var manifest = archive.getManifest();
            String main = manifest == null ? null : manifest.getMainAttributes().getValue("Main-Class");
            if (main == null) throw new IOException("Missing Main-Class");
            var entry = archive.getJarEntry(main.replace('.', '/') + ".class");
            if (entry == null) throw new IOException("Missing compiler entry point");
            try (var in = new DataInputStream(archive.getInputStream(entry))) {
                if (in.readInt() != 0xCAFEBABE) throw new IOException("Invalid class header");
                in.readUnsignedShort();
                int major = in.readUnsignedShort();
                if (major < 45) throw new IOException("Invalid class version");
                return major - 44;
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Не удалось определить версию JVM компилятора: " + jar, ex);
        }
    }

    public static Path find(String configured) { return find(configured, 21, null); }

    public static Path find(String configured, int required, String projectSdk) {
        if (configured != null && !configured.isBlank()) return compatible(configured, required);
        var candidates = new LinkedHashSet<String>();
        add(candidates, System.getenv("IRKUT_JAVA_HOME"));
        add(candidates, projectSdk);
        add(candidates, System.getenv("JAVA_HOME"));
        add(candidates, System.getProperty("java.home"));
        String path = System.getenv("PATH");
        if (path != null) for (String part : path.split(Pattern.quote(File.pathSeparator))) {
            if (!part.isBlank()) try { add(candidates, Path.of(part).resolve(executableName()).toString()); }
            catch (RuntimeException ignored) {}
        }
        for (String value : candidates) {
            Path result = compatible(value, required);
            if (result != null) return result;
        }
        return findInstalled(required, installationRoots());
    }

    static Path findInstalled(int required, List<Path> roots) {
        for (Path root : roots) {
            Path result = compatible(root.toString(), required);
            if (result != null) return result;
            for (Path child : directories(root)) {
                result = compatible(child.toString(), required);
                if (result != null) return result;
                if (Files.isRegularFile(child.resolve("release")) || Files.isSymbolicLink(child)) continue;
                for (Path nested : directories(child)) {
                    result = compatible(nested.toString(), required);
                    if (result != null) return result;
                }
            }
        }
        return null;
    }

    private static List<Path> directories(Path root) {
        try (var entries = Files.list(root)) {
            return entries.filter(Files::isDirectory)
                    .sorted().toList();
        } catch (IOException | RuntimeException ex) { return List.of(); }
    }

    private static List<Path> installationRoots() {
        var roots = new LinkedHashSet<Path>();
        addRoot(roots, System.getProperty("user.home"), ".jdks");
        addRoot(roots, System.getProperty("user.home"), ".gradle", "jdks");
        addRoot(roots, System.getenv("GRADLE_USER_HOME"), "jdks");
        addRoot(roots, System.getProperty("user.home"), ".sdkman", "candidates", "java");
        if (isWindows()) {
            for (String parent : new String[]{System.getenv("ProgramFiles"), System.getenv("ProgramW6432"),
                    System.getenv("ProgramFiles(x86)"), System.getenv("LOCALAPPDATA") == null ? null :
                    System.getenv("LOCALAPPDATA") + "\\Programs"}) {
                for (String vendor : List.of("Java", "Eclipse Adoptium", "Microsoft", "Amazon Corretto",
                        "BellSoft", "Zulu", "Semeru", "OpenJDK", "Oracle")) addRoot(roots, parent, vendor);
            }
            addRoot(roots, System.getenv("SystemDrive") == null ? null : System.getenv("SystemDrive") + "\\", "Java");
        } else {
            addRoot(roots, "/usr/lib/jvm");
            addRoot(roots, "/Library/Java/JavaVirtualMachines");
            addRoot(roots, System.getProperty("user.home"), "Library", "Java", "JavaVirtualMachines");
        }
        return List.copyOf(roots);
    }

    private static void addRoot(LinkedHashSet<Path> roots, String base, String... suffix) {
        if (base == null || base.isBlank()) return;
        try { roots.add(Path.of(base, suffix).toAbsolutePath().normalize()); }
        catch (RuntimeException ignored) {}
    }

    public static Path require(String configured, int required, String projectSdk) {
        Path result = find(configured, required, projectSdk);
        if (result == null) throw new IllegalArgumentException("Требуется JDK " + required + " или новее. Укажите совместимый java.exe/java или каталог JDK в Settings > Languages & Frameworks > Irkut (либо IRKUT_JAVA_HOME; для тестов Gradle — -PcompilerTestJavaHome).");
        return result;
    }

    private static void add(LinkedHashSet<String> values, String value) {
        if (value != null && !value.isBlank()) values.add(value);
    }

    private static Path compatible(String value, int required) {
        try {
            Path path = Path.of(value.strip()).toAbsolutePath().normalize();
            if (Files.isDirectory(path)) path = path.resolve("bin").resolve(executableName());
            if (!Files.isRegularFile(path) || (!isWindows() && !Files.isExecutable(path))) return null;
            path = path.toRealPath();
            return version(path) >= required ? path : null;
        } catch (IOException | RuntimeException ex) { return null; }
    }

    public static Path home(Path executable) {
        Path bin = executable.toAbsolutePath().normalize().getParent();
        return bin == null ? null : bin.getParent();
    }

    public static int version(Path executable) {
        if (executable == null) return -1;
        try {
            Path root = home(executable.toRealPath());
            if (root == null) return -1;
            for (String line : Files.readAllLines(root.resolve("release"))) {
                if (line.startsWith("JAVA_VERSION=")) {
                    String value = line.substring(13).replace("\"", "");
                    if (value.startsWith("1.")) value = value.substring(2);
                    return Integer.parseInt(value.split("[.\\-+]")[0]);
                }
            }
        } catch (IOException | RuntimeException ex) { return -1; }
        return -1;
    }

    private static boolean isWindows() { return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"); }
    private static String executableName() { return isWindows() ? "java.exe" : "java"; }
}
