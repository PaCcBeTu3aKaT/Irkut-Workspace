package org.irkut.idea.color;

import java.awt.Color;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.irkut.idea.color.IrkutColorRegistry.Form;
import org.irkut.idea.color.IrkutColorNumbers.Kind;

final class IrkutColorCodec {
    record Value(Form form, List<String> arguments, Color color, boolean integer, String webStyle) {
        Value { arguments = List.copyOf(arguments); }
    }
    private static final Pattern HEX = Pattern.compile("(?i)(#|0x)?([0-9a-f]{3,8})");
    private static final Pattern CSS = Pattern.compile("(?i)(rgb|rgba|hsl|hsla)\\s*\\(([^()]+)\\)");
    private static final Pattern DECIMAL = Pattern.compile("[+-]?[0-9]+(?:\\.[0-9]+)?");

    static Value decode(Form form, List<String> args) {
        if (form == null) return null;
        if (form == Form.GDX_HEX || form == Form.FX_WEB) return web(form, args);
        int n = args.size();
        if (n != 3 && n != 4 || (form == Form.GDX_RGBA || form == Form.FX_NEW) && n != 4) return null;
        var numbers = args.stream().map(IrkutColorNumbers::evaluate).toList();
        if (numbers.stream().anyMatch(java.util.Objects::isNull)) return null;
        boolean integer = form == Form.FX_RGB || form == Form.AWT_NEW && numbers.stream().allMatch(v -> v.kind() == Kind.INT);
        if (form == Form.AWT_NEW && !integer && numbers.stream().anyMatch(v -> v.kind() != Kind.FLOAT)) return null;
        if (form == Form.GDX_RGBA && numbers.stream().anyMatch(v -> v.kind() != Kind.FLOAT && v.kind() != Kind.INT)) return null;
        if (form == Form.GDX_RGBA) for (int i = 0; i < n; i++) if (numbers.get(i).kind() == Kind.INT && !IrkutColorNumbers.literal(args.get(i))) return null;
        if (integer && numbers.subList(0, 3).stream().anyMatch(v -> v.kind() != Kind.INT)) return null;
        if (form == Form.AWT_NEW && integer && n == 4 && numbers.get(3).kind() != Kind.INT) return null;
        double r = numbers.get(0).value(), g = numbers.get(1).value(), b = numbers.get(2).value(), a = n == 4 ? numbers.get(3).value() : form == Form.AWT_NEW && integer ? 255 : 1;
        if (form == Form.AWT_NEW && integer) a /= 255;
        if (!unit(a)) return null;
        Color color;
        if (form == Form.FX_HSB) {
            if (!unit(g) || !unit(b)) return null;
            color = fromHsv(r,g,b,a);
        } else {
            if (integer) { r /= 255; g /= 255; b /= 255; }
            if (!unit(r) || !unit(g) || !unit(b)) return null;
            color = new Color(channel(r), channel(g), channel(b), channel(a));
        }
        return new Value(form, args, color, integer, "");
    }

