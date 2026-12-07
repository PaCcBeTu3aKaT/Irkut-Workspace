package org.irkut.idea;

import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiReference;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutSymbolResolver;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutFile;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

public final class IrkutPsiTest extends BasePlatformTestCase {
    public void testDeclarationsAndNestedBlocks() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                модуль игра
                класс Игрок {
                    свойство здоровье целое32 перем = 100
                    функция удар(урон целое32) {
                        если урон > 0 {
                            здоровье -= урон
                        }
                    }
                }
                пусть игрок = новый Игрок()
                """);
        assertTrue(file instanceof IrkutFile);
        Collection<IrkutDeclarationPsi> declarations = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class);
        Set<String> names = declarations.stream().map(IrkutDeclarationPsi::getDeclaredName).collect(Collectors.toSet());
        assertTrue(names.toString(), names.containsAll(Set.of("Игрок", "здоровье", "удар", "игрок")));
    }

    public void testInterfaceMembersDoNotMergeAcrossLines() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                интерфейс Счётчик {
                    функция значение() целое32
                    функция сбросить() ничего
                }
                """);
        Collection<IrkutDeclarationPsi> declarations = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class);
        Set<String> names = declarations.stream().map(IrkutDeclarationPsi::getDeclaredName).collect(Collectors.toSet());
        assertTrue(names.toString(), names.containsAll(Set.of("Счётчик", "значение", "сбросить")));
    }

    public void testParameterNodesAndReferences() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                функция сумма(а целое32, б целое32) целое32 {
                    вернуть а + б
                }
                пусть результат = сумма(10, 32)
                """);
        Collection<IrkutDeclarationPsi> declarations = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class);
        assertEquals(2, declarations.stream().filter(d -> d.getNode().getElementType() == IrkutElementTypes.PARAMETER).count());
        int use = file.getText().indexOf("а + б");
        PsiReference reference = file.findReferenceAt(use);
        assertNotNull(reference);
        assertEquals("а", ((IrkutDeclarationPsi) reference.resolve()).getName());
        int call = file.getText().lastIndexOf("сумма(");
        PsiReference callReference = file.findReferenceAt(call);
        assertNotNull(callReference);
        assertEquals("сумма", ((IrkutDeclarationPsi) callReference.resolve()).getName());
    }

    public void testMemberAndShadowedVariableResolution() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                класс Игрок {
                    свойство здоровье перем = 100
                    функция удар(урон целое32) { здоровье -= урон }
                }
                пусть игрок = новый Игрок()
                игрок.удар(5)
                """);
        int call = file.getText().lastIndexOf("удар(5)");
        assertNotNull(file.findReferenceAt(call));
        assertEquals("удар", ((IrkutDeclarationPsi) file.findReferenceAt(call).resolve()).getName());
        assertTrue(IrkutSymbolResolver.members(file, "игрок", call).containsKey("здоровье"));
        assertFalse(IrkutSymbolResolver.members(file, "игрок", call).containsKey("игрок"));
    }

    public void testParameterDoesNotLeakOutsideFunction() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                функция первая(счёт целое32) { вернуть счёт }
                функция вторая() { вернуть счёт }
                """);
        int second = file.getText().lastIndexOf("счёт");
        assertFalse(IrkutSymbolResolver.visible(file, second).containsKey("счёт"));
    }

    public void testVariableDoesNotConsumeNextLine() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                класс Игрок { свойство здоровье перем = 100 }
                пусть игрок = новый Игрок()
                игрок.здоровье
                вывести(игрок.здоровье)
                """);
        IrkutDeclarationPsi variable = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class).stream()
                .filter(it -> "игрок".equals(it.getName()))
                .findFirst().orElseThrow();
        assertEquals("пусть игрок = новый Игрок()", variable.getText().strip());
    }

    public void testExpressionBodyAndFollowingDeclaration() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                функция получить(в целое32) целое32 = в * 2
                пусть число = получить(3)
                вывести(число)
                """);
        var names = PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class).stream()
                .map(IrkutDeclarationPsi::getName).collect(Collectors.toSet());
        assertTrue(names.containsAll(Set.of("получить", "в", "число")));
        assertNotNull(file.findReferenceAt(file.getText().lastIndexOf("число")));
    }

    public void testIncompleteSourceIsStillParsed() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE,
                "класс Незавершённый {\n    функция тест(арг целое32) {\n        если истина {\n");
        assertTrue(file instanceof IrkutFile);
        assertFalse(PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class).isEmpty());
    }
}
