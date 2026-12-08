package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.irkut.idea.sdk.IrkutJavaExecutable;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

final class IrkutScientificSdk {
    record Function(String owner, String name, int arity, Path artifact) {
        @Override public String toString() { return owner + "." + name + (arity == 1 ? "(double)" : "(double, double)"); }
    }

    static final int MAX_BATCH = 4096;
    private static final long MAX_RESULT_BYTES = 262144;
    private static final String WORKER = """
            public class IrkutScientificWorker {
                public static void main(String[] args) throws Exception {
                    int arity = Integer.parseInt(args[2]);
                    if (arity < 1 || arity > 2) throw new IllegalArgumentException("Invalid arity");
                    Class<?>[] types = new Class<?>[arity];
                    java.util.Arrays.fill(types, double.class);
                    String ownerName = new String(java.util.Base64.getDecoder().decode(args[0]), java.nio.charset.StandardCharsets.UTF_8);
                    String methodName = new String(java.util.Base64.getDecoder().decode(args[1]), java.nio.charset.StandardCharsets.UTF_8);
                    Class<?> owner = Class.forName(ownerName, false, ClassLoader.getSystemClassLoader());
                    var method = owner.getDeclaredMethod(methodName, types);
                    if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())
                            || !java.lang.reflect.Modifier.isStatic(method.getModifiers())
                            || method.getReturnType() != double.class)
                        throw new IllegalArgumentException("Unsupported SDK signature");
                    var input = java.nio.file.Path.of(args[3]);
                    var output = java.nio.file.Path.of(args[4]);
                    try (var reader = java.nio.file.Files.newBufferedReader(input);
                         var writer = java.nio.file.Files.newBufferedWriter(output)) {
                        String line;
                        int count = 0;
                        while ((line = reader.readLine()) != null) {
                            if (++count > 4096) throw new IllegalArgumentException("Batch too large");
                            String[] fields = line.split(",");
                            if (fields.length != arity) throw new IllegalArgumentException("Invalid row");
                            Object[] values = new Object[arity];
                            for (int i = 0; i < arity; i++) values[i] = Double.parseDouble(fields[i]);
                            var result = method.invoke(null, values);
                            writer.write("IRKUT_SCIENCE_RESULT=" + result);
                            writer.newLine();
                        }
                    }
                }
            }
            """;

    private IrkutScientificSdk() {}

    static List<Function> functions(IrkutSdkCatalog.Catalog catalog) {
        var result = new ArrayList<Function>();
        for (var type : catalog.types().values()) {
            if (!type.qualifiedName().startsWith("иркут.") || !catalog.artifacts().contains(type.artifact())
                    || type.qualifiedName().startsWith("иркут.наука.внутреннее.")) continue;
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
        return invokeBatch(function, catalog, configuredJava, List.of(arguments)).get(0);
    }

    static List<Double> invokeBatch(Function function, IrkutSdkCatalog.Catalog catalog, String configuredJava,
                                    List<double[]> arguments) throws IOException, InterruptedException {
        if (!functions(catalog).contains(function)) throw new IllegalArgumentException("Unsupported SDK function");
        if (arguments.isEmpty() || arguments.size() > MAX_BATCH) throw new IllegalArgumentException("Invalid batch size");
        var rows = new ArrayList<String>(arguments.size());
        for (double[] row : arguments) {
            if (row.length != function.arity()) throw new IllegalArgumentException("Unsupported SDK function");
            for (double argument : row) if (!Double.isFinite(argument))
                throw new IllegalArgumentException("Non-finite argument");
            rows.add(Arrays.stream(row).mapToObj(Double::toString).collect(Collectors.joining(",")));
        }
        var java = IrkutJavaExecutable.find(configuredJava, requiredVersion(function), null);
        if (java == null) throw new IOException("Compatible JDK not found");
        var paths = IrkutScientificRuntime.classpath(function.artifact(), catalog.artifacts());
        for (Path path : paths) {
            if (!Files.isRegularFile(path) || path.toString().contains(File.pathSeparator))
                throw new IOException("Invalid SDK classpath");
        }
        String classpath = paths.stream().map(p -> p.toAbsolutePath().normalize().toString()).collect(Collectors.joining(File.pathSeparator));
        Path temp = Files.createTempDirectory("irkut-science-");
        Path source = temp.resolve("IrkutScientificWorker.java"), output = temp.resolve("out.txt"), errors = temp.resolve("err.txt");
        Path input = temp.resolve("input.csv"), results = temp.resolve("results.txt");
        Process process = null;
        try {
            Files.writeString(source, WORKER);
            Files.write(input, rows);
            var command = new ArrayList<>(List.of(java.toString(), "-Xmx128m", "-Dfile.encoding=UTF-8",
                    "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8"));
            command.addAll(IrkutScientificRuntime.vectorOptions(IrkutJavaExecutable.home(java), paths));
            command.addAll(List.of("--class-path", classpath, source.getFileName().toString(), encodeIdentifier(function.owner()), encodeIdentifier(function.name()),
                    Integer.toString(function.arity()), input.getFileName().toString(), results.getFileName().toString()));
            var builder = new ProcessBuilder(command).directory(temp.toFile()).redirectOutput(output.toFile()).redirectError(errors.toFile());
            builder.environment().remove("JAVA_TOOL_OPTIONS");
            builder.environment().remove("JDK_JAVA_OPTIONS");
            builder.environment().remove("_JAVA_OPTIONS");
            process = builder.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (Files.size(output) > 65536 || Files.size(errors) > 65536 || (Files.exists(results) && Files.size(results) > MAX_RESULT_BYTES)) throw new IOException("SDK output limit exceeded");
                if (System.nanoTime() >= deadline) throw new IOException("SDK invocation timed out");
            }
            if (Files.size(output) > 65536 || Files.size(errors) > 65536 || (Files.exists(results) && Files.size(results) > MAX_RESULT_BYTES)) throw new IOException("SDK output limit exceeded");
            if (process.exitValue() != 0) {
                String diagnostic = Files.readString(errors).strip();
                if (diagnostic.length() > 600) diagnostic = diagnostic.substring(0, 600) + "…";
                throw new IOException("SDK process exited with status " + process.exitValue()
                        + (diagnostic.isEmpty() ? "" : ": " + diagnostic));
            }
            return decodeBatch(Files.readString(results), rows.size());
        } finally {
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                try { process.waitFor(2, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            for (Path file : List.of(source, output, errors, input, results, temp)) {
                try { Files.deleteIfExists(file); } catch (IOException ignored) {}
            }
        }
    }

    static String encodeIdentifier(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    static double decode(String output) throws IOException {
        return decodeBatch(output, 1).get(0);
    }

    static List<Double> decodeBatch(String output, int expected) throws IOException {
        String prefix = "IRKUT_SCIENCE_RESULT=";
        var results = output.lines().filter(line -> line.startsWith(prefix)).toList();
        if (results.size() != expected) throw new IOException("Unexpected SDK result count");
        var values = new ArrayList<Double>(expected);
        try {
            for (String line : results) values.add(Double.parseDouble(line.substring(prefix.length())));
        } catch (NumberFormatException ex) { throw new IOException("Invalid SDK result", ex); }
        return List.copyOf(values);
    }
}
