package org.irkut.idea.color;

import java.util.regex.Pattern;

final class IrkutColorNumbers {
    enum Kind { INT, FLOAT, DOUBLE }
    record Number(double value, Kind kind) {}
    private static final Pattern LITERAL = Pattern.compile("(?:[0-9]+(?:_[0-9]+)*)(?:\\.[0-9]+(?:_[0-9]+)*)?(?:[eE][+-]?[0-9]+(?:_[0-9]+)*)?[fF]?");
    private final String text;
    private int pos;
    private int operations;

    private IrkutColorNumbers(String text) { this.text = text; }

    static Number evaluate(String text) {
        if (text.length() > 160) return null;
        try {
            var parser = new IrkutColorNumbers(text);
            Number n = parser.expression(0);
            parser.space();
            return parser.pos == text.length() ? n : null;
        } catch (IllegalArgumentException ex) { return null; }
    }

    static boolean literal(String text) { return LITERAL.matcher(text.strip()).matches(); }

    private Number expression(int depth) {
        Number value = term(depth);
        while (true) {
            if (take('+')) value = binary('+', value, term(depth));
            else if (take('-')) value = binary('-', value, term(depth));
            else return value;
        }
    }

    private Number term(int depth) {
        Number value = atom(depth);
        while (true) {
            if (take('*')) value = binary('*', value, atom(depth));
            else if (take('/')) value = binary('/', value, atom(depth));
            else return value;
        }
    }

    private Number atom(int depth) {
        if (depth > 12 || ++operations > 64) throw new IllegalArgumentException();
        if (take('-')) {
            Number n = atom(depth + 1);
            return checked(-n.value, n.kind);
        }
        if (take('(')) {
            Number n = expression(depth + 1);
            if (!take(')')) throw new IllegalArgumentException();
            return n;
        }
        space();
        var matcher = LITERAL.matcher(text).region(pos, text.length());
        if (!matcher.lookingAt()) throw new IllegalArgumentException();
        String s = matcher.group().replace("_", "");
        pos = matcher.end();
        if (s.endsWith("f") || s.endsWith("F")) return checked(Float.parseFloat(s.substring(0, s.length() - 1)), Kind.FLOAT);
        if (s.indexOf('.') >= 0 || s.indexOf('e') >= 0 || s.indexOf('E') >= 0) return checked(Double.parseDouble(s), Kind.DOUBLE);
        return checked(Integer.parseInt(s), Kind.INT);
    }

    private static Number binary(char op, Number a, Number b) {
        if (a.kind != b.kind && (a.kind == Kind.FLOAT && b.kind == Kind.INT || a.kind == Kind.INT && b.kind == Kind.FLOAT)) throw new IllegalArgumentException();
        if (op == '/' && b.value == 0) throw new IllegalArgumentException();
        Kind kind = a.kind == Kind.DOUBLE || b.kind == Kind.DOUBLE ? Kind.DOUBLE : a.kind == Kind.FLOAT || b.kind == Kind.FLOAT ? Kind.FLOAT : op == '/' ? Kind.DOUBLE : Kind.INT;
        double v = switch (op) {
            case '+' -> a.value + b.value;
            case '-' -> a.value - b.value;
            case '*' -> a.value * b.value;
            case '/' -> a.value / b.value;
            default -> throw new IllegalArgumentException();
        };
        return checked(v, kind);
    }

    private static Number checked(double value, Kind kind) {
        if (kind == Kind.FLOAT) value = (float)value;
        if (!Double.isFinite(value) || kind == Kind.INT && (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE || value != Math.rint(value))) throw new IllegalArgumentException();
        return new Number(value, kind);
    }

    private boolean take(char c) {
        space();
        if (pos == text.length() || text.charAt(pos) != c) return false;
        if (pos + 1 < text.length() && (c == '/' && text.charAt(pos + 1) == '/' || c == '*' && text.charAt(pos + 1) == '*')) throw new IllegalArgumentException();
        pos++;
        return true;
    }
    private void space() { while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++; }
}
