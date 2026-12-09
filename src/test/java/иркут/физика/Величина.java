package иркут.физика;
public final class Величина {
    private final double si;private final Размерность dim;private final boolean absolute;
    Величина(double s,Размерность d,boolean a){if(!Double.isFinite(s)||(a&&s<0))throw new IllegalArgumentException();si=s;dim=d;absolute=a;}
    public double си(){return si;}
    public Размерность размерность(){return dim;}
    public boolean абсолютная_температура(){return absolute;}
    public double в(Единица u){if(!dim.equals(u.dim)||absolute!=u.absolute)throw new IllegalArgumentException();return(si-u.offset)/u.factor;}
    public Величина сложить(Величина b){if(!dim.equals(b.dim)||(absolute&&b.absolute))throw new IllegalArgumentException();return new Величина(si+b.si,dim,absolute||b.absolute);}
    public Величина вычесть(Величина b){if(!dim.equals(b.dim)||(!absolute&&b.absolute))throw new IllegalArgumentException();return new Величина(si-b.si,dim,absolute&&!b.absolute);}
    private void linear(Величина b){if(absolute||b.absolute)throw new IllegalArgumentException();}
    public Величина умножить(Величина b){linear(b);return new Величина(si*b.si,dim.умножить(b.dim),false);}
    public Величина разделить(Величина b){linear(b);if(b.si==0)throw new ArithmeticException();return new Величина(si/b.si,dim.разделить(b.dim),false);}
    public Величина степень(int n){linear(this);return new Величина(Math.pow(si,n),dim.степень(n),false);}
}