    private static Value web(Form form, List<String> args) {
        if (args.size() != 1) return null;
        String text = args.getFirst();
        if (text.length() < 3 || text.length() > 160 || text.charAt(0) != '"' || text.charAt(text.length() - 1) != '"') return null;
        String raw = text.substring(1, text.length() - 1);
        var hex = HEX.matcher(raw);
        if (hex.matches()) {
            String prefix = hex.group(1) == null ? "" : hex.group(1), digits = hex.group(2);
            int length = digits.length();
            if (form == Form.GDX_HEX && (!prefix.isEmpty() && !prefix.equals("#") || length != 6 && length != 8)) return null;
            if (length != 3 && length != 4 && length != 6 && length != 8) return null;
            String expanded = length <= 4 ? digits.chars().mapToObj(c -> "" + (char)c + (char)c).reduce("", String::concat) : digits;
            int r = Integer.parseInt(expanded.substring(0, 2), 16), g = Integer.parseInt(expanded.substring(2, 4), 16), b = Integer.parseInt(expanded.substring(4, 6), 16), a = expanded.length() == 8 ? Integer.parseInt(expanded.substring(6, 8), 16) : 255;
            return new Value(form, args, new Color(r,g,b,a), false, "hex");
        }
        if (form != Form.FX_WEB) return null;
        var css = CSS.matcher(raw);
        if (!css.matches()) return null;
        String style = css.group(1).toLowerCase(Locale.ROOT);
        String[] parts = css.group(2).split(",", -1);
        boolean alpha = style.endsWith("a");
        if (parts.length != (alpha ? 4 : 3)) return null;
        try {
            double a = alpha ? decimal(parts[3]) : 1;
            if (!unit(a)) return null;
            Color color;
            if (style.startsWith("hsl")) {
                double h = decimal(parts[0]), s = percent(parts[1]), l = percent(parts[2]);
                if (!unit(s) || !unit(l)) return null;
                color = fromHsv(h,s,l,a);
            } else {
                boolean percent = parts[0].strip().endsWith("%");
                double[] rgb = new double[3];
                for (int i = 0; i < 3; i++) {
                    if (parts[i].strip().endsWith("%") != percent) return null;
                    if (!percent && !parts[i].strip().matches("[0-9]+")) return null;
                    rgb[i] = percent ? percent(parts[i]) : decimal(parts[i]) / 255;
                    if (!unit(rgb[i])) return null;
                }
                color = new Color(channel(rgb[0]),channel(rgb[1]),channel(rgb[2]),channel(a));
            }
            return new Value(form,args,color,false,style);
        } catch (IllegalArgumentException ex) { return null; }
    }

    static List<String> encode(Value value, Color color) {
        if (value.color.equals(color)) return value.arguments;
        if (value.form == Form.GDX_HEX || value.form == Form.FX_WEB) return List.of(encodeWeb(value,color));
        var old = value.arguments;
        boolean alpha = old.size() == 4 || color.getAlpha() != 255;
        var out = new ArrayList<String>();
        if (value.form == Form.FX_HSB) {
            double[] hsb = toHsv(color);
            out.add(decimalLiteral(hsb[0], old.get(0), false));
            out.add(decimalLiteral(hsb[1], old.get(1), false));
            out.add(decimalLiteral(hsb[2], old.get(2), false));
        } else {
            int[] rgb = {color.getRed(),color.getGreen(),color.getBlue()};
            for (int i = 0; i < 3; i++) out.add(value.integer ? Integer.toString(rgb[i]) : decimalLiteral(rgb[i]/255.0, old.get(i), value.form == Form.GDX_RGBA || value.form == Form.AWT_NEW));
        }
        if (alpha) out.add(value.form == Form.AWT_NEW && value.integer ? Integer.toString(color.getAlpha()) : decimalLiteral(color.getAlpha()/255.0, old.size() == 4 ? old.get(3) : "", value.form == Form.GDX_RGBA || value.form == Form.AWT_NEW));
        return List.copyOf(out);
    }

