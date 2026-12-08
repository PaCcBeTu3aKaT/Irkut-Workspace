package org.irkut.idea.science;

import java.util.List;

final class IrkutScientificMatrixOperations {
    private static final String MATRIX = "иркут.математика.Матрица";
    private static final String ALGEBRA = "иркут.математика.ЛинейнаяАлгебра";
    private static final String M = "Lиркут/математика/Матрица;";
    private static final String A = "2 1\n1 3";
    private static final String B = "1 0\n0 2";
    private static final String RHS = "1 2";

    enum Operation {
        ADD(MATRIX, "сложить", "(" + M + ")" + M, true, List.of("A", "B"), List.of(A, B)),
        SUBTRACT(MATRIX, "вычесть", "(" + M + ")" + M, true, List.of("A", "B"), List.of(A, B)),
        MULTIPLY(MATRIX, "умножить", "(" + M + ")" + M, true, List.of("A", "B"), List.of(A, B)),
        SCALE(MATRIX, "умножить", "(D)" + M, true, List.of("A", "k"), List.of(A, "2")),
        TRANSPOSE(MATRIX, "транспонировать", "()" + M, true, List.of("A"), List.of("1 2 3\n4 5 6")),
        DETERMINANT(ALGEBRA, "определитель", "([[D)D", false, List.of("A"), List.of(A)),
        INVERSE(ALGEBRA, "обратная", "([[D)[[D", false, List.of("A"), List.of(A)),
        SOLVE(ALGEBRA, "решить", "([[D[D)[D", false, List.of("A", "b"), List.of(A, RHS)),
        LEAST_SQUARES(ALGEBRA, "решить_мнк_свд", "([[D[D)[D", false, List.of("A", "b"), List.of("1 0\n1 1\n1 2", "1 3 5")),
        SINGULAR_VALUES(ALGEBRA, "сингулярные_числа", "([[D)[D", false, List.of("A"), List.of(A)),
        EIGEN_REAL(ALGEBRA, "собственные_значения_вещественные", "([[D)[D", false, List.of("A"), List.of(A)),
        EIGEN_IMAG(ALGEBRA, "собственные_значения_мнимые", "([[D)[D", false, List.of("A"), List.of("0 -1\n1 0")),
        CHOLESKY(ALGEBRA, "холецкий", "([[D)[[D", false, List.of("A"), List.of(A)),
        PSEUDOINVERSE(ALGEBRA, "псевдообратная", "([[D)[[D", false, List.of("A"), List.of("1 2\n2 4\n3 6")),
        RANK(ALGEBRA, "ранг", "([[D)I", false, List.of("A"), List.of(A));

        final String owner, method, descriptor;
        final boolean instance;
        final List<String> labels, initial;

        Operation(String owner, String method, String descriptor, boolean instance, List<String> labels, List<String> initial) {
            this.owner = owner; this.method = method; this.descriptor = descriptor;
            this.instance = instance; this.labels = List.copyOf(labels); this.initial = List.copyOf(initial);
        }

        IrkutScientificTypedSdk.Function resolve(List<IrkutScientificTypedSdk.Function> functions) {
            return functions.stream().filter(f -> f.owner().equals(owner) && f.name().equals(method)
                    && f.descriptor().equals(descriptor) && f.instance() == instance).findFirst().orElse(null);
        }
    }

    private IrkutScientificMatrixOperations() {}
}
