package org.irkut.idea.workspace;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.library.IrkutLibraryContext;

public final class IrkutWorkspaceImportTest extends BasePlatformTestCase {
    public void testInsertImportOnceAfterModule() {
        var file = myFixture.configureByText("demo.irk", "модуль пример\nвывести(1)\n");
        var doc = myFixture.getEditor().getDocument();
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            assertTrue(IrkutLibraryContext.insertImport(file, doc, "иркут.цвета.Палитра"));
            assertFalse(IrkutLibraryContext.insertImport(file, doc, "иркут.цвета.Палитра"));
        });
        assertEquals("модуль пример\nподключить иркут.цвета.Палитра\nвывести(1)\n", doc.getText());
    }

    public void testModuleClassAndDetailedOutcomes() {
        var file = myFixture.configureByText("Карта.irk", "модуль мир\n\nкласс Карта {\n}\n");
        var doc = myFixture.getEditor().getDocument();
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            assertEquals(IrkutLibraryContext.ImportResult.INSERTED,
                    IrkutLibraryContext.insertImportDetailed(file, doc, "иркут.время.Длительность"));
            assertEquals(IrkutLibraryContext.ImportResult.ALREADY_IMPORTED,
                    IrkutLibraryContext.insertImportDetailed(file, doc, "иркут.время.Длительность"));
            assertEquals(IrkutLibraryContext.ImportResult.CONFLICT,
                    IrkutLibraryContext.insertImportDetailed(file, doc, "иной.Длительность"));
        });
        assertEquals("модуль мир\nподключить иркут.время.Длительность\n\nкласс Карта {\n}\n", doc.getText());
    }

    public void testWildcardAndConflictingExplicitImport() {
        var file = myFixture.configureByText("demo.irk", "подключить иркут.цвета.*\nподключить иной.Тип\n");
        var doc = myFixture.getEditor().getDocument();
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            assertFalse(IrkutLibraryContext.insertImport(file, doc, "иркут.цвета.Палитра"));
            assertFalse(IrkutLibraryContext.insertImport(file, doc, "иркут.новое.Тип"));
        });
        assertEquals("подключить иркут.цвета.*\nподключить иной.Тип\n", doc.getText());
    }
}
