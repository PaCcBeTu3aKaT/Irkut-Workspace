package org.irkut.idea.science;

import org.junit.Test;
import org.irkut.idea.sdk.IrkutSdkCatalog;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class IrkutScientificCatalogModelTest {
    @Test public void searchIncludesAliasesAndUnsupportedMethods() throws Exception {
        Path jar = Path.of("irkut-science-core.jar");
        String owner = "иркут.математика.Математика";
        var type = new IrkutSdkCatalog.Type(owner, "иркут.математика", "Математика", List.of(
                new IrkutSdkCatalog.Member("корень", "method", true, List.of(), "", "(D)D"),
                new IrkutSdkCatalog.Member("sqrt", "method", true, List.of(), "", "(D)D"),
                new IrkutSdkCatalog.Member("sqrt", "method", true, List.of(), "", "(DD)D"),
                new IrkutSdkCatalog.Member("object", "method", true, List.of(), "", "(D)Ljava/lang/Object;"),
                new IrkutSdkCatalog.Member("value", "method", false, List.of(), "", "()D")), jar, false);
        var catalog = new IrkutSdkCatalog.Catalog(List.of(jar), Map.of(owner, type), List.of());
        var aliases = IrkutScientificAliases.parse("Класс\tИсходное имя\tАльтернатива\tПараметры\nМатематика\tкорень\tsqrt\tdouble\n");
        var entries = IrkutScientificCatalogModel.build(catalog, aliases);
        assertEquals(4, entries.size());
        var all = IrkutScientificCatalogModel.Scope.ALL;
        assertEquals(2, IrkutScientificCatalogModel.search(entries, all, true, "sqrt").size());
        assertEquals(1, IrkutScientificCatalogModel.search(entries, all, true, "корень").size());
        assertEquals(1, IrkutScientificCatalogModel.search(entries, all, false, "object").size());
        assertTrue(IrkutScientificCatalogModel.search(entries, all, true, "object").isEmpty());
        assertTrue(IrkutScientificCatalogModel.search(entries, IrkutScientificCatalogModel.Scope.PHYSICS, false, "").isEmpty());
    }

    @Test public void parsesTypedArgumentsWithoutChangingValues() {
        assertArrayEquals(new double[]{1, -2, 3.5}, (double[]) IrkutScientificValues.parse(double[].class, "1, -2 3.5"), 0);
        var matrix = (double[][]) IrkutScientificValues.parse(double[][].class, "2,1\n1,3");
        assertArrayEquals(new double[]{1,3}, matrix[1], 0);
        assertEquals(Long.MAX_VALUE, IrkutScientificValues.parse(long.class, "9223372036854775807"));
        assertEquals(true, IrkutScientificValues.parse(boolean.class, "истина"));
        assertEquals(" a\n", IrkutScientificValues.parse(String.class, " a\n"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(double[][].class, "1 2\n3"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(boolean.class, "maybe"));
        assertThrows(IllegalArgumentException.class, () -> IrkutScientificValues.parse(int.class, "1.5"));
    }
}
