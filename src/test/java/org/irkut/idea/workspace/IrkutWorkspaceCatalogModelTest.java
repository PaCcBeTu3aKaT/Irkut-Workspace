package org.irkut.idea.workspace;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class IrkutWorkspaceCatalogModelTest {
    private static final Path JAR = Path.of("arbitrary.jar");
    private static final IrkutSdkCatalog.Member METHOD = new IrkutSdkCatalog.Member(
            "вычислить", "method", true, List.of(), "", "([D)D");
    private static final IrkutSdkCatalog.Type MATH = new IrkutSdkCatalog.Type(
            "иркут.вычисления.НовыйТип", "иркут.вычисления", "НовыйТип", List.of(METHOD), JAR, false);
    private static final IrkutSdkCatalog.Type COLOR = new IrkutSdkCatalog.Type(
            "иркут.цвета.Палитра", "иркут.цвета", "Палитра", List.of(), JAR, true);
    private static final IrkutSdkCatalog.Catalog CATALOG = new IrkutSdkCatalog.Catalog(
            List.of(JAR), Map.of(MATH.qualifiedName(), MATH, COLOR.qualifiedName(), COLOR), List.of());

    @Test public void searchByPackageTypeAndMember() {
        assertEquals(2, IrkutWorkspaceCatalogModel.search(CATALOG, "").size());
        assertEquals(List.of(COLOR), IrkutWorkspaceCatalogModel.search(CATALOG, "ЦВЕТА").getFirst().types());
        assertEquals(List.of(MATH), IrkutWorkspaceCatalogModel.search(CATALOG, "новыйтип вычислить").getFirst().types());
        assertTrue(IrkutWorkspaceCatalogModel.search(CATALOG, "несуществующий").isEmpty());
    }

    @Test public void decodesDescriptorsWithoutClassLoading() {
        assertEquals("static вычислить(double[]): double", IrkutWorkspaceCatalogModel.signature(MATH, METHOD));
        var member = new IrkutSdkCatalog.Member("<init>", "constructor", false, List.of(), "", "(Ljava/lang/String;[[I)V");
        assertEquals("НовыйТип(java.lang.String, int[][])", IrkutWorkspaceCatalogModel.signature(MATH, member));
        var field = new IrkutSdkCatalog.Member("размер", "field", false, List.of(), "", "J");
        assertEquals("размер: long", IrkutWorkspaceCatalogModel.signature(MATH, field));
    }

    @Test public void usesPublishedDisplayTypes() {
        var member = new IrkutSdkCatalog.Member("вычислить", "method", true,
                List.of("дробное64[]"), "дробное64", "([D)D");
        assertEquals("static вычислить(дробное64[]): дробное64", IrkutWorkspaceCatalogModel.signature(MATH, member));
    }

    @Test public void malformedDescriptorsDoNotBreakCatalog() {
        var member = new IrkutSdkCatalog.Member("метод", "method", false, List.of(), "", "broken");
        assertTrue(IrkutWorkspaceCatalogModel.signature(MATH, member).contains("broken"));
    }
}
