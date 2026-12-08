package иркут.наука;

public class Структуры {
    private static int calls;
    public static int счётчик() { return ++calls; }
    public static int ошибка(int value) {
        if (value < 0) throw new IllegalArgumentException("negative");
        return value;
    }
    public static double[] масштаб(double[] a, double factor) {
        return java.util.Arrays.stream(a).map(x -> x * factor).toArray();
    }
    public static double[][] матрица(double[][] a) { return a; }
    public static int[] индексы(int[] a) { return a; }
    public static String текст(String value, int n, long k, boolean enabled) {
        return value + ":" + n + ":" + k + ":" + enabled;
    }
    public static boolean проверка(boolean value) { return !value; }
    public static int число(int value) { return value; }
    public static long длинное(long value) { return value; }
    public static Object объект(Object value) { return value; }
}
