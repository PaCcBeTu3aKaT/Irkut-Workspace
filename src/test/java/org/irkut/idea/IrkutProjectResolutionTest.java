package org.irkut.idea;

import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiReference;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.irkut.idea.resolve.IrkutProjectSymbols;

public final class IrkutProjectResolutionTest extends BasePlatformTestCase {
    private PsiFile configureProjectFile(String relativePath, String text) {
        PsiFile file = myFixture.addFileToProject(relativePath, text);
        assertNotNull("Не создан файл: " + relativePath, file);
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        return myFixture.getFile();
    }

    public void testExplicitCrossModuleImport() {
        myFixture.addFileToProject("src/main/irk/существа/Герой.irk", """
                модуль игра.существа
                класс Герой {
                    функция действие() { вывести(42) }
                }
                """);
        PsiFile main = configureProjectFile("src/main/irk/main.irk", """
                модуль игра
                подключить игра.существа.Герой
                пусть герой = новый Герой()
                герой.действие()
                """);
        int classUse = main.getText().lastIndexOf("Герой()");
        PsiReference classRef = main.findReferenceAt(classUse);
        assertNotNull(classRef);
        assertTrue(classRef.resolve() instanceof IrkutDeclarationPsi);
        assertEquals("Герой", ((IrkutDeclarationPsi) classRef.resolve()).getName());
        int memberUse = main.getText().lastIndexOf("действие()");
        PsiReference memberRef = main.findReferenceAt(memberUse);
        assertNotNull(memberRef);
        assertTrue(memberRef.resolve() instanceof IrkutDeclarationPsi);
        assertEquals("действие", ((IrkutDeclarationPsi) memberRef.resolve()).getName());
    }

    public void testNoUnimportedCrossModuleSymbol() {
        myFixture.addFileToProject("src/main/irk/другое/Скрытый.irk", "модуль другое\nкласс Скрытый {}\n");
        PsiFile main = configureProjectFile("src/main/irk/main.irk", "модуль игра\nпусть x = новый Скрытый()\n");
        assertFalse(IrkutProjectSymbols.accessible(main).containsKey("Скрытый"));
    }

    public void testSameModuleCrossFileFunction() {
        myFixture.addFileToProject("src/main/irk/математика/Формулы.irk", "модуль математика\nфункция сумма(а целое32, б целое32) целое32 { вернуть а + б }\n");
        PsiFile main = configureProjectFile("src/main/irk/математика/main.irk", "модуль математика\nвывести(сумма(40, 2))\n");
        assertTrue(IrkutExtendedResolver.visible(main, main.getTextLength()).containsKey("сумма"));
    }

    public void testInheritedMembersFromImportedClass() {
        myFixture.addFileToProject("src/main/irk/основа/Основа.irk", "модуль основа\nкласс Основа {\n    функция удар() { }\n}\n");
        PsiFile main = configureProjectFile("src/main/irk/игра/Наследник.irk", """
                модуль игра
                подключить основа.Основа
                класс Наследник наследует Основа { }
                пусть н = новый Наследник()
                н.удар()
                """);
        int use = main.getText().lastIndexOf("удар()");
        assertTrue(IrkutExtendedResolver.members(main, "н", use).containsKey("удар"));
    }
}
