package org.irkut.idea;

import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;

import java.util.List;

public final class IrkutCompletionTest extends BasePlatformTestCase {
    public void testCompletionAfterReceiverDot() {
        myFixture.configureByText(IrkutFileType.INSTANCE, """
                класс Игрок {
                    свойство здоровье перем = 100
                    функция получить_урон(урон целое32) { здоровье -= урон }
                }
                пусть игрок = новый Игрок()
                игрок.<caret>
                """);
        myFixture.completeBasic();
        List<String> names = myFixture.getLookupElementStrings();
        assertNotNull("Не появился список автодополнения после игрок.", names);
        assertTrue(names.toString(), names.contains("здоровье"));
        assertTrue(names.toString(), names.contains("получить_урон"));
    }

    public void testCompletionAfterPartialMemberName() {
        String source = """
                класс Игрок {
                    свойство здоровье перем = 100
                    функция получить_урон(урон целое32) { здоровье -= урон }
                }
                пусть игрок = новый Игрок()
                игрок.пол<caret>
                """;
        myFixture.configureByText(IrkutFileType.INSTANCE, source);
        myFixture.completeBasic();
        List<String> names = myFixture.getLookupElementStrings();
        if (names == null) {
            assertEquals("Единственный вариант должен быть вставлен в редактор",
                    source.replace("игрок.пол<caret>", "игрок.получить_урон"),
                    myFixture.getEditor().getDocument().getText());
        } else {
            assertTrue(names.toString(), names.contains("получить_урон"));
        }
    }
}
