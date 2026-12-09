package иркут.физика;
public final class Размерность {
    private final int[] e;
    public Размерность(int... e){this.e=e.clone();}
    public Размерность умножить(Размерность b){int[] r=new int[7];for(int i=0;i<7;i++)r[i]=e[i]+b.e[i];return new Размерность(r);}
    public Размерность разделить(Размерность b){return умножить(b.степень(-1));}
    public Размерность степень(int n){return new Размерность(java.util.Arrays.stream(e).map(i->i*n).toArray());}
    @Override public boolean equals(Object b){return b instanceof Размерность d&&java.util.Arrays.equals(e,d.e);}
    @Override public int hashCode(){return java.util.Arrays.hashCode(e);}
    @Override public String toString(){return java.util.Arrays.toString(e);}
}
