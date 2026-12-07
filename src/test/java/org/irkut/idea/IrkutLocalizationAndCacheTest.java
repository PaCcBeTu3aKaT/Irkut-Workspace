package org.irkut.idea;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.ui.IrkutBundle;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

public final class IrkutLocalizationAndCacheTest extends BasePlatformTestCase {
    public void testModuleHeaderCacheInvalidatedAfterEditing() {
        var file = myFixture.configureByText("headers.irk", "модуль тест\nподключить java.util.ArrayList\n");
        assertEquals("тест", IrkutProjectSymbols.module(file));
        assertEquals(List.of("java.util.ArrayList"), IrkutProjectSymbols.imports(file));
        assertSame(IrkutProjectSymbols.imports(file), IrkutProjectSymbols.imports(file));
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            myFixture.getEditor().getDocument().setText("модуль другой\nподключить java.util.HashMap\n");
            PsiDocumentManager.getInstance(getProject()).commitAllDocuments();
        });
        assertEquals("другой", IrkutProjectSymbols.module(file));
        assertEquals(List.of("java.util.HashMap"), IrkutProjectSymbols.imports(file));
    }

    public void testBothLanguagesHaveIdenticalKeysAndDifferentLabels() {
        var loader = IrkutBundle.class.getClassLoader();
        var ru = ResourceBundle.getBundle("messages.IrkutMessages", Locale.forLanguageTag("ru"), loader);
        var en = ResourceBundle.getBundle("messages.IrkutMessages", Locale.ENGLISH, loader);
        assertEquals(ru.keySet(), en.keySet());
        assertEquals("Добавить явный тип переменной", IrkutBundle.messageFor("ru", "fix.explicit"));
        assertEquals("Add explicit variable type", IrkutBundle.messageFor("en", "fix.explicit"));
        assertTrue(IrkutBundle.messageFor("ru", "doc.library").contains("2.x"));
        assertTrue(IrkutBundle.messageFor("en", "doc.library").contains("2.x"));
    }

    public void testLanguagePreferenceDoesNotChangeSource() {
        String old = IrkutBundle.language();
        try {
            IrkutBundle.setLanguage("en");
            assertEquals("en", IrkutBundle.language());
            assertEquals("Add explicit variable type", new org.irkut.idea.codeInsight.IrkutExplicitTypeIntention().getText());
            var file = myFixture.configureByText("language.irk", "пусть число = 42\n");
            assertEquals("пусть число = 42\n", file.getText());
            IrkutBundle.setLanguage("ru");
            assertEquals("Добавить явный тип переменной", new org.irkut.idea.codeInsight.IrkutExplicitTypeIntention().getText());
        } finally { IrkutBundle.setLanguage(old); }
    }
}
