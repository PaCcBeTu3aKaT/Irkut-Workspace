package иркут.физика;
public final class Единица {
    final String symbol;final Размерность dim;final double factor,offset;final boolean absolute;
    Единица(String s,Размерность d,double f,double o,boolean a){symbol=s;dim=d;factor=f;offset=o;absolute=a;}
    public Величина значение(double x){return new Величина(x*factor+offset,dim,absolute);}
    @Override public String toString(){return symbol;}
}
