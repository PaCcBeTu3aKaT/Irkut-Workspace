package org.irkut.idea;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.irkut.idea.resolve.IrkutScopeTable;
import org.irkut.idea.codeInsight.IrkutSignatures;

public final class IrkutSemanticScopeTest extends BasePlatformTestCase {
    public void testNestedScopeAndDeclarationOrder() {
        PsiFile file = myFixture.configureByText("scope.irk", """
                функция проба() {
                    пусть число = 1
                    вывести(число)
                    если (истина) {
                        пусть число = 2
                        вывести(число)
                    }
                    вывести(число)
                }
                """);
        String text = file.getText();
        int first = text.indexOf("вывести(число)") + "вывести(".length();
        int second = text.indexOf("вывести(число)", first) + "вывести(".length();
        int third = text.lastIndexOf("вывести(число)") + "вывести(".length();
        var outer = IrkutExtendedResolver.resolve(file, "число", first);
        var inner = IrkutExtendedResolver.resolve(file, "число", second);
        assertNotNull(outer);
        assertNotNull(inner);
        assertNotSame(outer, inner);
        assertSame(outer, IrkutExtendedResolver.resolve(file, "число", third));
        assertTrue(inner.getText().contains("= 2"));
    }

    public void testMethodLocalsAreNotMembers() {
        PsiFile file = myFixture.configureByText("members.irk", """
                класс Герой {
                    свойство здоровье перем = 100
                    функция удар(урон целое32) {
                        пусть временная = урон
                    }
                }
                пусть герой = новый Герой()
                герой.удар(1)
                """);
        var members = IrkutExtendedResolver.members(file, "герой", file.getText().lastIndexOf("удар"));
        assertTrue(members.containsKey("здоровье"));
        assertTrue(members.containsKey("удар"));
        assertFalse(members.containsKey("временная"));
        assertFalse(members.containsKey("урон"));
    }

