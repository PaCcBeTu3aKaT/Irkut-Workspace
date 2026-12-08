package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class IrkutScientificSdkTest {
    @Test public void onlySupportedPublicCatalogSignaturesAreOffered() {
        var path = Path.of("sdk.jar");
        var one = new IrkutSdkCatalog.Member("sin", "method", true, List.of(), "", "(D)D");
        var two = new IrkutSdkCatalog.Member("pow", "method", true, List.of(), "", "(DD)D");
        var bad = new IrkutSdkCatalog.Member("other", "method", false, List.of(), "", "(D)D");
        var array = new IrkutSdkCatalog.Member("array", "method", true, List.of(), "", "([D)D");
        var type = new IrkutSdkCatalog.Type("иркут.мат.Мат", "иркут.мат", "Мат", List.of(one, two, bad, array), path, true);
        var catalog = new IrkutSdkCatalog.Catalog(List.of(path), Map.of(type.qualifiedName(), type), List.of());
        var result = IrkutScientificSdk.functions(catalog);
        assertEquals(2, result.size());
        assertEquals("pow", result.get(0).name());
        assertEquals(2, result.get(0).arity());
        assertEquals("sin", result.get(1).name());
        assertTrue(IrkutScientificSdk.functions(IrkutSdkCatalog.empty()).isEmpty());
    }

    @Test public void protocolRequiresExactlyOneNumericResult() throws Exception {
        assertEquals(2.5, IrkutScientificSdk.decode("log\nIRKUT_SCIENCE_RESULT=2.5\n"), 0);
        assertTrue(Double.isNaN(IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=NaN")));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("empty"));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=oops"));
        assertThrows(java.io.IOException.class, () -> IrkutScientificSdk.decode("IRKUT_SCIENCE_RESULT=1\nIRKUT_SCIENCE_RESULT=2"));
    }
}
