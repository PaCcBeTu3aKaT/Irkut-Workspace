package org.irkut.idea;

import com.intellij.psi.PsiElement;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.codeInsight.IrkutNullableAccessIntention;
import org.irkut.idea.diagnostics.IrkutUnicodeInspectionSuppressor;
import org.irkut.idea.sdk.IrkutSettingsConfigurable;
import org.irkut.idea.ui.IrkutBundle;
import javax.swing.JPanel;

public final class IrkutEditorSettingsAndInspectionsTest extends BasePlatformTestCase {
    private static final String PREFIX = """
            подключить java.util.ArrayList
            класс Узел {
                свойство имя строка пусть = "Иркут"
            }
            функция найти() Узел? = пусто
            пусть число целое32 = "ошибка"
            """;

    public void testNullableIntentionAtDotWithOtherErrors() {
        var file = myFixture.configureByText("nullable.irk", PREFIX + "пусть имя = найти()<caret>.имя\n");
        var action = new IrkutNullableAccessIntention();
        assertTrue(action.isAvailable(getProject(), myFixture.getEditor(), file));
        action.invoke(getProject(), myFixture.getEditor(), file);
        assertTrue(file.getText().endsWith("пусть имя = найти()?.имя\n"));
        assertFalse(action.isAvailable(getProject(), myFixture.getEditor(), file));
    }

    public void testNullableIntentionAtMemberEnd() {
        var file = myFixture.configureByText("nullable.irk", PREFIX + "пусть имя = найти().имя<caret>\n");
        assertTrue(new IrkutNullableAccessIntention().isAvailable(getProject(), myFixture.getEditor(), file));
    }

    public void testNoNullableIntentionOnNonNullableCall() {
        var file = myFixture.configureByText("nonnull.irk", """
                класс Узел { свойство имя строка пусть = "Иркут" }
                функция найти() Узел = новый Узел()
                пусть имя = найти().<caret>имя
                """);
        assertFalse(new IrkutNullableAccessIntention().isAvailable(getProject(), myFixture.getEditor(), file));
    }

    public void testCyrillicInspectionSuppressionIsScoped() {
        var file = myFixture.configureByText("names.irk", "пусть число = 1\nпусть cумма = 2\n");
        PsiElement cyrillic = file.findElementAt(file.getText().indexOf("число"));
        PsiElement mixed = file.findElementAt(file.getText().indexOf("cумма"));
        var suppressor = new IrkutUnicodeInspectionSuppressor();
        assertTrue(suppressor.isSuppressedFor(cyrillic, "NonAsciiCharacters"));
        assertFalse(suppressor.isSuppressedFor(mixed, "NonAsciiCharacters"));
        assertFalse(suppressor.isSuppressedFor(cyrillic, "LossyEncoding"));
        var foreign = myFixture.configureByText("names.txt", "число");
        assertFalse(suppressor.isSuppressedFor(foreign, "NonAsciiCharacters"));
    }

    public void testCyrillicIdentifierPolicy() {
        assertTrue(IrkutUnicodeInspectionSuppressor.ordinaryCyrillic("Ёлка_42"));
        assertFalse(IrkutUnicodeInspectionSuppressor.ordinaryCyrillic("cумма"));
        assertFalse(IrkutUnicodeInspectionSuppressor.ordinaryCyrillic("abc"));
        assertFalse(IrkutUnicodeInspectionSuppressor.ordinaryCyrillic("имя\u200D"));
    }

    public void testSettingsFitNarrowWindowInBothLanguages() {
        String old = IrkutBundle.language();
        try {
            for (String language : new String[]{"ru", "en"}) {
                IrkutBundle.setLanguage(language);
                var settings = new IrkutSettingsConfigurable(getProject());
                try {
                    var form = (JPanel) settings.createComponent();
                    assertTrue("Preferred width: " + form.getPreferredSize().width, form.getPreferredSize().width <= 650);
                    form.setSize(520, Math.max(650, form.getPreferredSize().height));
                    form.doLayout();
                    for (var child : form.getComponents()) {
                        assertTrue(child.getX() >= 0);
                        assertTrue(child.getX() + child.getWidth() <= form.getWidth());
                    }
                    assertFalse(settings.isModified());
                } finally { settings.disposeUIResources(); }
            }
        } finally { IrkutBundle.setLanguage(old); }
    }
}
