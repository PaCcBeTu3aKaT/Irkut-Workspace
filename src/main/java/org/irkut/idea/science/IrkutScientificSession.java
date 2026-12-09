package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutJavaExecutable;
import org.irkut.idea.sdk.IrkutSdkCatalog;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

final class IrkutScientificSession implements AutoCloseable {
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(15);
    private final Path temp, worker, output, errors, request, pending, result, resultPending, ready;
    private final Set<IrkutScientificTypedSdk.Function> allowed;
    private Process process;
    private boolean closed;

    private IrkutScientificSession(Path temp, Set<IrkutScientificTypedSdk.Function> allowed) {
        this.temp = temp;
        this.allowed = allowed;
        worker = temp.resolve("org/irkut/idea/science/IrkutScientificWire.class");
        output = temp.resolve("out.txt");
        errors = temp.resolve("err.txt");
        request = temp.resolve("request.bin");
        pending = temp.resolve("request.tmp");
        result = temp.resolve("result.bin");
        resultPending = temp.resolve("result.tmp");
        ready = temp.resolve("ready");
    }

    static IrkutScientificSession open(IrkutScientificTypedSdk.Function function, IrkutSdkCatalog.Catalog catalog,
                                       String configuredJava) throws IOException, InterruptedException {
        var functions = IrkutScientificTypedSdk.functions(catalog);
        if (!functions.contains(function)) throw new IllegalArgumentException("Unsupported SDK function");
        var artifact = function.artifact().toAbsolutePath().normalize();
        var allowed = functions.stream().filter(f -> f.artifact().toAbsolutePath().normalize().equals(artifact))
                .collect(Collectors.toUnmodifiableSet());
        return start(function.owner(),function.artifact(),catalog,configuredJava,allowed);
    }

    static IrkutScientificSession openUnits(IrkutSdkCatalog.Catalog catalog,String configuredJava)
            throws IOException,InterruptedException {
        var type=catalog.types().get(IrkutScientificWire.UNITS_OWNER);
        if(type==null || !catalog.artifacts().contains(type.artifact()) ||
                !catalog.types().containsKey("иркут.физика.Единица") ||
                !catalog.types().containsKey("иркут.физика.Величина"))
            throw new IllegalArgumentException("Unit SDK not installed");
        return start(type.qualifiedName(),type.artifact(),catalog,configuredJava,Set.of());
    }

    private static IrkutScientificSession start(String owner,Path artifact,IrkutSdkCatalog.Catalog catalog,
                                                String configuredJava,Set<IrkutScientificTypedSdk.Function> allowed)
            throws IOException,InterruptedException {
        int required = IrkutScientificSdk.requiredVersion(new IrkutScientificSdk.Function(owner,
                "", 0, artifact));
        var java = IrkutJavaExecutable.find(configuredJava, required, null);
        if (java == null) throw new IOException("Compatible JDK not found");
        var paths = IrkutScientificRuntime.classpath(artifact, catalog.artifacts());
        for (Path path : paths) {
            if (!Files.isRegularFile(path) || path.toString().contains(File.pathSeparator))
                throw new IOException("Invalid SDK classpath");
        }
        var session = new IrkutScientificSession(Files.createTempDirectory("irkut-science-session-"), allowed);
        try {
            Files.createDirectories(session.worker.getParent());
            try (var code = IrkutScientificWire.class.getResourceAsStream("IrkutScientificWire.class")) {
                if (code == null) throw new IOException("Scientific worker missing");
                Files.copy(code, session.worker);
            }
            String classpath = "." + File.pathSeparator + paths.stream()
                    .map(p -> p.toAbsolutePath().normalize().toString()).collect(Collectors.joining(File.pathSeparator));
            var command = new ArrayList<>(List.of(java.toString(), "-Xmx128m", "-Dfile.encoding=UTF-8",
                    "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8"));
            command.addAll(IrkutScientificRuntime.vectorOptions(IrkutJavaExecutable.home(java), paths));
            command.addAll(List.of("--class-path", classpath, IrkutScientificWire.class.getName(),
                    "--session", Long.toString(ProcessHandle.current().pid())));
            var builder = new ProcessBuilder(command).directory(session.temp.toFile())
                    .redirectOutput(session.output.toFile()).redirectError(session.errors.toFile());
            builder.environment().remove("JAVA_TOOL_OPTIONS");
            builder.environment().remove("JDK_JAVA_OPTIONS");
            builder.environment().remove("_JAVA_OPTIONS");
            session.process = builder.start();
            session.process.getOutputStream().close();
            session.await(session.ready);
            return session;
        } catch (IOException | InterruptedException | RuntimeException ex) {
            session.close();
            throw ex;
        }
    }

    synchronized long pid() {
        if (closed || process == null) throw new IllegalStateException("Session closed");
        return process.pid();
    }

    synchronized Object invoke(IrkutScientificTypedSdk.Function function, Object... args)
            throws IOException, InterruptedException {
        return exchange(function, null, 0, args);
    }

    record SymbolicResult(String expression, double[][] samples) {}

    synchronized SymbolicResult symbolic(IrkutScientificTypedSdk.Function function, double from, double to,
                                        int count, Object... args) throws IOException, InterruptedException {
        if (!function.instance() || !function.owner().equals("иркут.математика.Выражение") ||
                !IrkutScientificWire.symbolicMethod(function.name(), function.descriptor()) ||
                !Double.isFinite(from) || !Double.isFinite(to) || from >= to || count < 2 || count > 4096)
            throw new IllegalArgumentException("Invalid symbolic sampling request");
        return (SymbolicResult)exchange(function, new double[]{from,to}, count, args);
    }

