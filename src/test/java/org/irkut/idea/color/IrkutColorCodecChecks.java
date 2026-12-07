package org.irkut.idea.color;

import java.awt.Color;
import java.util.List;
import java.util.Random;
import org.irkut.idea.color.IrkutColorRegistry.Form;

final class IrkutColorCodecChecks {
    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    private static IrkutColorCodec.Value value(Form f, String... args) {
        var v = IrkutColorCodec.decode(f, List.of(args));
        if (v == null) throw new AssertionError("No color: " + f + " " + List.of(args));
        return v;
    }
    static void rgb() {
        equal(new Color(51,102,204), value(Form.GDX_RGBA,"0.2f","0.4f","0.8f","1f").color());
        equal(new Color(255,128,0), value(Form.FX_RGB,"255","128","0").color());
        equal(new Color(51,102,204,128), value(Form.AWT_NEW,"51","102","204","128").color());
        equal(new Color(51,102,204), value(Form.AWT_NEW,"0.2f","0.4f","0.8f").color());
    }
    static void hex() {
        equal(new Color(0xA5,0xD6,0xA7,0x80),value(Form.GDX_HEX,"\"#A5D6A780\"").color());
        equal(new Color(0x33,0x66,0xCC),value(Form.FX_WEB,"\"#36c\"").color());
        equal(new Color(0x33,0x66,0xCC,0x80),value(Form.FX_WEB,"\"0x3366cc80\"").color());
        equal(null,IrkutColorCodec.decode(Form.GDX_HEX,List.of("\"#abc\"")));
        equal(null,IrkutColorCodec.decode(Form.GDX_HEX,List.of("\"0x3366cc\"")));
    }
    static void webAndHsv() {
        equal(new Color(0,255,0),value(Form.FX_HSB,"120.0","1.0","1.0").color());
        equal(new Color(51,102,204),value(Form.FX_WEB,"\"rgb(20%,40%,80%)\"").color());
        equal(new Color(255,128,0,128),value(Form.FX_WEB,"\"rgba(255,128,0,0.5)\"").color());
        equal(new Color(0,0,128),value(Form.FX_WEB,"\"hsl(240,100%,50%)\"").color());
        equal(new Color(115,153,115,64),value(Form.FX_WEB,"\"hsla(120,25%,60%,0.25)\"").color());
    }
    static void constantArithmetic() {
        equal(new Color(150,40,200),value(Form.FX_RGB,"100 + 50","20 * 2","200").color());
        equal(new Color(51,102,204),value(Form.GDX_RGBA,"0.1f + 0.1f","(0.8f / 2f)","0.8f","1f").color());
        equal(null,IrkutColorNumbers.evaluate("1/0"));
        equal(null,IrkutColorNumbers.evaluate("2147483647+1"));
        equal(null,IrkutColorNumbers.evaluate("(".repeat(15)+"1"+")".repeat(15)));
        equal(null,IrkutColorNumbers.evaluate("x+1"));
        equal(null,IrkutColorNumbers.evaluate("1//2"));
    }
    static void invalid() {
        equal(null,IrkutColorCodec.decode(Form.AWT_NEW,List.of("256","0","0")));
        equal(null,IrkutColorCodec.decode(Form.AWT_NEW,List.of("1.0","0.0","0.0")));
        equal(null,IrkutColorCodec.decode(Form.FX_RGB,List.of("255.0","0","0")));
        equal(null,IrkutColorCodec.decode(Form.GDX_RGBA,List.of("1f","0f","0f")));
        equal(null,IrkutColorCodec.decode(Form.FX_WEB,List.of("\"#gghhii\"")));
        equal(null,IrkutColorCodec.decode(Form.FX_WEB,List.of("\"rgb(256,0,0)\"")));
        equal(null,IrkutColorCodec.decode(Form.FX_WEB,List.of("\"rgb(20%,0,0)\"")));
        equal(null,IrkutColorCodec.decode(Form.FX_NEW,List.of("1.0","0.0","0.0")));
        equal(null,IrkutColorCodec.decode(Form.GDX_RGBA,List.of("значение","0f","0f","1f")));
    }
    static void formatAndAlpha() {
        var v=value(Form.GDX_HEX,"\"#aabbcc\"");
        equal(List.of("\"#ffee0080\""),IrkutColorCodec.encode(v,new Color(255,238,0,128)));
        equal(List.of("\"#aabbcc\""),IrkutColorCodec.encode(v,v.color()));
        equal(List.of("\"#1234\""),IrkutColorCodec.encode(value(Form.FX_WEB,"\"#abc\""),new Color(17,34,51,68)));
        equal(List.of("255","128","0","64"),IrkutColorCodec.encode(value(Form.AWT_NEW,"1","2","3"),new Color(255,128,0,64)));
        var f=IrkutColorCodec.encode(value(Form.GDX_RGBA,"0F","0f","0f","1f"),new Color(255,128,0,64));
        equal("1.0F",f.getFirst());
        equal(true,f.get(3).endsWith("f"));
        equal(true,IrkutColorCodec.encode(value(Form.FX_WEB,"\"hsl(0,100%,100%)\""),new Color(255,128,0,64)).getFirst().startsWith("\"hsla("));
    }
    static void roundTrips() {
        List<IrkutColorCodec.Value> formats = List.of(value(Form.GDX_HEX,"\"#3366cc\""),value(Form.GDX_RGBA,"0.2f","0.4f","0.8f","1f"),
                value(Form.FX_WEB,"\"#abc\""),value(Form.FX_WEB,"\"rgb(20%,40%,80%)\""),value(Form.FX_WEB,"\"hsl(120,100%,100%)\""),
                value(Form.FX_RGB,"51","102","204"),value(Form.FX_COLOR,"0.2","0.4","0.8"),value(Form.FX_NEW,"0.2","0.4","0.8","1.0"),
                value(Form.FX_HSB,"120.0","1.0","1.0"),value(Form.AWT_NEW,"51","102","204"),value(Form.AWT_NEW,"0.2f","0.4f","0.8f"));
        var rng=new Random(31);
        for (var v : formats) for(int i=0;i<100;i++) {
            var color=new Color(rng.nextInt(256),rng.nextInt(256),rng.nextInt(256),rng.nextInt(256));
            var output=IrkutColorCodec.encode(v,color);
            var decoded=IrkutColorCodec.decode(v.form(),output);
            if(decoded==null) throw new AssertionError(v.form()+" "+output);
            equal(color,decoded.color());
        }
    }
    static void registry() {
        equal(Form.GDX_HEX,IrkutColorRegistry.method(IrkutColorRegistry.GDX,"valueOf",false));
        equal(Form.FX_WEB,IrkutColorRegistry.method(IrkutColorRegistry.FX,"valueOf",false));
        equal(Form.GDX_RGBA,IrkutColorRegistry.method("com.badlogic.gdx.graphics.glutils.ShapeRenderer","setColor",true));
        equal(null,IrkutColorRegistry.method("example.Color","valueOf",false));
        equal(null,IrkutColorRegistry.method(IrkutColorRegistry.AWT,"valueOf",false));
        equal(null,IrkutColorRegistry.method(null,"setColor",true));
    }
    public static void main(String[] args) {
        rgb(); hex(); webAndHsv(); constantArithmetic(); invalid(); formatAndAlpha(); roundTrips(); registry();
        System.out.println("8 codec groups passed; 1100 randomized round trips passed.");
    }
}
