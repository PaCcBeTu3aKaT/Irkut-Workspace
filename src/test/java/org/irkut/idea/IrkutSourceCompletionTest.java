package org.irkut.idea;

import org.irkut.idea.completion.IrkutSourceCompletion;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.*;

public final class IrkutSourceCompletionTest {
    @Test
    public void detectsMethodsAndPropertiesAfterNew() {
        String code = """
                класс Игрок {
                    свойство здоровье перем = 100
                    функция получить_урон(урон целое32) { здоровье -= урон }
                }
                пусть игрок = новый Игрок()
                игрок.
                """;
        Set<String> found = IrkutSourceCompletion.localMembers(code, "игрок", code.length());
        assertTrue(found.toString(), found.containsAll(Set.of("здоровье", "получить_урон")));
    }

    @Test
    public void ignoresFakeDeclarationsInStringsAndComments() {
        String code = """
                # функция ложная()
                класс Игрок {
                    свойство здоровье перем = 100
                    функция получить_урон(урон целое32) { вывести("функция поддельная()") }
                }
                пусть игрок = новый Игрок()
                игрок.
                """;
        Set<String> found = IrkutSourceCompletion.localMembers(code, "игрок", code.length());
        assertFalse(found.toString(), found.contains("поддельная"));
        assertFalse(found.toString(), found.contains("ложная"));
        assertTrue(found.toString(), found.contains("здоровье"));
    }
}
