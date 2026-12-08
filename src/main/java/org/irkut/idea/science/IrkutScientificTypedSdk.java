package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutJavaExecutable;
import org.irkut.idea.sdk.IrkutSdkCatalog;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

final class IrkutScientificTypedSdk {
    record Function(String owner, String name, String descriptor, Path artifact) {
        @Override public String toString() { return owner + "." + name + descriptor; }
    }

    private IrkutScientificTypedSdk() {}

    static List<Function> functions(IrkutSdkCatalog.Catalog catalog) {
        var result = new ArrayList<Function>();
        for (var type : catalog.types().values()) {
            if (!type.qualifiedName().startsWith("иркут.") || !catalog.artifacts().contains(type.artifact())
                    || type.qualifiedName().startsWith("иркут.наука.внутреннее.")) continue;
            for (var member : type.members()) {
                if (!member.isStatic() || !member.kind().equals("method") || member.name().startsWith("<")) continue;
                try {
                    IrkutScientificWire.signature(member.descriptor());
                    result.add(new Function(type.qualifiedName(), member.name(), member.descriptor(), type.artifact()));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return result.stream().distinct().sorted(Comparator.comparing(Function::toString)).toList();
    }

    static Object invoke(Function function, IrkutSdkCatalog.Catalog catalog, String configuredJava,
                         Object... arguments) throws IOException, InterruptedException {
        if (!functions(catalog).contains(function)) throw new IllegalArgumentException("Unsupported SDK function");
        var signature = IrkutScientificWire.signature(function.descriptor());
        if (arguments.length != signature.parameterCount()) throw new IllegalArgumentException("Invalid argument count");
        var java = IrkutJavaExecutable.find(configuredJava, IrkutScientificSdk.requiredVersion(
                new IrkutScientificSdk.Function(function.owner(), function.name(), arguments.length, function.artifact())), null);
        if (java == null) throw new IOException("Compatible JDK not found");
        var paths = IrkutScientificRuntime.classpath(function.artifact(), catalog.artifacts());
        for (Path path : paths) {
            if (!Files.isRegularFile(path) || path.toString().contains(File.pathSeparator))
                throw new IOException("Invalid SDK classpath");
        }
        Path temp = Files.createTempDirectory("irkut-science-typed-");
        Path worker = temp.resolve("org/irkut/idea/science/IrkutScientificWire.class");
        Path input = temp.resolve("input.bin"), result = temp.resolve("result.bin");
        Path output = temp.resolve("out.txt"), errors = temp.resolve("err.txt");
        Process process = null;
        try {
            Files.createDirectories(worker.getParent());
            try (var code = IrkutScientificWire.class.getResourceAsStream("IrkutScientificWire.class")) {
                if (code == null) throw new IOException("Scientific worker missing");
                Files.copy(code, worker);
            }
            try (var out = new DataOutputStream(Files.newOutputStream(input))) {
                out.writeInt(IrkutScientificWire.MAGIC);
                for (int i = 0; i < arguments.length; i++)
                    IrkutScientificWire.writeValue(out, signature.parameterType(i), arguments[i]);
            }
            if (Files.size(input) > IrkutScientificWire.MAX_FILE) throw new IOException("Scientific request too large");
            String classpath = "." + File.pathSeparator + paths.stream().map(p -> p.toAbsolutePath().normalize().toString())
                    .collect(Collectors.joining(File.pathSeparator));
            var command = new ArrayList<>(List.of(java.toString(), "-Xmx128m", "-Dfile.encoding=UTF-8",
                    "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8"));
            command.addAll(IrkutScientificRuntime.vectorOptions(IrkutJavaExecutable.home(java), paths));
            command.addAll(List.of("--class-path", classpath, IrkutScientificWire.class.getName(),
                    IrkutScientificSdk.encodeIdentifier(function.owner()), IrkutScientificSdk.encodeIdentifier(function.name()),
                    IrkutScientificSdk.encodeIdentifier(function.descriptor()), input.getFileName().toString(), result.getFileName().toString()));
            var builder = new ProcessBuilder(command).directory(temp.toFile()).redirectOutput(output.toFile()).redirectError(errors.toFile());
            builder.environment().remove("JAVA_TOOL_OPTIONS");
            builder.environment().remove("JDK_JAVA_OPTIONS");
            builder.environment().remove("_JAVA_OPTIONS");
            process = builder.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                checkSizes(output, errors, result);
                if (System.nanoTime() >= deadline) throw new IOException("SDK invocation timed out");
            }
            checkSizes(output, errors, result);
            if (process.exitValue() != 0) {
                String diagnostic = Files.readString(errors).strip();
                if (diagnostic.length() > 600) diagnostic = diagnostic.substring(0, 600) + "…";
                throw new IOException("SDK process exited with status " + process.exitValue() + ": " + diagnostic);
            }
            try (var in = new DataInputStream(Files.newInputStream(result))) {
                IrkutScientificWire.readMagic(in);
                Object value = IrkutScientificWire.readValue(in, signature.returnType());
                IrkutScientificWire.requireEnd(in);
                return value;
            }
        } finally {
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                try { process.waitFor(2, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            for (Path path : List.of(input, result, output, errors, worker, worker.getParent(),
                    worker.getParent().getParent(), worker.getParent().getParent().getParent(),
                    worker.getParent().getParent().getParent().getParent(), temp)) {
                try { Files.deleteIfExists(path); } catch (IOException ignored) {}
            }
        }
    }

    private static void checkSizes(Path output, Path errors, Path result) throws IOException {
        if (Files.size(output) > 65536 || Files.size(errors) > 65536 ||
                (Files.exists(result) && Files.size(result) > IrkutScientificWire.MAX_FILE))
            throw new IOException("SDK output limit exceeded");
    }
}
