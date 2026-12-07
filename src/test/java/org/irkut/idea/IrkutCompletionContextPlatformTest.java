package org.irkut.idea;

import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;

import java.util.List;

public final class IrkutCompletionContextPlatformTest extends BasePlatformTestCase {
    public void testMethodAndPropertyCompletion() {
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
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("получить_урон"));
        assertTrue(names.toString(), names.contains("здоровье"));
    }

    public void testBuiltinCompletion() {
        myFixture.configureByText(IrkutFileType.INSTANCE, "выв<caret>");
        myFixture.completeBasic();
        assertTrue(myFixture.getFile().getText().contains("вывести")
                || myFixture.getLookupElementStrings() != null
                && myFixture.getLookupElementStrings().contains("вывести"));
    }
}
