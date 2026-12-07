package org.irkut.idea;

import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.psi.util.PsiTreeUtil;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.library.IrkutLibrary;
import org.irkut.idea.library.IrkutLibraryContext;
import org.irkut.idea.types.IrkutTypeSystem;
import org.irkut.idea.codeInsight.IrkutDocumentationProvider;
import org.irkut.idea.codeInsight.IrkutInlayHintsProvider;
import java.util.List;

public final class IrkutLibraryTest extends BasePlatformTestCase {
    public void testLibraryTypesWithoutSdkJar() {
        var file = myFixture.configureByText("library.irk", """
                подключить иркут.коллекции.*
                подключить иркут.текст.Текст
                пусть числа = [1, 2, 3]
                пусть элемент = числа.получить(0)
                пусть длина = Текст.длина("Иркут")
                пусть слова = Текст.разделить("а б", " ")
                """);
        for (var pair : List.of(List.of("элемент", "целое32"), List.of("длина", "целое32"), List.of("слова", "Список<строка>"))) {
            var declaration = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class).stream()
                    .filter(d -> pair.getFirst().equals(d.getName())).findFirst().orElseThrow();
            assertEquals(pair.getLast(), String.valueOf(IrkutTypeSystem.declarationType(declaration)));
            assertFalse(new IrkutInlayHintsProvider().getParameterHints(declaration).isEmpty());
        }
    }
    public void testCollectionCompletion() {
        myFixture.configureByText(IrkutFileType.INSTANCE, """
                подключить иркут.коллекции.*
                пусть числа = [1, 2, 3]
                числа.<caret>
                """);
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.containsAll(List.of("размер", "добавить", "получить")));
        assertFalse(names.toString(), names.contains("числа"));
    }
    public void testStaticCompletion() {
        myFixture.configureByText(IrkutFileType.INSTANCE, """
                подключить иркут.текст.Текст
                Текст.<caret>
                """);
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.containsAll(List.of("длина", "длина_utf16", "разделить")));
    }
    public void testLibraryDocumentation() {
        var file = myFixture.configureByText("doc.irk", """
                подключить иркут.текст.Текст
                пусть длина = Текст.длина("Иркут")
                """);
        int offset = file.getText().lastIndexOf("длина");
        var leaf = file.findElementAt(offset);
        assertNotNull(leaf);
        var doc = new IrkutDocumentationProvider().generateDoc(leaf, leaf);
        assertNotNull(doc);
        assertTrue(doc, doc.contains("длина(строка) целое32"));
    }
    public void testSpecializedLibrarySignatures() {
        var receiver = IrkutTypeSystem.parseType("Список<целое32>");
        assertTrue(IrkutLibrary.members(receiver, false).stream().anyMatch(m -> m.signature().equals("получить(целое32) целое32")));
    }
    public void testImportInsertionPosition() {
        String text = "модуль тест\nподключить иркут.текст.Текст\n\nпусть x = 1\n";
        assertEquals(text.indexOf("\n\n") + 1, IrkutLibraryContext.insertionOffset(text));
        assertFalse(IrkutLibraryContext.canImport("подключить Те", "подключить Те".length()));
        assertTrue(IrkutLibraryContext.canImport("пусть x = Те", "пусть x = Те".length()));
    }
    public void testAutoImportOffer() {
        myFixture.configureByText(IrkutFileType.INSTANCE, "пусть x = Тек<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        if (names == null) {
            assertTrue(myFixture.getEditor().getDocument().getText().contains("подключить иркут.текст.Текст"));
        } else {
            assertTrue(names.toString(), names.contains("Текст"));
        }
    }
}
