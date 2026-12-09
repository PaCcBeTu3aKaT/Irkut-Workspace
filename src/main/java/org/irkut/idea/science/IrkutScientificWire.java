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
    static final int UNITS_MAGIC = 0x49525531;
    static final String UNITS_OWNER = "иркут.физика.Единицы";
    static final int MAX_FILE = 4 * 1024 * 1024;
    static final int MAX_ELEMENTS = 65_536;
    static final int MAX_ROWS = 1024;
    static final int MAX_STRING_BYTES = 262_144;
    private static final String PREFIX = "иркут.математика.";
    private static final String OBJECT = "Lиркут/математика/(?:Вектор|Матрица|Комплексное|Тензор|Выражение);";
    private static final String TYPE = "(?:\\[\\[D|\\[D|\\[I|D|I|J|Z|Ljava/lang/String;|" + OBJECT + ")";

    private IrkutScientificWire() {}

    static MethodType signature(String descriptor) {
        if (descriptor == null || descriptor.length() > 512 ||
                !descriptor.matches("\\(" + TYPE + "{0,8}\\)" + TYPE))
            throw new IllegalArgumentException("Unsupported SDK descriptor");
        String mapped = descriptor.replace("Lиркут/математика/Вектор;", "[D")
                .replace("Lиркут/математика/Комплексное;", "[D")
                .replace("Lиркут/математика/Матрица;", "[[D")
                .replace("Lиркут/математика/Тензор;", "[[D")
                .replace("Lиркут/математика/Выражение;", "Ljava/lang/String;");
        return MethodType.fromMethodDescriptorString(mapped, IrkutScientificWire.class.getClassLoader());
    }

    static boolean adapted(String owner) {
        return owner.equals(PREFIX + "Вектор") || owner.equals(PREFIX + "Матрица") ||
                owner.equals(PREFIX + "Комплексное") || owner.equals(PREFIX + "Тензор") ||
                owner.equals(PREFIX + "Выражение");
    }

    static MethodType inputSignature(String owner, String descriptor, boolean instance) {
        var sig = signature(descriptor);
        if (!instance) return sig;
        if (!adapted(owner)) throw new IllegalArgumentException("Unsupported receiver");
        Class<?> receiver = owner.equals(PREFIX + "Выражение") ? String.class : owner.endsWith(".Вектор") || owner.endsWith(".Комплексное")
                ? double[].class : double[][].class;
        return sig.insertParameterTypes(0, receiver);
    }

    static java.util.List<String> parameterNames(String descriptor) {
        var sig = signature(descriptor);
        var names = new java.util.ArrayList<String>();
        int i = 1;
        while (descriptor.charAt(i) != ')') {
            int start = i;
            while (descriptor.charAt(i) == '[') i++;
            if (descriptor.charAt(i++) == 'L') i = descriptor.indexOf(';', i) + 1;
            String token = descriptor.substring(start, i);
            names.add(token.startsWith("Lиркут/") ? token.substring(1, token.length()-1).replace('/', '.')
                    : sig.parameterType(names.size()).getTypeName());
        }
        return java.util.List.copyOf(names);
    }

    static String returnName(String descriptor) {
        var sig = signature(descriptor);
        String token = descriptor.substring(descriptor.indexOf(')') + 1);
        return token.startsWith("Lиркут/") ? token.substring(1, token.length()-1).replace('/', '.')
                : sig.returnType().getTypeName();
    }

    private static Object toSdk(Class<?> actual, Object value) throws Exception {
        if (!adapted(actual.getName())) return value;
        if (actual.getName().endsWith(".Выражение")) {
            String text = (String)value;
            if (text.length() > 4096) throw new IllegalArgumentException("Expression too long");
            return actual.getConstructor(String.class).newInstance(text);
        }
        if (actual.getName().endsWith(".Вектор"))
            return actual.getConstructor(double[].class).newInstance(value);
        if (actual.getName().endsWith(".Матрица"))
            return actual.getMethod("из_строк", double[][].class).invoke(null, value);
        if (actual.getName().endsWith(".Комплексное")) {
            double[] pair = (double[]) value;
            if (pair.length != 2) throw new IllegalArgumentException("Complex value requires real and imaginary parts");
            return actual.getConstructor(double.class, double.class).newInstance(pair[0], pair[1]);
        }
        double[][] tensor = (double[][]) value;
        if (tensor.length != 2 || tensor[0].length == 0 || tensor[0].length > 32)
            throw new IllegalArgumentException("Tensor requires shape and flat data");
        int[] shape = new int[tensor[0].length];
        long count = 1;
        for (int i = 0; i < shape.length; i++) {
            double d = tensor[0][i];
            if (!Double.isFinite(d) || d < 1 || d > MAX_ELEMENTS || d != Math.rint(d))
                throw new IllegalArgumentException("Invalid tensor dimension");
            shape[i] = (int) d;
            count *= shape[i];
            if (count > MAX_ELEMENTS) throw new IllegalArgumentException("Tensor too large");
        }
        if (count != tensor[1].length) throw new IllegalArgumentException("Tensor shape and data mismatch");
        return actual.getConstructor(int[].class, double[].class).newInstance(shape, tensor[1]);
    }

    private static Object fromSdk(Class<?> actual, Object value) throws Exception {
        if (!adapted(actual.getName())) return value;
        if (value == null) throw new IOException("Null SDK result");
        if (actual.getName().endsWith(".Выражение")) return value.toString();
        if (actual.getName().endsWith(".Вектор")) return actual.getMethod("данные").invoke(value);
        if (actual.getName().endsWith(".Матрица")) return actual.getMethod("строки_данных").invoke(value);
        if (actual.getName().endsWith(".Комплексное"))
            return new double[]{(double) actual.getMethod("действительная").invoke(value),
                    (double) actual.getMethod("мнимая").invoke(value)};
        int[] shape = (int[]) actual.getMethod("форма").invoke(value);
        double[] dimensions = java.util.Arrays.stream(shape).asDoubleStream().toArray();
        return new double[][]{dimensions, (double[]) actual.getMethod("данные").invoke(value)};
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
            boolean units;
            try (var header = new DataInputStream(Files.newInputStream(request))) {
                units = header.readInt() == UNITS_MAGIC;
            }
            if (units) {
                unitsRequest(request, pending, result);
                idle = System.nanoTime();
                continue;
            }
            Object[] values;
            String ownerName, methodName, descriptor;
            boolean instance, sampling;
            double from = 0, to = 0;
            int count = 0;
            MethodType signature;
            try (var in = new DataInputStream(Files.newInputStream(request))) {
                readMagic(in);
                ownerName = (String) readValue(in, String.class);
                methodName = (String) readValue(in, String.class);
                descriptor = (String) readValue(in, String.class);
                instance = in.readBoolean();
                signature = inputSignature(ownerName, descriptor, instance);
                if (!ownerName.startsWith("иркут.") || ownerName.startsWith("иркут.наука.внутреннее."))
                    throw new IOException("Unsupported SDK owner");
                values = new Object[signature.parameterCount()];
                for (int i = 0; i < values.length; i++) values[i] = readValue(in, signature.parameterType(i));
                sampling = in.readBoolean();
                if (sampling) {
                    from = in.readDouble(); to = in.readDouble(); count = in.readInt();
                    if (!instance || !ownerName.equals(PREFIX + "Выражение") ||
                            !symbolicMethod(methodName, descriptor) || !Double.isFinite(from) ||
                            !Double.isFinite(to) || from >= to || count < 2 || count > 4096)
                        throw new IOException("Invalid symbolic sampling request");
                }
                requireEnd(in);
            }
            Files.delete(request);
            Class<?> owner = Class.forName(ownerName, false, ClassLoader.getSystemClassLoader());
            var actual = MethodType.fromMethodDescriptorString(descriptor, owner.getClassLoader());
            var method = owner.getDeclaredMethod(methodName, actual.parameterArray());
            if (!Modifier.isPublic(owner.getModifiers()) || !Modifier.isPublic(method.getModifiers())
                    || Modifier.isStatic(method.getModifiers()) == instance || method.getReturnType() != actual.returnType())
                throw new IOException("Unsupported SDK method");
            try (var out = new DataOutputStream(Files.newOutputStream(pending))) {
                out.writeInt(MAGIC);
                Object value = null;
                double[][] samples = null;
                String error = null;
                try {
                    int offset = instance ? 1 : 0;
                    Object receiver = instance ? toSdk(owner, values[0]) : null;
                    Object[] parameters = new Object[actual.parameterCount()];
                    for (int i = 0; i < parameters.length; i++) parameters[i] = toSdk(actual.parameterType(i), values[i + offset]);
                    Object transformed = method.invoke(receiver, parameters);
                    value = fromSdk(actual.returnType(), transformed);
                    if (sampling) samples = symbolicSamples(owner, receiver, transformed, from, to, count);
                } catch (Exception ex) {
                    var cause = ex instanceof java.lang.reflect.InvocationTargetException invocation ? invocation.getCause() : ex;
                    error = cause == null ? ex.toString() : cause.toString();
                    if (error.length() > 1024) error = error.substring(0, 1024);
                }
                out.writeBoolean(error == null);
                if (error == null) {
                    writeValue(out, signature.returnType(), value);
                    if (sampling) writeValue(out, double[][].class, samples);
                } else writeValue(out, String.class, error);
            }
            Files.move(pending, result, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            idle = System.nanoTime();
        }
    }

    private static Object unit(Class<?> units, Class<?> unitType, String name) throws Exception {
        if (name.length() > 128 || !name.matches("[\\p{L}_][\\p{L}\\p{N}_]*"))
            throw new IllegalArgumentException("Invalid unit name");
        var field = units.getDeclaredField(name);
        if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers()) ||
                field.getType() != unitType) throw new IllegalArgumentException("Unsupported unit field");
        return field.get(null);
    }

    private static void unitsRequest(Path request, Path pending, Path result) throws Exception {
        String operation, a, b, target;
        double x, y;
        int exponent;
        try (var in = new DataInputStream(Files.newInputStream(request))) {
            if (in.readInt() != UNITS_MAGIC) throw new IOException("Invalid units protocol");
            operation = (String)readValue(in,String.class);
            a = (String)readValue(in,String.class);
            b = (String)readValue(in,String.class);
            target = (String)readValue(in,String.class);
            x = in.readDouble(); y = in.readDouble(); exponent = in.readInt();
            requireEnd(in);
        }
        Files.delete(request);
        double si=0, converted=0;
        String dimension="", symbol="";
        boolean absolute=false, hasTarget=false;
        String error=null;
        try {
            if (!Double.isFinite(x) || !Double.isFinite(y) || exponent < -16 || exponent > 16)
                throw new IllegalArgumentException("Invalid quantity or exponent");
            var units = Class.forName(UNITS_OWNER);
            var u = Class.forName("иркут.физика.Единица");
            var q = Class.forName("иркут.физика.Величина");
            var value = u.getMethod("значение",double.class);
            Object first = value.invoke(unit(units,u,a),x);
            Object quantity;
            switch(operation) {
                case "CONVERT" -> {
                    if(target.isEmpty())throw new IllegalArgumentException("Target unit required");
                    quantity=first;
                }
                case "ADD","SUBTRACT","MULTIPLY","DIVIDE" -> {
                    Object second=value.invoke(unit(units,u,b),y);
                    String method=switch(operation){
                        case "ADD"->"сложить";case "SUBTRACT"->"вычесть";
                        case "MULTIPLY"->"умножить";default->"разделить";
                    };
                    quantity=q.getMethod(method,q).invoke(first,second);
                }
                case "POWER" -> quantity=q.getMethod("степень",int.class).invoke(first,exponent);
                default -> throw new IllegalArgumentException("Unknown quantity operation");
            }
            si=(double)q.getMethod("си").invoke(quantity);
            dimension=q.getMethod("размерность").invoke(quantity).toString();
            absolute=(boolean)q.getMethod("абсолютная_температура").invoke(quantity);
            if(!target.isEmpty()){
                Object destination=unit(units,u,target);
                converted=(double)q.getMethod("в",u).invoke(quantity,destination);
                if(!Double.isFinite(converted))throw new IllegalArgumentException("Nonfinite conversion");
                symbol=destination.toString();
                hasTarget=true;
            }
        } catch(Exception ex) {
            var cause=ex instanceof java.lang.reflect.InvocationTargetException invocation?invocation.getCause():ex;
            error=cause==null?ex.toString():cause.toString();
            if(error.length()>1024)error=error.substring(0,1024);
        }
        try(var out=new DataOutputStream(Files.newOutputStream(pending))){
            out.writeInt(MAGIC);out.writeBoolean(error==null);
            if(error!=null)writeValue(out,String.class,error);
            else{
                out.writeDouble(si);writeValue(out,String.class,dimension);out.writeBoolean(absolute);
                out.writeBoolean(hasTarget);out.writeDouble(converted);writeValue(out,String.class,symbol);
            }
        }
        Files.move(pending,result,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    static boolean symbolicMethod(String name, String descriptor) {
        String result = "Lиркут/математика/Выражение;";
        return (name.equals("производная") && descriptor.equals("(I)" + result))
                || ((name.equals("упростить") || name.equals("первообразная")) && descriptor.equals("()" + result));
    }

    private static double[][] symbolicSamples(Class<?> owner, Object original, Object transformed,
                                               double from, double to, int count) throws Exception {
        var evaluate = owner.getMethod("вычислить", double.class);
        double[][] samples = new double[3][count];
        for (int i = 0; i < count; i++) {
            double f = i / (double)(count - 1);
            double x = from * (1 - f) + to * f;
            samples[0][i] = x;
            samples[1][i] = (double)evaluate.invoke(original, x);
            samples[2][i] = (double)evaluate.invoke(transformed, x);
        }
        return samples;
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("--session")) {
            session(Long.parseLong(args[1]));
            return;
        }
        if (args.length != 5) throw new IllegalArgumentException("Invalid worker arguments");
        var descriptor = identifier(args[2]);
        var signature = signature(descriptor);
        if (!descriptor.equals(signature.toMethodDescriptorString())) throw new IllegalArgumentException("Use session for adapters");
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
