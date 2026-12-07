package org.irkut.idea.format;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiFile;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;

public final class IrkutFormattingTest extends BasePlatformTestCase {
    public void testFormatWhitespaceWithoutChangingProgram() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                класс Игрок{функция получить_урон(урон целое32){пусть результат=урон+1
                вывести(результат)}}
                """);
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            CodeStyleManager.getInstance(getProject()).reformat(file);
        });
        String formatted = file.getText();
        assertTrue(formatted, formatted.contains("класс Игрок"));
        assertTrue(formatted, formatted.contains("функция получить_урон"));
        assertTrue(formatted, formatted.contains("результат"));
        assertTrue(formatted, formatted.contains("вывести(результат)"));
    }

    public void testRangeOperatorAndCommentsRemainIntact() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                # пример диапазона
                пусть диапазон=1..5
                вывести("Иркут")
                """);
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            CodeStyleManager.getInstance(getProject()).reformat(file);
        });
        assertTrue(file.getText(), file.getText().contains("1..5"));
        assertTrue(file.getText(), file.getText().contains("# пример диапазона"));
        assertTrue(file.getText(), file.getText().contains("\"Иркут\""));
    }
}
