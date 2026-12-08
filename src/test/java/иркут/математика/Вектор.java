package иркут.математика;
public final class Вектор {
    private final double[] a;
    public Вектор(double[] a) { if (a.length == 0) throw new IllegalArgumentException(); this.a = a.clone(); }
    public double[] данные() { return a.clone(); }
    public Вектор сложить(Вектор b) { return new Вектор(new double[]{a[0]+b.a[0], a[1]+b.a[1]}); }
    public Вектор add(Вектор b) { return сложить(b); }
    public double длина() { return Math.hypot(a[0], a[1]); }
    public Вектор умножить(double n) { return new Вектор(new double[]{a[0]*n,a[1]*n}); }
}
