package org.irkut.idea.science;

import java.util.ArrayList;
import java.util.Arrays;

final class IrkutScientificValues {
    private static final int MAX_TEXT = IrkutScientificWire.MAX_FILE;

    private IrkutScientificValues() {}

    static Object parse(Class<?> type, String input) {
        if (input.length() > MAX_TEXT) throw new IllegalArgumentException("Input too large");
        String text = input.strip();
        if (type == String.class) return input;
        if (type == double.class) return Double.parseDouble(text);
        if (type == int.class) return Integer.parseInt(text);
        if (type == long.class) return Long.parseLong(text);
        if (type == boolean.class) {
            if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("истина")) return true;
            if (text.equalsIgnoreCase("false") || text.equalsIgnoreCase("ложь")) return false;
            throw new IllegalArgumentException("true / false");
        }
        if (type == double[].class) return doubles(text, IrkutScientificWire.MAX_ELEMENTS);
        if (type == int[].class) {
            String[] parts = tokens(text, IrkutScientificWire.MAX_ELEMENTS);
            int[] result = new int[parts.length];
            for (int i = 0; i < parts.length; i++) result[i] = Integer.parseInt(parts[i]);
            return result;
        }
        if (type == double[][].class) {
            if (text.isEmpty()) return new double[0][];
            var rows = new ArrayList<double[]>();
            int remaining = IrkutScientificWire.MAX_ELEMENTS, width = -1;
            for (String line : text.split("\\R", -1)) {
                if (rows.size() >= IrkutScientificWire.MAX_ROWS) throw new IllegalArgumentException("Too many rows");
                double[] row = doubles(line.strip(), remaining);
                if (row.length == 0 || (width >= 0 && width != row.length))
                    throw new IllegalArgumentException("Matrix rows must have equal nonzero length");
                width = row.length; remaining -= width; rows.add(row);
            }
            return rows.toArray(double[][]::new);
        }
        throw new IllegalArgumentException("Unsupported input type");
    }

    private static String[] tokens(String text, int limit) {
        if (text.isEmpty()) return new String[0];
        String[] parts = text.split("(?:\\s*,\\s*|\\s+)", limit + 1);
        if (parts.length > limit || Arrays.stream(parts).anyMatch(String::isEmpty))
            throw new IllegalArgumentException("Invalid array length or separator");
        return parts;
    }

    private static double[] doubles(String text, int limit) {
        String[] parts = tokens(text, limit);
        double[] result = new double[parts.length];
        for (int i = 0; i < parts.length; i++) result[i] = Double.parseDouble(parts[i]);
        return result;
    }

    static String format(Object value) {
        if (value instanceof double[] a) return Arrays.toString(a);
        if (value instanceof int[] a) return Arrays.toString(a);
        if (value instanceof double[][] a) {
            var out = new StringBuilder();
            for (double[] row : a) out.append(Arrays.toString(row)).append('\n');
            return out.toString();
        }
        return String.valueOf(value);
    }
}
