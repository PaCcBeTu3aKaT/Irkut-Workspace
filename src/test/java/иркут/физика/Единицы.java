package иркут.физика;
public final class Единицы {
    private static final Размерность LENGTH=new Размерность(1,0,0,0,0,0,0),TIME=new Размерность(0,0,1,0,0,0,0),TEMP=new Размерность(0,0,0,0,1,0,0);
    public static final Единица МЕТР=new Единица("м",LENGTH,1,0,false),КИЛОМЕТР=new Единица("км",LENGTH,1000,0,false),km=КИЛОМЕТР,СЕКУНДА=new Единица("с",TIME,1,0,false),ЦЕЛЬСИЙ=new Единица("°C",TEMP,1,273.15,true),ПЕРЕПАД_ЦЕЛЬСИЙ=new Единица("Δ°C",TEMP,1,0,false);
    public static final String OTHER="not a unit";
}
