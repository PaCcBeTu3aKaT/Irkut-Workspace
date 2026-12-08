package org.irkut.idea.science;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class IrkutScientificSparse {
    static final int MAX_DIMENSION = 1_000_000;
    record Cell(int row, int column, double value) {}
    record Stats(long cells, long nonzero, long invalid, long zero) {
        double density() { return cells == 0 ? 0 : (double)nonzero / cells; }
    }
    private final int rows, columns;
    private final List<Cell> entries;

    IrkutScientificSparse(int rows, int columns, List<Cell> source) {
        if (rows < 1 || columns < 1 || rows > MAX_DIMENSION || columns > MAX_DIMENSION ||
                source.size() > IrkutScientificWire.MAX_ELEMENTS)
            throw new IllegalArgumentException("Invalid sparse matrix dimensions or entry count");
        this.rows = rows;
        this.columns = columns;
        var seen = new HashSet<Long>();
        var cells = new ArrayList<Cell>();
        for (Cell cell : source) {
            if (cell.row() < 0 || cell.row() >= rows || cell.column() < 0 || cell.column() >= columns)
                throw new IllegalArgumentException("Sparse coordinate outside matrix");
            long key = (long)cell.row() * columns + cell.column();
            if (!seen.add(key)) throw new IllegalArgumentException("Duplicate sparse coordinate");
            if (cell.value() != 0.0) cells.add(cell);
        }
        entries = List.copyOf(cells);
    }

    int rows() { return rows; }
    int columns() { return columns; }
    List<Cell> entries() { return entries; }

    static IrkutScientificSparse dense(double[][] values) {
        if (values.length == 0 || values[0] == null || values[0].length == 0)
            throw new IllegalArgumentException("Empty matrix");
        int width = values[0].length;
        if ((long)values.length * width > IrkutScientificWire.MAX_ELEMENTS)
            throw new IllegalArgumentException("Dense matrix too large");
        var cells = new ArrayList<Cell>();
        for (int r = 0; r < values.length; r++) {
            if (values[r] == null || values[r].length != width)
                throw new IllegalArgumentException("Sparse structure requires rectangular matrix");
            for (int c = 0; c < width; c++)
                if (values[r][c] != 0.0) cells.add(new Cell(r,c,values[r][c]));
        }
        return new IrkutScientificSparse(values.length,width,cells);
    }

    static IrkutScientificSparse parse(String text) {
        if (text.length() > IrkutScientificWire.MAX_FILE) throw new IllegalArgumentException("Sparse input too large");
        String[] lines = text.strip().split("\\R",-1);
        String[] dimensions = tokens(lines[0]);
        if (dimensions.length != 2) throw new IllegalArgumentException("First line: rows columns");
        int rows = Integer.parseInt(dimensions[0]), columns = Integer.parseInt(dimensions[1]);
        var cells = new ArrayList<Cell>();
        for (int i=1;i<lines.length;i++) {
            if (lines[i].isBlank()) continue;
            if (cells.size() >= IrkutScientificWire.MAX_ELEMENTS) throw new IllegalArgumentException("Too many sparse entries");
            String[] parts = tokens(lines[i]);
            if (parts.length != 3) throw new IllegalArgumentException("Expected row column value at line "+(i+1));
            int row = Integer.parseInt(parts[0]), col = Integer.parseInt(parts[1]);
            if (row < 1 || col < 1) throw new IllegalArgumentException("Coordinates start at 1");
            cells.add(new Cell(row-1,col-1,Double.parseDouble(parts[2])));
        }
        return new IrkutScientificSparse(rows,columns,cells);
    }

    private static String[] tokens(String line) { return line.strip().split("(?:\\s*[,;]\\s*|\\s+)",-1); }

    static boolean visible(Cell cell, double epsilon) {
        return !Double.isFinite(cell.value()) || Math.abs(cell.value()) > epsilon;
    }

    Stats stats(double epsilon) {
        if (!Double.isFinite(epsilon) || epsilon < 0) throw new IllegalArgumentException("Invalid threshold");
        long count = 0, invalid = 0;
        for (Cell cell : entries) {
            if (!Double.isFinite(cell.value())) invalid++;
            else if (visible(cell,epsilon)) count++;
        }
        long total = (long)rows * columns;
        return new Stats(total,count,invalid,total-count-invalid);
    }

    static int bin(int coordinate, int origin, int extent, int bins) {
        if (extent <= 0 || bins <= 0 || coordinate < origin || (long)coordinate >= (long)origin+extent)
            throw new IllegalArgumentException("Coordinate outside viewport");
        return (int)(((long)coordinate-origin)*bins/extent);
    }
}