    public void testScopeTableRefreshesAfterDocumentEdit() {
        PsiFile file = myFixture.configureByText("edit.irk", "пусть старое = 1\nвывести(старое)\n");
        var before = IrkutScopeTable.of(file);
        assertFalse(before.lookup("старое", file.getTextLength()).isEmpty());
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            myFixture.getEditor().getDocument().setText("пусть новое = 1\nвывести(новое)\n");
            PsiDocumentManager.getInstance(getProject()).commitAllDocuments();
        });
        var after = IrkutScopeTable.of(file);
        assertNotSame(before, after);
        assertTrue(after.lookup("старое", file.getTextLength()).isEmpty());
        assertFalse(after.lookup("новое", file.getTextLength()).isEmpty());
    }

    public void testOverloadsInDifferentFilesOfSameModule() {
        myFixture.addFileToProject("one.irk", "модуль тест\nфункция сумма(а целое32) целое32 { вернуть а }\n");
        myFixture.addFileToProject("two.irk", "модуль тест\nфункция сумма(а целое32, б целое32) целое32 { вернуть а + б }\n");
        PsiFile file = myFixture.configureByText("main.irk", "модуль тест\nвывести(сумма(1))\nвывести(сумма(1,2))\n");
        int first = file.getText().indexOf("сумма(");
        int second = file.getText().lastIndexOf("сумма(");
        assertEquals(2, IrkutExtendedResolver.overloads(file, "сумма", first).size());
        var one = IrkutExtendedResolver.resolve(file, "сумма", first);
        var two = IrkutExtendedResolver.resolve(file, "сумма", second);
        assertNotNull(one);
        assertNotNull(two);
        assertEquals(1, IrkutSignatures.parameters(one).size());
        assertEquals(2, IrkutSignatures.parameters(two).size());
    }

    public void testOverloadsInCurrentAndOtherFile() {
        myFixture.addFileToProject("one.irk", "модуль тест\nфункция сумма(а целое32) целое32 { вернуть а }\n");
        PsiFile file = myFixture.configureByText("main.irk", """
                модуль тест
                функция сумма(а целое32, б целое32) целое32 { вернуть а + б }
                вывести(сумма(1))
                """);
        var resolved = IrkutExtendedResolver.resolve(file, "сумма", file.getText().lastIndexOf("сумма("));
        assertTrue(resolved instanceof IrkutDeclarationPsi);
        assertEquals("one.irk", resolved.getContainingFile().getName());
    }
    public void testStandaloneExamplesDoNotMergeLocalOverloads() {
        myFixture.addFileToProject("other.irk", "функция сумма(а целое32) целое32 { вернуть а }\n");
        PsiFile file = myFixture.configureByText("main.irk", """
                функция сумма(а целое32) целое32 { вернуть а + 1 }
                вывести(сумма(1))
                """);
        var resolved = IrkutExtendedResolver.resolve(file, "сумма", file.getText().lastIndexOf("сумма("));
        assertNotNull(resolved);
        assertEquals(file, resolved.getContainingFile());
    }

    public void testManifestRootsAreIsolated() {
        myFixture.addFileToProject("other/irk.toml", "[project]\nname = \"other\"\n");
        myFixture.addFileToProject("other/other.irk", "модуль тест\nкласс Чужой {}\n");
        myFixture.addFileToProject("current/irk.toml", "[project]\nname = \"current\"\n");
        PsiFile file = myFixture.addFileToProject("current/main.irk", "модуль тест\nвывести(1)\n");
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        assertFalse(IrkutExtendedResolver.visible(myFixture.getFile(), 0).containsKey("Чужой"));
    }
    public void testFileVariableUnavailableInsideFunction() {
        PsiFile file = myFixture.configureByText("filevars.irk", """
                пусть число = 1
                функция проба() { вывести(число) }
                """);
        int use = file.getText().lastIndexOf("число");
        assertNull(IrkutExtendedResolver.resolve(file, "число", use));
        assertFalse(IrkutExtendedResolver.visible(file, use).containsKey("число"));
    }

    public void testInitializerResolvesOuterVariable() {
        PsiFile file = myFixture.configureByText("initializer.irk", """
                функция проба() {
                    пусть число = 1
                    если (истина) {
                        пусть число = число + 1
                        вывести(число)
                    }
                }
                """);
        int initializer = file.getText().indexOf("число + 1");
        var outer = IrkutExtendedResolver.resolve(file, "число", initializer);
        var inner = IrkutExtendedResolver.resolve(file, "число", file.getText().lastIndexOf("число"));
        assertNotNull(outer);
        assertNotNull(inner);
        assertNotSame(outer, inner);
        assertTrue(outer.getText().contains("= 1"));
        assertTrue(inner.getText().contains("= число + 1"));
    }

    public void testTopLevelScopeStopsAtContainingFile() {
        PsiFile source = myFixture.addFileToProject("nested/deep/main.irk", """
                пусть число = 1
                вывести(число)
                функция проба() { вывести(число) }
                """);
        myFixture.configureFromExistingVirtualFile(source.getVirtualFile());
        PsiFile file = myFixture.getFile();
        String text = file.getText();
        int declaration = text.indexOf("число");
        int topLevel = text.indexOf("вывести(число)") + "вывести(".length();
        int function = text.lastIndexOf("число");
        assertNotNull(file.getContainingDirectory());
        var table = IrkutScopeTable.of(file);
        assertTrue(table.lookup("число", declaration).isEmpty());
        var visible = table.lookup("число", topLevel);
        assertEquals(1, visible.size());
        assertSame(visible.getFirst(), table.visibleGroups(topLevel).get("число").getFirst());
        assertSame(visible.getFirst(), IrkutExtendedResolver.resolve(file, "число", topLevel));
        assertTrue(table.lookup("число", function).isEmpty());
        assertFalse(table.visibleGroups(function).containsKey("число"));
        assertNull(table.enclosingClass(topLevel));
    }

}
