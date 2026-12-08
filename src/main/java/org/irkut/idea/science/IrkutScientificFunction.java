package org.irkut.idea.science;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.function.DoubleUnaryOperator;

final class IrkutScientificFunction {
    static final int MAX_LENGTH = 256;
    static final int MAX_SAMPLES = 4096;
    private static final IrkutScientificData.Point GAP =
            new IrkutScientificData.Point(Double.NaN, Double.NaN);

    record Sample(List<IrkutScientificData.Point> points, int valid, int missing) {
        Sample { points = List.copyOf(points); }
    }

    private IrkutScientificFunction() {}

    static DoubleUnaryOperator compile(String formula) {
        if (formula.length() > MAX_LENGTH) throw new IllegalArgumentException("Formula too long");
        var parser = new Parser(formula);
        var expression = parser.sum();
        parser.space();
        if (parser.pos != formula.length()) throw parser.error();
        return expression;
    }

    static Sample sample(DoubleUnaryOperator expression, double from, double to, int count) {
        if (!Double.isFinite(from) || !Double.isFinite(to) || from >= to
                || count < 2 || count > MAX_SAMPLES) throw new IllegalArgumentException("Invalid range or sample count");
        var points = new ArrayList<IrkutScientificData.Point>(count);
        int valid = 0, missing = 0;
        double previousX = Double.NaN, previousY = Double.NaN;
        for (int i = 0; i < count; i++) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            double f = i / (double)(count - 1);
            double x = from * (1 - f) + to * f;
            double y = expression.applyAsDouble(x);
            if (!Double.isFinite(y)) {
                points.add(GAP);
                missing++;
            } else {
                if (Double.isFinite(previousY)) {
                    double middle = expression.applyAsDouble(previousX * 0.5 + x * 0.5);
                    double scale = Math.max(Math.abs(previousY), Math.abs(y));
                    if (!Double.isFinite(middle) || (scale > 0 && Math.abs(middle) / scale > 16)) points.add(GAP);
                }
                points.add(new IrkutScientificData.Point(x, y));
                valid++;
            }
            previousX = x;
            previousY = y;
        }
        return new Sample(points, valid, missing);
    }

    private static final class Parser {
        private final String s;
        private int pos;
        Parser(String s) { this.s = s; }

        void space() { while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++; }
        boolean take(char c) {
            space();
            if (pos < s.length() && s.charAt(pos) == c) { pos++; return true; }
            return false;
        }
        IllegalArgumentException error() { return new IllegalArgumentException("Invalid formula at " + (pos + 1)); }

        DoubleUnaryOperator sum() {
            var result = product();
            while (true) {
                if (take('+')) { var a = result; var b = product(); result = x -> a.applyAsDouble(x) + b.applyAsDouble(x); }
                else if (take('-')) { var a = result; var b = product(); result = x -> a.applyAsDouble(x) - b.applyAsDouble(x); }
                else return result;
            }
        }

        DoubleUnaryOperator product() {
            var result = unary();
            while (true) {
                if (take('*')) { var a = result; var b = unary(); result = x -> a.applyAsDouble(x) * b.applyAsDouble(x); }
                else if (take('/')) { var a = result; var b = unary(); result = x -> a.applyAsDouble(x) / b.applyAsDouble(x); }
                else return result;
            }
        }

        DoubleUnaryOperator unary() {
            if (take('+')) return unary();
            if (take('-')) { var a = unary(); return x -> -a.applyAsDouble(x); }
            return power();
        }

        DoubleUnaryOperator power() {
            var a = atom();
            if (take('^')) { var b = unary(); return x -> Math.pow(a.applyAsDouble(x), b.applyAsDouble(x)); }
            return a;
        }

        DoubleUnaryOperator atom() {
            if (take('(')) {
                var a = sum();
                if (!take(')')) throw error();
                return a;
            }
            space();
            int begin = pos;
            if (pos < s.length() && Character.isLetter(s.charAt(pos))) {
                while (pos < s.length() && Character.isLetter(s.charAt(pos))) pos++;
                String name = s.substring(begin, pos).toLowerCase(Locale.ROOT);
                if (name.equals("x") || name.equals("х")) return x -> x;
                if (name.equals("pi") || name.equals("π")) return x -> Math.PI;
                if (name.equals("e")) return x -> Math.E;
                DoubleUnaryOperator fn = switch (name) {
                    case "sin", "син" -> Math::sin;
                    case "cos", "кос" -> Math::cos;
                    case "tan", "тан" -> Math::tan;
                    case "sqrt", "корень" -> Math::sqrt;
                    case "abs", "модуль" -> Math::abs;
                    case "exp" -> Math::exp;
                    case "ln" -> Math::log;
                    case "log", "logten" -> Math::log10;
                    default -> throw error();
                };
                if (!take('(')) throw error();
                var a = sum();
                if (!take(')')) throw error();
                return x -> fn.applyAsDouble(a.applyAsDouble(x));
            }
            while (pos < s.length() && (digit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
            if (pos > begin && pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                pos++;
                if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) pos++;
                while (pos < s.length() && digit(s.charAt(pos))) pos++;
            }
            if (begin == pos) throw error();
            double value = IrkutScientificData.number(s.substring(begin, pos), false);
            if (!Double.isFinite(value)) throw error();
            return x -> value;
        }

        private boolean digit(char c) { return c >= '0' && c <= '9'; }
    }
}
