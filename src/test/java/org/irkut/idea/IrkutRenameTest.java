package org.irkut.idea;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiReference;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.rename.IrkutNamesValidator;

public final class IrkutRenameTest extends BasePlatformTestCase {
    public void testIdentifierValidation() {
        assertTrue(IrkutNamesValidator.isValidIdentifier("счётчик_2"));
        assertTrue(IrkutNamesValidator.isValidIdentifier("Player"));
        assertFalse(IrkutNamesValidator.isValidIdentifier("2игрок"));
        assertFalse(IrkutNamesValidator.isValidIdentifier("если"));
        assertFalse(IrkutNamesValidator.isValidIdentifier("вывести"));
        assertFalse(IrkutNamesValidator.isValidIdentifier("имя с пробелом"));
    }

    public void testDeclarationAndReferenceReplacement() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                функция сумма(а целое32, б целое32) целое32 {
                    вернуть а + б
                }
                вывести(сумма(1, 2))
                """);
        IrkutDeclarationPsi declaration = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class)
                .stream().filter(node -> "сумма".equals(node.getName())).findFirst().orElseThrow();
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            declaration.setName("сумматор");
        });
        assertTrue(file.getText().contains("функция сумматор("));
        assertTrue(file.getText().contains("вывести(сумма("));
        int call = file.getText().lastIndexOf("сумма(");
        PsiReference reference = file.findReferenceAt(call);
        assertNotNull(reference);
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            reference.handleElementRename("сумматор");
        });
        assertTrue(file.getText().contains("вывести(сумматор("));
    }
}
