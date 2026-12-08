package org.irkut.idea.science;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

public final class IrkutScientificWire {
    static final int MAGIC = 0x49524B31;
    static final int MAX_FILE = 4 * 1024 * 1024;
    static final int MAX_ELEMENTS = 65_536;
    static final int MAX_ROWS = 1024;
    static final int MAX_STRING_BYTES = 262_144;
    private static final String TYPE = "(?:\\[\\[D|\\[D|\\[I|D|I|J|Z|Ljava/lang/String;)";

    private IrkutScientificWire() {}

    static MethodType signature(String descriptor) {
        if (descriptor == null || descriptor.length() > 200 ||
                !descriptor.matches("\\(" + TYPE + "{0,8}\\)" + TYPE))
            throw new IllegalArgumentException("Unsupported SDK descriptor");
        return MethodType.fromMethodDescriptorString(descriptor, IrkutScientificWire.class.getClassLoader());
    }

    static void writeValue(DataOutputStream out, Class<?> type, Object value) throws IOException {
        if (type == double.class && value instanceof Double v) out.writeDouble(v);
        else if (type == int.class && value instanceof Integer v) out.writeInt(v);
        else if (type == long.class && value instanceof Long v) out.writeLong(v);
        else if (type == boolean.class && value instanceof Boolean v) out.writeBoolean(v);
        else if (type == String.class && value instanceof String v) {
            byte[] bytes = v.getBytes(StandardCharsets.UTF_8);
            out.writeInt(length(bytes.length, MAX_STRING_BYTES));
            out.write(bytes);
        } else if (type == double[].class && value instanceof double[] v) {
            out.writeInt(length(v.length, MAX_ELEMENTS));
            for (double n : v) out.writeDouble(n);
        } else if (type == int[].class && value instanceof int[] v) {
            out.writeInt(length(v.length, MAX_ELEMENTS));
            for (int n : v) out.writeInt(n);
        } else if (type == double[][].class && value instanceof double[][] v) {
            out.writeInt(length(v.length, MAX_ROWS));
            int remaining = MAX_ELEMENTS;
            for (double[] row : v) {
                if (row == null) throw new IOException("Null matrix row");
                remaining -= length(row.length, remaining);
                out.writeInt(row.length);
                for (double n : row) out.writeDouble(n);
            }
        } else throw new IOException("Unsupported or null value for " + type.getTypeName());
    }

