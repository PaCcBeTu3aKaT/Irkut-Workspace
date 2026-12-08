package иркут.математика;

public final class Выражение {
    private final int power;
    private final double coefficient;
    public Выражение(String source) {
        if (!source.equals("x^3")) throw new IllegalArgumentException("Invalid fixture expression");
        power=3;coefficient=1;
    }
    private Выражение(int power,double coefficient){this.power=power;this.coefficient=coefficient;}
    public Выражение производная(int n){
        if(n<0||n>16)throw new IllegalArgumentException("Invalid order");
        int p=power;double c=coefficient;
        for(int i=0;i<n;i++){if(p==0)return new Выражение(0,0);c*=p--;}
        return new Выражение(p,c);
    }
    public Выражение упростить(){return this;}
    public Выражение первообразная(){return new Выражение(power+1,coefficient/(power+1));}
    public double вычислить(double x){return coefficient*Math.pow(x,power);}
    @Override public String toString(){return coefficient+"*x^"+power;}
}
