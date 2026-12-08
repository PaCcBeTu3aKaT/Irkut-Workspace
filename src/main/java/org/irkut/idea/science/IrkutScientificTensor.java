package org.irkut.idea.science;

final class IrkutScientificTensor {
    private final int[] shape, strides;
    private final double[] data;

    IrkutScientificTensor(double[][] encoded) {
        if (encoded == null || encoded.length != 2 || encoded[0] == null || encoded[1] == null ||
                encoded[0].length < 1 || encoded[0].length > 32 ||
                (long)encoded[0].length + encoded[1].length > IrkutScientificWire.MAX_ELEMENTS)
            throw new IllegalArgumentException("Invalid tensor payload");
        shape = new int[encoded[0].length];
        strides = new int[shape.length];
        long count = 1;
        for (int i = shape.length - 1; i >= 0; i--) {
            double n = encoded[0][i];
            if (!Double.isFinite(n) || n < 1 || n > IrkutScientificWire.MAX_ELEMENTS || n != Math.rint(n))
                throw new IllegalArgumentException("Invalid tensor dimension");
            shape[i] = (int)n;
            strides[i] = (int)count;
            count *= shape[i];
            if (count > IrkutScientificWire.MAX_ELEMENTS) throw new IllegalArgumentException("Tensor too large");
        }
        if (count != encoded[1].length) throw new IllegalArgumentException("Tensor shape and data mismatch");
        data = encoded[1].clone();
    }

    int rank() { return shape.length; }
    int size(int axis) { return shape[axis]; }
    int[] shape() { return shape.clone(); }
    int count() { return data.length; }
    double get(int index) { return data[index]; }

    double[][] slice(int rowAxis, int columnAxis, int[] fixed) {
        if (rowAxis < 0 || rowAxis >= rank() || columnAxis < -1 || columnAxis >= rank() ||
                rowAxis == columnAxis || fixed.length != rank())
            throw new IllegalArgumentException("Invalid slice axes");
        int base = 0;
        for (int i = 0; i < rank(); i++) {
            if (i == rowAxis || i == columnAxis) continue;
            if (fixed[i] < 0 || fixed[i] >= shape[i]) throw new IllegalArgumentException("Invalid slice coordinate");
            base += fixed[i] * strides[i];
        }
        int rows = shape[rowAxis], cols = columnAxis == -1 ? 1 : shape[columnAxis];
        if (rows > IrkutScientificWire.MAX_ROWS || (long)rows * cols > IrkutScientificWire.MAX_ELEMENTS)
            throw new IllegalArgumentException("Slice exceeds preview limits; choose different axes");
        var result = new double[rows][cols];
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++)
                result[r][c] = data[base + r * strides[rowAxis] + (columnAxis < 0 ? 0 : c * strides[columnAxis])];
        return result;
    }
}
