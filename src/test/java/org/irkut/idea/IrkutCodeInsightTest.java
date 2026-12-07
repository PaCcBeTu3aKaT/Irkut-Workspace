package org.irkut.idea;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.codeInsight.IrkutCallContext;
import org.irkut.idea.codeInsight.IrkutDocumentationProvider;
import org.irkut.idea.codeInsight.IrkutInlayHintsProvider;
import org.irkut.idea.codeInsight.IrkutSignatures;
import org.irkut.idea.psi.IrkutCompositePsi;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutExtendedResolver;

import java.util.List;

public final class IrkutCodeInsightTest extends BasePlatformTestCase {
    public void testNestedCallParameterPositionIgnoresCommaInsideStringAndList() {
        PsiFile file = myFixture.configureByText("call.irk", """
                функция сумма(а целое32, б целое32, в строка) целое32 { вернуть а + б }
                вывести(сумма(1, [2, 3], "x,y"))
                """);
        int position = file.getText().indexOf("\"x,y\"") + 3;
        IrkutCallContext call = IrkutCallContext.at(file, position);
        assertNotNull(call);
        assertEquals("сумма", call.name());
        assertEquals(2, call.parameterIndex());
    }

    public void testOverloadsUseArgumentCountForResolution() {
        PsiFile file = myFixture.configureByText("functions.irk", """
                функция поиск(а целое32) целое32 { вернуть а }
                функция поиск(а целое32, б целое32) целое32 { вернуть а + б }
                вывести(поиск(1, 2))
                """);
        int use = file.getText().lastIndexOf("поиск(");
        PsiElement target = IrkutExtendedResolver.resolve(file, "поиск", use);
        assertTrue(target instanceof IrkutDeclarationPsi);
        assertEquals(2, IrkutSignatures.parameters(target).size());
        assertEquals(2, IrkutExtendedResolver.overloads(file, "поиск", use).size());
    }

    public void testQuickDocumentationForFunction() {
        PsiFile file = myFixture.configureByText("help.irk", """
                модуль тест
                функция привет(имя строка) строка { вернуть имя }
                """);
        IrkutDeclarationPsi function = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class)
                .stream().filter(d -> "привет".equals(d.getName())).findFirst().orElseThrow();
        String doc = new IrkutDocumentationProvider().generateDoc(function, function);
        assertNotNull(doc);
        assertTrue(doc.contains("привет"));
        assertTrue(doc.contains("тест"));
    }

    public void testInlayTypeAndParameterNames() {
        PsiFile file = myFixture.configureByText("hints.irk", """
                функция сложить(а целое32, б целое32) целое32 { вернуть а + б }
                пусть результат = 123
                вывести(сложить(1, 2))
                """);
        IrkutInlayHintsProvider provider = new IrkutInlayHintsProvider();
        IrkutDeclarationPsi result = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class)
                .stream().filter(d -> "результат".equals(d.getName())).findFirst().orElseThrow();
        assertFalse(provider.getParameterHints(result).isEmpty());
        boolean hasHints = false;
        for (IrkutCompositePsi composite : PsiTreeUtil.findChildrenOfType(file, IrkutCompositePsi.class)) {
            if (composite.getNode().getElementType() == IrkutElementTypes.GROUP
                    && composite.getText().startsWith("(1, 2)")) {
                assertEquals(2, provider.getParameterHints(composite).size());
                hasHints = true;
            }
        }
        assertTrue(hasHints);
    }
}