    private static String encodeWeb(Value value, Color color) {
        String raw = value.arguments.getFirst();
        raw = raw.substring(1,raw.length()-1);
        if (value.webStyle.equals("hex")) {
            var m = HEX.matcher(raw); m.matches();
            String prefix = m.group(1) == null ? "" : m.group(1), original = m.group(2);
            boolean alpha = original.length() == 4 || original.length() == 8 || color.getAlpha() != 255;
            String digits = String.format(Locale.ROOT,"%02X%02X%02X",color.getRed(),color.getGreen(),color.getBlue()) + (alpha ? String.format(Locale.ROOT,"%02X",color.getAlpha()) : "");
            if (original.length() <= 4 && canShorten(digits)) {
                var shortHex = new StringBuilder();
                for (int i=0;i<digits.length();i+=2) shortHex.append(digits.charAt(i));
                digits = shortHex.toString();
            }
            if (original.chars().anyMatch(c -> c >= 'a' && c <= 'f') && original.chars().noneMatch(c -> c >= 'A' && c <= 'F')) digits = digits.toLowerCase(Locale.ROOT);
            return "\"" + prefix + digits + "\"";
        }
        boolean alpha = value.webStyle.endsWith("a") || color.getAlpha() != 255;
        boolean hsl = value.webStyle.startsWith("hsl");
        String name = (hsl ? "hsl" : "rgb") + (alpha ? "a" : "");
        var m = CSS.matcher(raw); m.matches();
        String[] parts = m.group(2).split(",", -1);
        String values;
        if (hsl) {
            double[] h = toHsv(color);
            values = decimalText(h[0]) + ", " + decimalText(h[1]*100) + "%, " + decimalText(h[2]*100) + "%";
        } else if (parts[0].strip().endsWith("%")) {
            values = decimalText(color.getRed()/255.0*100)+"%, "+decimalText(color.getGreen()/255.0*100)+"%, "+decimalText(color.getBlue()/255.0*100)+"%";
        } else values = color.getRed()+", "+color.getGreen()+", "+color.getBlue();
        if (alpha) values += ", " + decimalText(color.getAlpha()/255.0);
        if (m.group(1).equals(m.group(1).toUpperCase(Locale.ROOT))) name = name.toUpperCase(Locale.ROOT);
        return "\"" + name + "(" + values + ")\"";
    }

    private static boolean canShorten(String digits) {
        for (int i = 0; i < digits.length(); i += 2) if (digits.charAt(i) != digits.charAt(i+1)) return false;
        return true;
    }

    private static String decimalLiteral(double v, String old, boolean forceFloat) {
        if (forceFloat) return Float.toString((float)v) + (old.endsWith("F") ? "F" : "f");
        if (old.endsWith("f") || old.endsWith("F")) return Float.toString((float)v) + old.charAt(old.length()-1);
        return Double.toString(v);
    }
    private static String decimalText(double v) { return BigDecimal.valueOf(v).setScale(8,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    private static double decimal(String s) {
        s = s.strip();
        if (!DECIMAL.matcher(s).matches()) throw new IllegalArgumentException();
        double n = Double.parseDouble(s);
        if (!Double.isFinite(n)) throw new IllegalArgumentException();
        return n;
    }
    private static double percent(String s) {
        s=s.strip();
        if (!s.endsWith("%")) throw new IllegalArgumentException();
        return decimal(s.substring(0,s.length()-1))/100;
    }
    private static boolean unit(double n) { return Double.isFinite(n) && n >= 0 && n <= 1; }
    private static int channel(double n) { return (int)Math.round(n*255); }
    private static Color fromHsv(double hue,double s,double v,double a) {
        double h=((hue%360+360)%360)/60,c=v*s,x=c*(1-Math.abs(h%2-1)),m=v-c;
        double[] rgb=switch ((int)h) { case 0 -> new double[]{c,x,0}; case 1 -> new double[]{x,c,0}; case 2 -> new double[]{0,c,x}; case 3 -> new double[]{0,x,c}; case 4 -> new double[]{x,0,c}; default -> new double[]{c,0,x}; };
        return new Color(channel(rgb[0]+m),channel(rgb[1]+m),channel(rgb[2]+m),channel(a));
    }
    private static double[] toHsv(Color c) {
        double r=c.getRed()/255.0,g=c.getGreen()/255.0,b=c.getBlue()/255.0,max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),delta=max-min;
        if (delta==0) return new double[]{0,0,max};
        double h=max==r?(g-b)/delta:max==g?(b-r)/delta+2:(r-g)/delta+4;
        return new double[]{(h*60+360)%360,delta/max,max};
    }
}
