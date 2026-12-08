package org.irkut.idea.science;

import java.util.Arrays;

final class IrkutScientificGrid {
    static final int MAX_COLUMNS = 512;
    private String[][] cells;
    private final int fixedRows, fixedColumns;

    IrkutScientificGrid(int rows, int columns, int fixedRows, int fixedColumns) {
        this.fixedRows = fixedRows;
        this.fixedColumns = fixedColumns;
        validate(rows, columns);
        cells = new String[rows][columns];
        for (String[] row : cells) Arrays.fill(row, "0");
    }

    int rows() { return cells.length; }
    int columns() { return cells[0].length; }
    String get(int row, int column) { return cells[row][column]; }
    void set(int row, int column, String value) { cells[row][column] = value; }

    private void validate(int rows, int columns) {
        if (rows < 1 || columns < 1 || columns > MAX_COLUMNS || rows > IrkutScientificWire.MAX_ROWS ||
                (long) rows * columns > IrkutScientificWire.MAX_ELEMENTS ||
                (fixedRows > 0 && rows != fixedRows) || (fixedColumns > 0 && columns != fixedColumns))
            throw new IllegalArgumentException("Invalid grid dimensions");
    }

    void resize(int rows, int columns) {
        validate(rows, columns);
        var next = new String[rows][columns];
        for (int i = 0; i < rows; i++) {
            Arrays.fill(next[i], "0");
            if (i < cells.length) System.arraycopy(cells[i], 0, next[i], 0, Math.min(columns, cells[i].length));
        }
        cells = next;
    }

    void paste(String text, int row, int column) {
        if (text.length() > IrkutScientificWire.MAX_FILE || row < 0 || column < 0)
            throw new IllegalArgumentException("Invalid pasted data");
        String[] lines = text.strip().split("\\R", -1);
        if (lines.length > IrkutScientificWire.MAX_ROWS) throw new IllegalArgumentException("Too many rows");
        String[][] data = new String[lines.length][];
        int width = -1;
        for (int i = 0; i < lines.length; i++) {
            data[i] = lines[i].strip().split("(?:\\s*[,;]\\s*|\\s+)", -1);
            if (width < 0) width = data[i].length;
            if (width > MAX_COLUMNS || (long) width * lines.length > IrkutScientificWire.MAX_ELEMENTS)
                throw new IllegalArgumentException("Pasted data too large");
            if (data[i].length != width || Arrays.stream(data[i]).anyMatch(String::isBlank))
                throw new IllegalArgumentException("Pasted data must be rectangular");
        }
        resize(Math.max(rows(), row + data.length), Math.max(columns(), column + width));
        for (int i = 0; i < data.length; i++)
            System.arraycopy(data[i], 0, cells[row+i], column, width);
    }

    String text() {
        var out = new StringBuilder();
        for (int i = 0; i < rows(); i++) {
            if (i > 0) out.append('\n');
            for (int j = 0; j < columns(); j++) {
                if (j > 0) out.append(' ');
                String value = cells[i][j].strip();
                if (value.isEmpty() || value.chars().anyMatch(c -> Character.isWhitespace(c) || c == ',' || c == ';'))
                    throw new IllegalArgumentException("Invalid cell [" + (i+1) + ", " + (j+1) + "]");
                out.append(value);
            }
        }
        return out.toString();
    }

    static IrkutScientificGrid from(Object value, boolean complex) {
        if (value instanceof double[] a) {
            var grid = new IrkutScientificGrid(1, Math.max(complex ? 2 : 1, a.length), 1, complex ? 2 : 0);
            for (int i = 0; i < a.length; i++) grid.set(0,i,Double.toString(a[i]));
            return grid;
        }
        if (value instanceof int[] a) {
            var grid = new IrkutScientificGrid(1, Math.max(1,a.length),1,0);
            for (int i=0;i<a.length;i++) grid.set(0,i,Integer.toString(a[i]));
            return grid;
        }
        if (value instanceof double[][] a) {
            if (a.length == 0) return new IrkutScientificGrid(2,2,0,0);
            var grid = new IrkutScientificGrid(a.length, a[0].length,0,0);
            for (int i=0;i<a.length;i++) {
                if (a[i].length != grid.columns()) throw new IllegalArgumentException("Matrix must be rectangular");
                for (int j=0;j<a[i].length;j++) grid.set(i,j,Double.toString(a[i][j]));
            }
            return grid;
        }
        throw new IllegalArgumentException("Unsupported grid value");
    }
}
