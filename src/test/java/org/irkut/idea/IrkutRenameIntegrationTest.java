package org.irkut.idea;

import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.psi.IrkutDeclarationPsi;

public final class IrkutRenameIntegrationTest extends BasePlatformTestCase {
    public void testRenameUpdatesFunctionCalls() {
        PsiFile file = myFixture.configureByText("rename.irk", """
                функция вычислить(а целое32) целое32 { вернуть а + 1 }
                вывести(вычислить(1))
                вывести(вычислить(2))
                """);
        IrkutDeclarationPsi target = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class)
                .stream().filter(d -> "вычислить".equals(d.getName())).findFirst().orElseThrow();
        myFixture.renameElement(target, "рассчитать");
        assertTrue(file.getText().contains("функция рассчитать("));
        assertTrue(file.getText().contains("рассчитать(1)"));
        assertTrue(file.getText().contains("рассчитать(2)"));
        assertFalse(file.getText().contains("вычислить"));
    }

    public void testRenameDoesNotChangeShadowedLocal() {
        PsiFile file = myFixture.configureByText("scope.irk", """
                пусть число = 10
                функция проба() {
                    пусть число = 20
                    вывести(число)
                }
                вывести(число)
                """);
        IrkutDeclarationPsi global = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class)
                .stream().filter(d -> "число".equals(d.getName()) && d.getParent() == file).findFirst().orElseThrow();
        myFixture.renameElement(global, "итог");
        assertTrue(file.getText().contains("пусть итог = 10"));
        assertTrue(file.getText().contains("пусть число = 20"));
        assertTrue(file.getText().contains("вывести(число)"));
        assertTrue(file.getText().contains("вывести(итог)"));
    }
}
