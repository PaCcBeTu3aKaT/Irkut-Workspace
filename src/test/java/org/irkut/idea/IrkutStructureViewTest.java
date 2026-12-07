package org.irkut.idea;

import com.intellij.ide.util.treeView.smartTree.TreeElement;
import com.intellij.ide.structureView.StructureViewTreeElement;
import com.intellij.psi.PsiFile;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.structure.IrkutStructureElement;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public final class IrkutStructureViewTest extends BasePlatformTestCase {
    public void testClassesAndDirectMembersOnly() {
        PsiFile file = myFixture.configureByText(IrkutFileType.INSTANCE, """
                класс Игрок {
                    свойство здоровье перем = 100
                    функция удар(урон целое32) {
                        пусть временное = урон
                    }
                }
                функция запустить() {
                    пусть внутренняя = 1
                }
                """);
        TreeElement[] top = new IrkutStructureElement(file).getChildren();
        assertEquals(Set.of("Игрок", "запустить"), labels(top));
        TreeElement player = Arrays.stream(top)
                .filter(item -> "Игрок".equals(((StructureViewTreeElement) item).getPresentation().getPresentableText()))
                .findFirst().orElseThrow();
        assertEquals(Set.of("здоровье", "удар"), labels(player.getChildren()));
    }

    private static Set<String> labels(TreeElement[] nodes) {
        return Arrays.stream(nodes).map(item -> ((StructureViewTreeElement) item).getPresentation().getPresentableText())
                .collect(Collectors.toSet());
    }
}
