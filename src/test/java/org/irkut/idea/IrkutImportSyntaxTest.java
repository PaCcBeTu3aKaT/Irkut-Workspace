package org.irkut.idea;

import org.irkut.idea.resolve.IrkutImportSyntax;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class IrkutImportSyntaxTest {
    @Test
    public void modules() {
        assertEquals("игра.существа", IrkutImportSyntax.module("модуль игра.существа"));
        assertEquals("логистика", IrkutImportSyntax.module("  модуль логистика"));
        assertNull(IrkutImportSyntax.module("подключить игра.Склад"));
    }

    @Test
    public void imports() {
        assertEquals("игра.существа.Герой", IrkutImportSyntax.imported("подключить игра.существа.Герой"));
        assertEquals("java.util.ArrayList", IrkutImportSyntax.imported("подключить java.util.ArrayList"));
        assertEquals("иркут.коллекции.*", IrkutImportSyntax.imported("подключить иркут.коллекции.*"));
        assertNull(IrkutImportSyntax.imported("модуль игра"));
    }
}
