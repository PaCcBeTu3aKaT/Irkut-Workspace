package org.irkut.idea.diagnostics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

public final class IrkutCompilerRunner {
    private static final long MAX_OUTPUT_BYTES = 1_000_000;
    private static final long TIMEOUT_MILLIS = 15_000;

    private IrkutCompilerRunner() {
    }

    public static IrkutDiagnosticsJson.Result check(Path jar, String source, Runnable cancellation)
            throws IOException, InterruptedException {
        return check(jar, source, org.irkut.idea.sdk.IrkutJavaExecutable.find("", org.irkut.idea.sdk.IrkutJavaExecutable.requiredVersion(jar), null), cancellation);
    }

    public static IrkutDiagnosticsJson.Result check(Path jar, String source, Path javaExecutable, Runnable cancellation)
            throws IOException, InterruptedException {
        return checkInternal(jar, source, javaExecutable, null, null, "", cancellation);
    }

    public static IrkutDiagnosticsJson.Result checkProject(Path jar, String source, Path javaExecutable,
            Path root, Path file, Runnable cancellation) throws IOException, InterruptedException {
        return checkProject(jar, source, javaExecutable, root, file, "", cancellation);
    }

    public static IrkutDiagnosticsJson.Result checkProject(Path jar, String source, Path javaExecutable,
            Path root, Path file, String classpath, Runnable cancellation) throws IOException, InterruptedException {
        return checkInternal(jar, source, javaExecutable, root.toAbsolutePath().normalize(),
                file.toAbsolutePath().normalize(), classpath, cancellation);
    }

    private static int normalizedOffset(byte[] bytes, int offset) {
        int removed = 0;
        for (int i = 0; i < Math.min(offset, bytes.length - 1); i++) {
            if (bytes[i] == 13 && bytes[i + 1] == 10) removed++;
        }
        return offset - removed;
    }

    private static IrkutDiagnosticsJson.Result checkInternal(Path jar, String source, Path javaExecutable,
            Path root, Path file, String classpath, Runnable cancellation) throws IOException, InterruptedException {
        int required = org.irkut.idea.sdk.IrkutJavaExecutable.requiredVersion(jar);
        if (org.irkut.idea.sdk.IrkutJavaExecutable.version(javaExecutable) < required)
            throw new IOException("Irkut compiler requires JDK " + required + " or newer. "
                    + "Configure Irkut Java executable or IRKUT_JAVA_HOME. Selected: " + javaExecutable);
        Path temporary = Files.createTempDirectory("irkut-idea-check-");
        Path output = temporary.resolve("diagnostics.json");
        Path errors = temporary.resolve("compiler.err");
        Path input = temporary.resolve("source.irk");
        Process process = null;
        try {
            String disk = root == null ? source : Files.readString(file, StandardCharsets.UTF_8);
            if (root == null) Files.writeString(input, source, StandardCharsets.UTF_8);
            else if (!source.equals(disk.replace("\r\n", "\n")) && !source.equals(disk))
                return new IrkutDiagnosticsJson.Result(true, List.of());
            String java = javaExecutable.toString();
            List<String> command = new ArrayList<>(List.of(java, "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
                    "-Dstderr.encoding=UTF-8", "-jar", jar.toAbsolutePath().normalize().toString(), "check"));
            if (root != null) command.add("--project");
            command.add(root == null ? input.toString() : root.toString());
            if (classpath != null && !classpath.isBlank()) command.addAll(List.of("--classpath", classpath));
            command.addAll(List.of("--diagnostics", "json"));
            process = new ProcessBuilder(command)
                    .directory((root == null ? temporary : root).toFile())
                    .redirectOutput(output.toFile())
                    .redirectError(errors.toFile())
                    .start();
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MILLIS);
            while (true) {
                cancellation.run();
                if (Files.size(output) > MAX_OUTPUT_BYTES || Files.size(errors) > MAX_OUTPUT_BYTES) {
                    throw new IOException("Compiler diagnostic output exceeded size limit");
                }
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new IOException("Compiler diagnostics timed out");
                }
                if (process.waitFor(Math.min(100, Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining))),
                        TimeUnit.MILLISECONDS)) {
                    break;
                }
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("Compiler diagnostics interrupted");
                }
            }
            int exit = process.exitValue();
            if (exit != 0 && exit != 1 && exit != 2 && exit != 3) {
                throw new IOException("Compiler exited with status " + exit);
            }
            if (Files.size(output) > MAX_OUTPUT_BYTES) {
                throw new IOException("Compiler diagnostics exceeded size limit");
            }
            String json = Files.readString(output, StandardCharsets.UTF_8).strip();
            IrkutDiagnosticsJson.Result result = IrkutDiagnosticsJson.parse(json);
            if ((exit == 0) != result.success()) {
                throw new IOException("Inconsistent compiler exit status");
            }
            if (root != null && !disk.equals(Files.readString(file, StandardCharsets.UTF_8)))
                return new IrkutDiagnosticsJson.Result(true, List.of());
            Path target = root == null ? input : file;
            List<IrkutDiagnosticsJson.Problem> relevant = new ArrayList<>();
            for (IrkutDiagnosticsJson.Problem problem : result.problems()) {
                try {
                    if (Path.of(problem.file()).toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
                        if (!source.equals(disk)) {
                            byte[] bytes = disk.getBytes(StandardCharsets.UTF_8);
                            int start = normalizedOffset(bytes, problem.startByte());
                            int end = normalizedOffset(bytes, problem.endByte());
                            relevant.add(new IrkutDiagnosticsJson.Problem(problem.code(), problem.severity(),
                                    problem.message(), problem.file(), start, end));
                        } else relevant.add(problem);
                    }
                } catch (java.nio.file.InvalidPathException ignored) {
                    continue;
                }
            }
            return new IrkutDiagnosticsJson.Result(result.success(), List.copyOf(relevant));
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid compiler diagnostics response", ex);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                try {
                    process.waitFor(2, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            IrkutTemporaryFiles.cleanup(temporary, List.of(input, output, errors));
        }
    }
}
