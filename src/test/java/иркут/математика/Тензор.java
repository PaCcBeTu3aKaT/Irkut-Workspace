package иркут.математика;
public final class Тензор {
    private final int[] shape;
    private final double[] data;
    public Тензор(int[] shape, double[] data) { this.shape=shape.clone(); this.data=data.clone(); }
    public int[] форма() { return shape.clone(); }
    public double[] данные() { return data.clone(); }
    public Тензор умножить(double k) { return new Тензор(shape, java.util.Arrays.stream(data).map(x->x*k).toArray()); }
}
