package org.irkut.idea.resolve;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class IrkutImportSyntaxTest {
    @Test
    public void recognizesCyrillicModuleNames() {
        assertEquals("игра.герои", IrkutImportSyntax.module("модуль игра.герои"));
        assertEquals("основа.Основа", IrkutImportSyntax.imported("подключить основа.Основа"));
        assertEquals("java.util.*", IrkutImportSyntax.imported("подключить java.util.*"));
    }

    @Test
    public void rejectsOtherStatements() {
        assertNull(IrkutImportSyntax.module("класс Игрок {}"));
        assertNull(IrkutImportSyntax.imported("пусть игрок = 42"));
    }
}