    private Object exchange(IrkutScientificTypedSdk.Function function, double[] range, int count, Object... args)
            throws IOException, InterruptedException {
        if (closed) throw new IOException("Scientific session closed");
        if (!allowed.contains(function)) throw new IllegalArgumentException("Function not in this session's SDK artifact");
        var signature = IrkutScientificWire.inputSignature(function.owner(), function.descriptor(), function.instance());
        if (args.length != signature.parameterCount()) throw new IllegalArgumentException("Invalid argument count");
        try {
            try (var out = new DataOutputStream(Files.newOutputStream(pending))) {
                out.writeInt(IrkutScientificWire.MAGIC);
                IrkutScientificWire.writeValue(out, String.class, function.owner());
                IrkutScientificWire.writeValue(out, String.class, function.name());
                IrkutScientificWire.writeValue(out, String.class, function.descriptor());
                out.writeBoolean(function.instance());
                for (int i = 0; i < args.length; i++)
                    IrkutScientificWire.writeValue(out, signature.parameterType(i), args[i]);
                out.writeBoolean(range != null);
                if (range != null) {
                    out.writeDouble(range[0]); out.writeDouble(range[1]); out.writeInt(count);
                }
            }
            if (Files.size(pending) > IrkutScientificWire.MAX_FILE) throw new IOException("Scientific request too large");
            Files.move(pending, request, StandardCopyOption.ATOMIC_MOVE);
            await(result);
            Object value;
            String remoteError = null;
            try (var in = new DataInputStream(Files.newInputStream(result))) {
                IrkutScientificWire.readMagic(in);
                if (in.readBoolean()) {
                    value = IrkutScientificWire.readValue(in, signature.returnType());
                    if (range != null) {
                        double[][] samples = (double[][])IrkutScientificWire.readValue(in, double[][].class);
                        if (samples.length != 3 || samples[0].length != count || samples[1].length != count || samples[2].length != count)
                            throw new IOException("Invalid symbolic sample dimensions");
                        value = new SymbolicResult((String)value, samples);
                    }
                } else {
                    remoteError = (String) IrkutScientificWire.readValue(in, String.class);
                    value = null;
                }
                IrkutScientificWire.requireEnd(in);
            }
            Files.delete(result);
            if (remoteError != null) throw new IllegalArgumentException("SDK: " + remoteError);
            return value;
        } catch (IOException | InterruptedException ex) {
            close();
            throw ex;
        }
    }

    record UnitsResult(double si,String dimension,boolean absolute,boolean hasTarget,double converted,String symbol) {}

    synchronized UnitsResult units(String operation,String a,double x,String b,double y,String target,int exponent)
            throws IOException,InterruptedException {
        if(closed)throw new IOException("Scientific session closed");
        if(!allowed.isEmpty())throw new IllegalArgumentException("Not a unit session");
        try {
            try(var out=new DataOutputStream(Files.newOutputStream(pending))){
                out.writeInt(IrkutScientificWire.UNITS_MAGIC);
                for(String value:List.of(operation,a,b,target))IrkutScientificWire.writeValue(out,String.class,value);
                out.writeDouble(x);out.writeDouble(y);out.writeInt(exponent);
            }
            Files.move(pending,request,StandardCopyOption.ATOMIC_MOVE);
            await(result);
            UnitsResult value=null;
            String error=null;
            try(var in=new DataInputStream(Files.newInputStream(result))){
                IrkutScientificWire.readMagic(in);
                if(in.readBoolean())value=new UnitsResult(in.readDouble(),
                        (String)IrkutScientificWire.readValue(in,String.class),in.readBoolean(),
                        in.readBoolean(),in.readDouble(),(String)IrkutScientificWire.readValue(in,String.class));
                else error=(String)IrkutScientificWire.readValue(in,String.class);
                IrkutScientificWire.requireEnd(in);
            }
            Files.delete(result);
            if(error!=null)throw new IllegalArgumentException("SDK: "+error);
            return value;
        }catch(IOException|InterruptedException ex){close();throw ex;}
    }

    private void await(Path file) throws IOException, InterruptedException {
        long start = System.nanoTime();
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException("SDK invocation interrupted");
            if (Files.size(output) > 65536 || Files.size(errors) > 65536 ||
                    (Files.exists(resultPending) && Files.size(resultPending) > IrkutScientificWire.MAX_FILE) ||
                    (Files.exists(result) && Files.size(result) > IrkutScientificWire.MAX_FILE))
                throw new IOException("SDK output limit exceeded");
            if (Files.isRegularFile(file)) return;
            if (!process.isAlive()) {
                String diagnostic = Files.readString(errors).strip();
                if (diagnostic.length() > 600) diagnostic = diagnostic.substring(0, 600) + "…";
                throw new IOException("SDK process exited with status " + process.exitValue() + ": " + diagnostic);
            }
            if (System.nanoTime() - start >= TIMEOUT) throw new IOException("SDK invocation timed out");
            Thread.sleep(10);
        }
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        if (process != null && process.isAlive()) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            try { process.waitFor(2, TimeUnit.SECONDS); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
        }
        for (Path file : List.of(request, pending, result, resultPending, ready, output, errors, worker,
                worker.getParent(), worker.getParent().getParent(), worker.getParent().getParent().getParent(),
                worker.getParent().getParent().getParent().getParent(), temp)) {
            try { Files.deleteIfExists(file); } catch (IOException ignored) {}
        }
    }
}
