package org.irkut.idea;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiRecursiveElementWalkingVisitor;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.codeInsight.IrkutExplicitTypeIntention;
import org.irkut.idea.codeInsight.IrkutTextQuickFix;
import org.irkut.idea.diagnostics.IrkutLocalDiagnostics;
import java.util.ArrayList;
import java.util.List;

public final class IrkutLocalDiagnosticsTest extends BasePlatformTestCase {
    private List<IrkutLocalDiagnostics.Problem> problems(String text) {
        var file = myFixture.configureByText("diagnostics.irk", text);
        var result = new ArrayList<IrkutLocalDiagnostics.Problem>();
        file.accept(new PsiRecursiveElementWalkingVisitor() {
            @Override public void visitElement(PsiElement element) {
                result.addAll(IrkutLocalDiagnostics.inspect(element));
                super.visitElement(element);
            }
        });
        return result;
    }
    private long count(List<IrkutLocalDiagnostics.Problem> problems, String code) {
        return problems.stream().filter(p -> p.code().equals(code)).count();
    }
    public void testLiteralTypeAndAssignment() {
        var p = problems("пусть число целое32 = \"строка\"\nперем другое целое32 = 1\nдругое = ложь\n");
        assertEquals(2L, count(p, "IRK-IDE-TYPE"));
    }
    public void testContextualConversionsAreNotReported() {
        var p = problems("пусть б байт = 12\nпусть д дробное32 = 2.5\nпусть д2 дробное64 = 10\nпусть н строка? = пусто\n");
        assertEquals(0L, count(p, "IRK-IDE-TYPE"));
    }
    public void testKnownCallAndOverloads() {
        var p = problems("""
                функция подобрать(х целое32) целое32 = х
                функция подобрать(х строка) строка = х
                подобрать("текст")
                подобрать(10)
                подобрать(истина)
                подобрать()
                """);
        assertEquals(2L, count(p, "IRK-IDE-CALL"));
    }
    public void testUnknownTopLevelCall() {
        assertEquals(1L, count(problems("неизвестная(1)\n"), "IRK-IDE-SYMBOL"));
    }
    public void testUnknownVariable() {
        assertEquals(1L, count(problems("вывести(неизвестная)\n"), "IRK-IDE-SYMBOL"));
    }
    public void testUnknownMemberOfLocalClass() {
        var p = problems("""
                класс Узел { свойство имя строка пусть = "Иркут" }
                пусть узел = новый Узел()
                пусть есть = узел.имя
                пусть нет = узел.неизвестный
                """);
        assertEquals(1L, count(p, "IRK-IDE-MEMBER"));
    }
    public void testAnnotatorRegistration() {
        myFixture.configureByText("diagnostic.irk", "пусть число целое32 = \"строка\"\n");
        assertTrue(myFixture.doHighlighting().stream().anyMatch(h -> h.getDescription() != null
                && h.getDescription().contains(org.irkut.idea.ui.IrkutBundle.message("diag.type").strip())));
    }
    public void testNullableDirectCallFix() {
        String text = """
                класс Узел { свойство имя строка пусть = "Иркут" }
                функция найти() Узел? = пусто
                пусть а = найти().имя
                пусть б = найти()?.имя
                """;
        var p = problems(text);
        assertEquals(1L, count(p, "IRK-IDE-NULL"));
        var edit = p.stream().filter(x -> x.code().equals("IRK-IDE-NULL")).findFirst().orElseThrow().edit();
        var file = myFixture.getFile();
        new IrkutTextQuickFix(edit.label(), file.getText(), edit.start(), edit.end(), edit.replacement())
                .invoke(getProject(), myFixture.getEditor(), file);
        assertTrue(file.getText().contains("пусть а = найти()?.имя"));
    }
    public void testDuplicateImportFix() {
        var p = problems("подключить java.util.ArrayList\nподключить java.util.ArrayList\nпусть список = новый ArrayList()\n");
        assertEquals(1L, count(p, "IRK-IDE-IMPORT"));
        var edit = p.stream().filter(x -> x.code().equals("IRK-IDE-IMPORT")).findFirst().orElseThrow().edit();
        var file = myFixture.getFile();
        new IrkutTextQuickFix(edit.label(), file.getText(), edit.start(), edit.end(), edit.replacement())
                .invoke(getProject(), myFixture.getEditor(), file);
        assertEquals(1L, file.getText().lines().filter(x -> x.contains("подключить")).count());
    }
    public void testUnusedLocalOnly() {
        var p = problems("""
                пусть глобальная = 1
                функция проба() {
                    пусть лишняя = 2
                    пусть нужная = 3
                    вывести(нужная)
                }
                """);
        assertEquals(1L, count(p, "IRK-IDE-UNUSED"));
    }
    public void testExplicitTypeIntention() {
        var file = myFixture.configureByText("explicit.irk", "пусть чис<caret>ло = 42\n");
        var intention = new IrkutExplicitTypeIntention();
        assertTrue(intention.isAvailable(getProject(), myFixture.getEditor(), file));
        intention.invoke(getProject(), myFixture.getEditor(), file);
        assertEquals("пусть число целое32 = 42\n", file.getText());
    }
    public void testStaleQuickFixCannotEdit() {
        var file = myFixture.configureByText("stale.irk", "пусть число = 1\n");
        var fix = new IrkutTextQuickFix("Изменить", "другой текст", 0, 1, "");
        assertFalse(fix.isAvailable(getProject(), myFixture.getEditor(), file));
        fix.invoke(getProject(), myFixture.getEditor(), file);
        assertEquals("пусть число = 1\n", file.getText());
    }
}
