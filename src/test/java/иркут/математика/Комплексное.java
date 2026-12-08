package иркут.математика;
public final class Комплексное {
    private final double re, im;
    public Комплексное(double re, double im) { this.re=re; this.im=im; }
    public double действительная() { return re; }
    public double мнимая() { return im; }
    public Комплексное сопряжённое() { return new Комплексное(re,-im); }
}
