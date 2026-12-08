package org.irkut.idea.science;

import org.junit.Test;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import static org.junit.Assert.*;

public class IrkutScientificAliasesTest {
    private static final Path JAR = Path.of("science.jar");
    private static final String OWNER = "иркут.математика.Математика";
    private static final String HEADER = "Класс\tИсходное имя\tАльтернатива\tПараметры\n";

    private static IrkutScientificTypedSdk.Function fn(String owner, String name, String descriptor) {
        return new IrkutScientificTypedSdk.Function(owner, name, descriptor, JAR);
    }

    @Test public void mergesDocumentedOverloadOnlyAndPrefersRussian() throws Exception {
        var a = fn(OWNER, "корень", "(D)D");
        var b = fn(OWNER, "sqrt", "(D)D");
        var c = fn(OWNER, "sqrt", "(DD)D");
        var d = fn(OWNER, "cos", "(D)D");
        var aliases = IrkutScientificAliases.parse(HEADER + "Математика\tsqrt\tкорень\tdouble\n");
        var entries = IrkutScientificAliases.group(List.of(a,b,c,d), aliases);
        assertEquals(3, entries.size());
        var merged = entries.stream().filter(e -> e.names().size() == 2).findFirst().orElseThrow();
        assertEquals(a, merged.function());
        assertEquals(List.of("корень", "sqrt"), merged.names());
    }

    @Test public void handlesArraysAndEmptyParameterLists() throws Exception {
        var a = fn(OWNER, "матрица", "([[D)[[D");
        var b = fn(OWNER, "matrix", "([[D)[[D");
        var c = fn(OWNER, "число", "()I");
        var d = fn(OWNER, "number", "()I");
        var entries = IrkutScientificAliases.group(List.of(a,b,c,d),
                IrkutScientificAliases.parse(HEADER + "Математика\tматрица\tmatrix\tdouble[][]\nМатематика\tчисло\tnumber\t\n"));
        assertEquals(2, entries.size());
        assertTrue(entries.stream().allMatch(e -> e.names().size() == 2));
    }

    @Test public void rejectsAmbiguousOwnerOrMismatchedReturnAndDoesNotGuess() throws Exception {
        var a = fn(OWNER, "корень", "(D)D");
        var b = fn(OWNER, "sqrt", "(D)I");
        var alias = IrkutScientificAliases.parse(HEADER + "Математика\tкорень\tsqrt\tdouble\n");
        assertEquals(2, IrkutScientificAliases.group(List.of(a,b), alias).size());
        var c = fn(OWNER, "sqrt", "(D)D");
        var other = fn("иркут.физика.Математика", "sqrt", "(D)D");
        assertEquals(3, IrkutScientificAliases.group(List.of(a,c,other), alias).size());
        assertEquals(2, IrkutScientificAliases.group(List.of(a,c), List.of()).size());
        assertThrows(java.io.IOException.class, () -> IrkutScientificAliases.parse("invalid"));
    }
}