    static Object readValue(DataInputStream in, Class<?> type) throws IOException {
        if (type == double.class) return in.readDouble();
        if (type == int.class) return in.readInt();
        if (type == long.class) return in.readLong();
        if (type == boolean.class) return in.readBoolean();
        if (type == String.class) {
            byte[] bytes = new byte[length(in.readInt(), MAX_STRING_BYTES)];
            in.readFully(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
        if (type == double[].class) {
            double[] values = new double[length(in.readInt(), MAX_ELEMENTS)];
            for (int i = 0; i < values.length; i++) values[i] = in.readDouble();
            return values;
        }
        if (type == int[].class) {
            int[] values = new int[length(in.readInt(), MAX_ELEMENTS)];
            for (int i = 0; i < values.length; i++) values[i] = in.readInt();
            return values;
        }
        if (type == double[][].class) {
            double[][] values = new double[length(in.readInt(), MAX_ROWS)][];
            int remaining = MAX_ELEMENTS;
            for (int i = 0; i < values.length; i++) {
                int n = length(in.readInt(), remaining);
                remaining -= n;
                values[i] = new double[n];
                for (int j = 0; j < n; j++) values[i][j] = in.readDouble();
            }
            return values;
        }
        throw new IOException("Unsupported type " + type.getTypeName());
    }

    private static int length(int n, int max) throws IOException {
        if (n < 0 || n > max) throw new IOException("Scientific payload limit exceeded");
        return n;
    }

    static void readMagic(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC) throw new IOException("Unsupported scientific protocol");
    }

    static void requireEnd(DataInputStream in) throws IOException {
        if (in.read() != -1) throw new IOException("Trailing scientific payload");
    }

    private static String identifier(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static void session(long parentPid) throws Exception {
        Path request = Path.of("request.bin"), result = Path.of("result.bin");
        Path pending = Path.of("result.tmp");
        var parent = ProcessHandle.of(parentPid).orElseThrow();
        Files.createFile(Path.of("ready"));
        long idle = System.nanoTime();
        while (parent.isAlive()) {
            if (!Files.isRegularFile(request)) {
                if (System.nanoTime() - idle > java.util.concurrent.TimeUnit.MINUTES.toNanos(2)) return;
                Thread.sleep(10);
                continue;
            }
            if (Files.size(request) > MAX_FILE) throw new IOException("Scientific request too large");
            Object[] values;
            String ownerName, methodName;
            MethodType signature;
            try (var in = new DataInputStream(Files.newInputStream(request))) {
                readMagic(in);
                ownerName = (String) readValue(in, String.class);
                methodName = (String) readValue(in, String.class);
                signature = signature((String) readValue(in, String.class));
                if (!ownerName.startsWith("иркут.") || ownerName.startsWith("иркут.наука.внутреннее."))
                    throw new IOException("Unsupported SDK owner");
                values = new Object[signature.parameterCount()];
                for (int i = 0; i < values.length; i++) values[i] = readValue(in, signature.parameterType(i));
                requireEnd(in);
            }
            Files.delete(request);
            Class<?> owner = Class.forName(ownerName, false, ClassLoader.getSystemClassLoader());
            var method = owner.getDeclaredMethod(methodName, signature.parameterArray());
            if (!Modifier.isPublic(owner.getModifiers()) || !Modifier.isPublic(method.getModifiers())
                    || !Modifier.isStatic(method.getModifiers()) || method.getReturnType() != signature.returnType())
                throw new IOException("Unsupported SDK method");
            try (var out = new DataOutputStream(Files.newOutputStream(pending))) {
                out.writeInt(MAGIC);
                Object value = null;
                String error = null;
                try {
                    value = method.invoke(null, values);
                } catch (java.lang.reflect.InvocationTargetException ex) {
                    var cause = ex.getCause();
                    error = cause == null ? ex.toString() : cause.toString();
                    if (error.length() > 1024) error = error.substring(0, 1024);
                }
                out.writeBoolean(error == null);
                if (error == null) writeValue(out, signature.returnType(), value);
                else writeValue(out, String.class, error);
            }
            Files.move(pending, result, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            idle = System.nanoTime();
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("--session")) {
            session(Long.parseLong(args[1]));
            return;
        }
        if (args.length != 5) throw new IllegalArgumentException("Invalid worker arguments");
        var signature = signature(identifier(args[2]));
        Class<?> owner = Class.forName(identifier(args[0]), false, ClassLoader.getSystemClassLoader());
        var method = owner.getDeclaredMethod(identifier(args[1]), signature.parameterArray());
        if (!Modifier.isPublic(owner.getModifiers()) || !Modifier.isPublic(method.getModifiers())
                || !Modifier.isStatic(method.getModifiers()) || method.getReturnType() != signature.returnType())
            throw new IllegalArgumentException("Unsupported SDK method");
        Path input = Path.of(args[3]), output = Path.of(args[4]);
        if (Files.size(input) > MAX_FILE) throw new IOException("Scientific request too large");
        Object[] values = new Object[signature.parameterCount()];
        try (var in = new DataInputStream(Files.newInputStream(input))) {
            readMagic(in);
            for (int i = 0; i < values.length; i++) values[i] = readValue(in, signature.parameterType(i));
            requireEnd(in);
        }
        Object result = method.invoke(null, values);
        try (var out = new DataOutputStream(Files.newOutputStream(output))) {
            out.writeInt(MAGIC);
            writeValue(out, signature.returnType(), result);
        }
    }
}
