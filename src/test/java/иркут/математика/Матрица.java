package иркут.математика;
public final class Матрица {
    private final double[][] data;
    private Матрица(double[][] data) { this.data = data; }
    public static Матрица из_строк(double[][] data) { return new Матрица(data); }
    public double[][] строки_данных() { return data; }
    public Матрица транспонировать() {
        double[][] r = new double[data[0].length][data.length];
        for (int i=0;i<data.length;i++) for (int j=0;j<data[i].length;j++) r[j][i]=data[i][j];
        return new Матрица(r);
    }
}
