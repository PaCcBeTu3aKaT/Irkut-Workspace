package org.irkut.idea.diagnostics;

import org.junit.Test;

import static org.junit.Assert.*;

public final class IrkutDiagnosticsJsonTest {
    @Test
    public void readsActualCompilerProtocol() {
        String json = """
                {"schema_version":1,"compiler_version":"0.1.0-dev.19-fix.9","success":false,
                 "diagnostics":[{"code":"ИРК-ИМЯ-0001","severity":"error",
                 "message":"Неизвестное имя: НетТакогоИмени","file":"C:\\\\Temp\\\\пример.irk",
                 "range":{"start_byte":15,"end_byte":43,"start_line":1,"start_column":9,
                 "end_line":1,"end_column":23},"related":[],"notes":[],"fixes":[]}]}
                """;
        IrkutDiagnosticsJson.Result result = IrkutDiagnosticsJson.parse(json);
        assertFalse(result.success());
        assertEquals(1, result.problems().size());
        assertEquals("ИРК-ИМЯ-0001", result.problems().get(0).code());
        assertEquals("Неизвестное имя: НетТакогоИмени", result.problems().get(0).message());
        assertEquals("C:\\Temp\\пример.irk", result.problems().get(0).file());
        assertEquals(15, result.problems().get(0).startByte());
        assertEquals(43, result.problems().get(0).endByte());
    }

    @Test
    public void supportsEscapesAndSuccessfulCheck() {
        String json = "{\"schema_version\":1,\"success\":true,\"diagnostics\":[]}";
        assertTrue(IrkutDiagnosticsJson.parse(json).success());
        String escaped = "{\"schema_version\":1,\"success\":false,\"diagnostics\":[{\"code\":\"A\",\"severity\":\"error\",\"message\":\"\\u0418\\n\",\"file\":\"x.irk\",\"range\":{\"start_byte\":0,\"end_byte\":1}}]}";
        assertEquals("И\n", IrkutDiagnosticsJson.parse(escaped).problems().get(0).message());
    }

    @Test
    public void rejectsMalformedOrUnsupportedResponses() {
        for (String json : new String[]{"", "[]", "{}", "{\"schema_version\":2,\"success\":true,\"diagnostics\":[]}",
                "{\"schema_version\":1,\"success\":true,\"diagnostics\":[{}]}",
                "{\"schema_version\":1,\"success\":false,\"diagnostics\":[{\"code\":\"A\",\"severity\":\"error\",\"message\":\"bad\",\"file\":\"x.irk\",\"range\":{\"start_byte\":6,\"end_byte\":1}}]}",
                "{\"schema_version\":1,\"success\":true,\"diagnostics\":[]} extra"}) {
            try {
                IrkutDiagnosticsJson.parse(json);
                fail("Should reject: " + json);
            } catch (IllegalArgumentException expected) {
                assertNotNull(expected.getMessage());
            }
        }
    }
}
