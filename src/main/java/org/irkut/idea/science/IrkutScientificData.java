package org.irkut.idea.science;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.concurrent.CancellationException;
import java.util.regex.Pattern;

public final class IrkutScientificData {
    public static final int MAX_CHARS = 2_000_000;
    public static final int MAX_ROWS = 20_000;
    public static final int MAX_COLUMNS = 128;
    public static final int MAX_SERIES = 8;
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    public record Data(List<List<String>> rows, int columns, boolean truncated) {
        public Data { rows = rows.stream().map(List::copyOf).toList(); }
        public String value(int row, int column) {
            var values = rows.get(row);
            return column < values.size() ? values.get(column) : "";
        }
    }
    public record Point(double x, double y) {}
    public record Statistics(int count, int missing, double minimum, double maximum, double mean, double sampleDeviation) {}

    public record Series(int column, List<Point> points, Statistics statistics) {
        public Series { points = List.copyOf(points); }
    }

    private IrkutScientificData() {}

    public static List<Series> series(Data data, boolean header, int xColumn, List<Integer> yColumns, boolean decimalComma) {
        if (xColumn < -1 || xColumn >= data.columns()) throw new IllegalArgumentException("Invalid X column");
        var columns = new LinkedHashSet<>(yColumns);
        if (columns.size() > MAX_SERIES) throw new IllegalArgumentException("Too many series");
        var result = new ArrayList<Series>(columns.size());
        for (int column : columns) {
            if (column < 0 || column >= data.columns()) throw new IllegalArgumentException("Invalid Y column");
            checkCancelled();
            result.add(new Series(column, points(data, header, xColumn, column, decimalComma),
                    statistics(data, header, column, decimalComma)));
        }
        return List.copyOf(result);
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    public static Data parse(CharSequence source, char separator) {
        if (source.length() > MAX_CHARS) throw new IllegalArgumentException("Data exceeds preview size");
        if (separator != ',' && separator != '\t' && separator != ';') throw new IllegalArgumentException("Unsupported separator");
        var rows = new ArrayList<List<String>>();
        var row = new ArrayList<String>();
        var cell = new StringBuilder();
        boolean quoted = false, closed = false, started = false, truncated = false;
        int columns = 0;
        int offset = source.length() > 0 && source.charAt(0) == '\ufeff' ? 1 : 0;
        for (int i = offset; i < source.length(); i++) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            char c = source.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < source.length() && source.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else { quoted = false; closed = true; }
                } else cell.append(c);
                continue;
            }
            if (c == separator || c == '\r' || c == '\n') {
                append(row, cell);
                closed = false;
                started = false;
                if (c != separator) {
                    if (c == '\r' && i + 1 < source.length() && source.charAt(i + 1) == '\n') i++;
                    if (rows.size() == MAX_ROWS + 1) { truncated = true; break; }
                    columns = Math.max(columns, row.size());
                    rows.add(List.copyOf(row));
                    row.clear();
                }
            } else if (c == '"' && !started && !closed) {
                quoted = true;
                started = true;
            } else {
                if (closed || c == '"') throw new IllegalArgumentException("Invalid quoted field at character " + (i + 1));
                cell.append(c);
                started = true;
            }
        }
        if (!truncated) {
            if (quoted) throw new IllegalArgumentException("Unclosed quoted field");
            if (started || closed || !row.isEmpty() || cell.length() > 0) {
                append(row, cell);
                if (rows.size() == MAX_ROWS + 1) truncated = true;
                else { columns = Math.max(columns, row.size()); rows.add(List.copyOf(row)); }
            }
        }
        return new Data(rows, columns, truncated);
    }

    private static void append(List<String> row, StringBuilder cell) {
        if (row.size() == MAX_COLUMNS) throw new IllegalArgumentException("Too many data columns");
        row.add(cell.toString());
        cell.setLength(0);
    }

    public static double number(String text, boolean decimalComma) {
        String value = text.strip();
        if (decimalComma && value.indexOf('.') < 0) value = value.replace(',', '.');
        if (!NUMBER.matcher(value).matches()) return Double.NaN;
        try {
            double result = Double.parseDouble(value);
            return Double.isFinite(result) ? result : Double.NaN;
        } catch (NumberFormatException error) { return Double.NaN; }
    }

    public static List<Point> points(Data data, boolean header, int xColumn, int yColumn, boolean decimalComma) {
        var result = new ArrayList<Point>();
        int start = header ? 1 : 0;
        for (int i = start; i < data.rows().size(); i++) {
            checkCancelled();
            double x = xColumn < 0 ? i - start + 1 : number(data.value(i, xColumn), decimalComma);
            double y = number(data.value(i, yColumn), decimalComma);
            if (Double.isFinite(x) && Double.isFinite(y)) result.add(new Point(x, y));
            else result.add(new Point(Double.NaN, Double.NaN));
        }
        return List.copyOf(result);
    }

    public static Statistics statistics(Data data, boolean header, int column, boolean decimalComma) {
        int count = 0, missing = 0;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY, scale = 0;
        int start = header ? 1 : 0;
        for (int i = start; i < data.rows().size(); i++) {
            checkCancelled();
            double value = number(data.value(i, column), decimalComma);
            if (!Double.isFinite(value)) { missing++; continue; }
            count++;
            min = Math.min(min, value);
            max = Math.max(max, value);
            scale = Math.max(scale, Math.abs(value));
        }
        if (count == 0) return new Statistics(0, missing, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        if (scale == 0) return new Statistics(count, missing, min, max, 0, count > 1 ? 0 : Double.NaN);
        double mean = 0, m2 = 0;
        int n = 0;
        for (int i = start; i < data.rows().size(); i++) {
            checkCancelled();
            double value = number(data.value(i, column), decimalComma);
            if (!Double.isFinite(value)) continue;
            double v = value / scale;
            double delta = v - mean;
            mean += delta / ++n;
            m2 += delta * (v - mean);
        }
        return new Statistics(count, missing, min, max, mean * scale,
                count > 1 ? Math.sqrt(Math.max(0, m2 / (count - 1))) * scale : Double.NaN);
    }
}
