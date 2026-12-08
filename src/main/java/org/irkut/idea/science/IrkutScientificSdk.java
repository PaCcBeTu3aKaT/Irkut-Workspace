package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.irkut.idea.sdk.IrkutJavaExecutable;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

final class IrkutScientificSdk {
    record Function(String owner, String name, int arity, Path artifact) {
        @Override public String toString() { return owner + "." + name + (arity == 1 ? "(double)" : "(double, double)"); }
    }

    private static final String WORKER = """
            public class IrkutScientificWorker {
                public static void main(String[] args) throws Exception {
                    int arity = args.length - 2;
                    if (arity < 1 || arity > 2) throw new IllegalArgumentException("Invalid arity");
                    Class<?>[] types = new Class<?>[arity];
                    Object[] values = new Object[arity];
                    for (int i = 0; i < arity; i++) {
                        types[i] = double.class;
                        values[i] = Double.parseDouble(args[i + 2]);
                    }
                    Class<?> owner = Class.forName(args[0], false, ClassLoader.getSystemClassLoader());
                    var method = owner.getDeclaredMethod(args[1], types);
                    if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())
                            || !java.lang.reflect.Modifier.isStatic(method.getModifiers())
                            || method.getReturnType() != double.class)
                        throw new IllegalArgumentException("Unsupported SDK signature");
                    var result = method.invoke(null, values);
                    System.out.println("IRKUT_SCIENCE_RESULT=" + result);
                }
            }
            """;

    private IrkutScientificSdk() {}

    static List<Function> functions(IrkutSdkCatalog.Catalog catalog) {
        var result = new ArrayList<Function>();
        for (var type : catalog.types().values()) {
            if (!type.qualifiedName().startsWith("иркут.") || !catalog.artifacts().contains(type.artifact())) continue;
            for (var member : type.members()) {
                if (!member.isStatic() || !member.kind().equals("method")) continue;
                int arity = switch (member.descriptor()) { case "(D)D" -> 1; case "(DD)D" -> 2; default -> 0; };
                if (arity != 0 && !member.name().startsWith("<"))
                    result.add(new Function(type.qualifiedName(), member.name(), arity, type.artifact()));
            }
        }
        return result.stream().distinct().sorted(Comparator.comparing(Function::toString)).toList();
    }

    static int requiredVersion(Function function) throws IOException {
        try (var jar = new JarFile(function.artifact().toFile(), false)) {
            var entry = jar.getJarEntry(function.owner().replace('.', '/') + ".class");
            if (entry == null) throw new IOException("SDK class not found");
            try (var in = new DataInputStream(jar.getInputStream(entry))) {
                if (in.readInt() != 0xCAFEBABE) throw new IOException("Invalid SDK class");
                in.readUnsignedShort();
                int major = in.readUnsignedShort();
                if (major < 45) throw new IOException("Invalid SDK class version");
                return Math.max(21, major - 44);
            }
        }
    }

    static double invoke(Function function, IrkutSdkCatalog.Catalog catalog, String configuredJava,
                         double... arguments) throws IOException, InterruptedException {
        if (!functions(catalog).contains(function) || arguments.length != function.arity())
            throw new IllegalArgumentException("Unsupported SDK function");
        for (double argument : arguments) if (!Double.isFinite(argument))
            throw new IllegalArgumentException("Non-finite argument");
        var java = IrkutJavaExecutable.find(configuredJava, requiredVersion(function), null);
        if (java == null) throw new IOException("Compatible JDK not found");
        var paths = new ArrayList<Path>();
        paths.add(function.artifact());
        for (Path path : catalog.artifacts()) if (!paths.contains(path)) paths.add(path);
        for (Path path : paths) {
            if (!Files.isRegularFile(path) || path.toString().contains(File.pathSeparator))
                throw new IOException("Invalid SDK classpath");
        }
        String classpath = paths.stream().map(p -> p.toAbsolutePath().normalize().toString()).collect(Collectors.joining(File.pathSeparator));
        Path temp = Files.createTempDirectory("irkut-science-");
        Path source = temp.resolve("IrkutScientificWorker.java"), output = temp.resolve("out.txt"), errors = temp.resolve("err.txt");
        Process process = null;
        try {
            Files.writeString(source, WORKER);
            var command = new ArrayList<>(List.of(java.toString(), "-Xmx128m", "-Dfile.encoding=UTF-8",
                    "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "--class-path", classpath, source.toString(), function.owner(), function.name()));
            for (double argument : arguments) command.add(Double.toString(argument));
            var builder = new ProcessBuilder(command).directory(temp.toFile()).redirectOutput(output.toFile()).redirectError(errors.toFile());
            builder.environment().remove("JAVA_TOOL_OPTIONS");
            builder.environment().remove("JDK_JAVA_OPTIONS");
            builder.environment().remove("_JAVA_OPTIONS");
            process = builder.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (Files.size(output) > 65536 || Files.size(errors) > 65536) throw new IOException("SDK output limit exceeded");
                if (System.nanoTime() >= deadline) throw new IOException("SDK invocation timed out");
            }
            if (Files.size(output) > 65536 || Files.size(errors) > 65536) throw new IOException("SDK output limit exceeded");
            if (process.exitValue() != 0) {
                String diagnostic = Files.readString(errors).strip();
                if (diagnostic.length() > 600) diagnostic = diagnostic.substring(0, 600) + "…";
                throw new IOException("SDK process exited with status " + process.exitValue()
                        + (diagnostic.isEmpty() ? "" : ": " + diagnostic));
            }
            return decode(Files.readString(output));
        } finally {
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                try { process.waitFor(2, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            for (Path file : List.of(source, output, errors, temp)) {
                try { Files.deleteIfExists(file); } catch (IOException ignored) {}
            }
        }
    }

    static double decode(String output) throws IOException {
        String prefix = "IRKUT_SCIENCE_RESULT=";
        var results = output.lines().filter(line -> line.startsWith(prefix)).toList();
        if (results.size() != 1) throw new IOException("Missing or ambiguous SDK result");
        try { return Double.parseDouble(results.get(0).substring(prefix.length())); }
        catch (NumberFormatException ex) { throw new IOException("Invalid SDK result", ex); }
    }
}
