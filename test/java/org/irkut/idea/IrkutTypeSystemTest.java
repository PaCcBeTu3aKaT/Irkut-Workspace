package org.irkut.idea;

import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.codeInsight.IrkutInlayHintsProvider;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.irkut.idea.types.IrkutTypeSystem;

import java.util.List;

public final class IrkutTypeSystemTest extends BasePlatformTestCase {
    private static final String NODE = """
            класс Узел {
                свойство имя строка пусть = "Иркут"
                функция далее() Узел = новый Узел()
            }
            """;
    private static final String BOX = """
            класс Коробка<T> {
                свойство значение T пусть
                создать(значение T) { это.значение = значение }
                функция получить() T = значение
            }
            """;

    private IrkutDeclarationPsi declaration(PsiFile file, String name) {
        return PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class).stream()
                .filter(d -> name.equals(d.getName())).findFirst().orElseThrow();
    }

    private void type(PsiFile file, String name, String expected) {
        var d = declaration(file, name);
        var actual = IrkutTypeSystem.declarationType(d);
        assertNotNull("Не выведен тип " + name, actual);
        assertEquals(name, expected, actual.toString());
    }

    public void testArithmeticAndAliasHints() {
        PsiFile file = myFixture.configureByText("types.irk", """
                пусть число = 1 + 2 * 3
                пусть частное = число / 2
                пусть сравнение = число > 0
                пусть копия = частное
                пусть скорость дробное32 = 2.5
                пусть дробь = скорость / скорость
                """);
        type(file, "число", "целое32");
        type(file, "частное", "дробное64");
        type(file, "сравнение", "логическое");
        type(file, "копия", "дробное64");
        type(file, "дробь", "дробное32");
        assertFalse(new IrkutInlayHintsProvider().getParameterHints(declaration(file, "частное")).isEmpty());
        assertTrue(new IrkutInlayHintsProvider().getParameterHints(declaration(file, "скорость")).isEmpty());
    }

    public void testTypedFunctionAndChainNavigation() {
        PsiFile file = myFixture.configureByText("chain.irk", NODE + """
                функция сделать() Узел = новый Узел()
                пусть итог = сделать().далее().имя
                """);
        type(file, "итог", "строка");
        int offset = file.getText().lastIndexOf("имя");
        assertEquals(declaration(file, "имя"), IrkutExtendedResolver.resolve(file, "имя", offset));
        assertNotNull(file.findReferenceAt(offset));
        assertEquals(declaration(file, "имя"), file.findReferenceAt(offset).resolve());
    }

    public void testCompletionAfterCallChain() {
        myFixture.configureByText(IrkutFileType.INSTANCE, NODE + """
                пусть узел = новый Узел()
                узел.далее().<caret>
                """);
        myFixture.completeBasic();
        List<String> names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.containsAll(List.of("имя", "далее")));
    }

    public void testNullableSafeAccessAndFallback() {
        PsiFile file = myFixture.configureByText("nullable.irk", NODE + """
                функция найти() Узел? = пусто
                пусть возможно = найти()?.имя
                пусть точно = найти()?.имя ?? "нет"
                пусть узел = новый Узел()
                пусть безопасно = узел?.имя
                """);
        type(file, "возможно", "строка?");
        type(file, "точно", "строка");
        type(file, "безопасно", "строка?");
    }

    public void testGenericClassAndFunction() {
        PsiFile file = myFixture.configureByText("generic.irk", NODE + BOX + """
                функция тождество<T>(значение T) T = значение
                пусть узел = новый Узел()
                пусть коробка = новый Коробка<Узел>(узел)
                пусть содержимое = коробка.получить()
                пусть копия = тождество(узел)
                пусть итог = коробка.получить().далее().имя
                """);
        type(file, "коробка", "Коробка<Узел>");
        type(file, "содержимое", "Узел");
        type(file, "копия", "Узел");
        type(file, "итог", "строка");
    }

    public void testNestedListsAndDictionary() {
        PsiFile file = myFixture.configureByText("collections.irk", """
                подключить иркут.коллекции.*
                пусть сетка = [[1, 2], [3, 4]]
                пусть элемент = сетка[0][1]
                пусть реестр = новый Словарь<строка, Список<целое32>>()
                пусть найдено = реестр.найти("а")
                пусть запас = найдено ?? новый Список<целое32>()
                пусть результат = запас.получить(0)
                """);
        type(file, "сетка", "Список<Список<целое32>>");
        type(file, "элемент", "целое32");
        type(file, "найдено", "Список<целое32>?");
        type(file, "запас", "Список<целое32>");
        type(file, "результат", "целое32");
    }

    public void testOverloadsByExactArgumentTypes() {
        PsiFile file = myFixture.configureByText("overloads.irk", """
                функция подобрать(х целое32) целое32 = х
                функция подобрать(х строка) строка = х
                пусть первое = подобрать(1 + 2)
                пусть второе = подобрать("текст")
                """);
        type(file, "первое", "целое32");
        type(file, "второе", "строка");
        int offset = file.getText().lastIndexOf("подобрать(");
        assertEquals(2, IrkutExtendedResolver.overloads(file, "подобрать", offset).size());
        var target = IrkutExtendedResolver.resolve(file, "подобрать", offset);
        assertNotNull(target);
        assertTrue(target.getText().contains("х строка"));
        var reference = file.findReferenceAt(offset + 2);
        assertNotNull(reference);
        assertEquals(target, reference.resolve());
        assertTrue(reference instanceof com.intellij.psi.PsiPolyVariantReference);
        assertEquals(1, ((com.intellij.psi.PsiPolyVariantReference) reference).multiResolve(false).length);
    }

    public void testUnknownArgumentDoesNotInventOverload() {
        PsiFile file = myFixture.configureByText("unknown.irk", """
                функция подобрать(х целое32) целое32 = х
                функция подобрать(х строка) строка = х
                пусть итог = подобрать(неизвестно)
                """);
        int offset = file.getText().lastIndexOf("подобрать(");
        assertEquals(2, IrkutExtendedResolver.candidates(file, "подобрать", offset).size());
        assertNull(IrkutExtendedResolver.resolve(file, "подобрать", offset));
        assertNull(IrkutTypeSystem.declarationType(declaration(file, "итог")));
    }

    public void testUnsupportedExpressionAndCyclicProperties() {
        PsiFile file = myFixture.configureByText("unknown.irk", """
                класс Цикл {
                    свойство первое пусть = второе
                    свойство второе пусть = первое
                }
                пусть неизвестно = отсутствует + 1
                """);
        assertNull(IrkutTypeSystem.declarationType(declaration(file, "неизвестно")));
        assertNull(IrkutTypeSystem.declarationType(declaration(file, "первое")));
    }
}
