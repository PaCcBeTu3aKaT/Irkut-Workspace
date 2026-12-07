package org.irkut.idea.smartinput;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.projectRoots.JavaSdk;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.jetbrains.annotations.NotNull;
import java.util.List;

public final class IrkutSmartInputPlatformTest extends BasePlatformTestCase {
    private static final LightProjectDescriptor JAVA_PROJECT = new LightProjectDescriptor() {
        private Sdk sdk;
        @Override public @NotNull String getModuleTypeId() { return "JAVA_MODULE"; }
        @Override public @NotNull Sdk getSdk() {
            if (sdk == null) sdk = JavaSdk.getInstance().createJdk("Irkut smart input test JDK", System.getProperty("java.home"), false);
            return sdk;
        }
    };
    @Override protected LightProjectDescriptor getProjectDescriptor() { return JAVA_PROJECT; }

    private PsiElement leaf(String source) {
        var file = myFixture.configureByText("smart.irk", source);
        var element = file.findElementAt(myFixture.getEditor().getCaretModel().getOffset());
        assertNotNull(element);
        return element;
    }
    private List<IrkutSmartInputResolver.Correction> corrections(String source) {
        var element = leaf(source);
        var owner = IrkutSmartInputResolver.importOwner(element);
        return IrkutSmartInputResolver.corrections(owner == null ? element : owner);
    }
    private IrkutSmartInputResolver.Correction only(String source) {
        var result = corrections(source);
        assertEquals(result.toString(), 1, result.size());
        return result.getFirst();
    }
    public void testCoordinateAndUnicode() {
        var fix = only("подключить java.awt.Point\nпусть точка = новый Point()\nпусть координата = точка.<caret>х\n");
        assertEquals("x", fix.candidate().name());
        assertTrue(IrkutSmartInputResolver.message(fix).contains("U+0445"));
        assertTrue(IrkutSmartInputResolver.message(fix).contains("U+0078"));
    }
    public void testYCoordinate() {
        assertEquals("y", only("подключить java.awt.Point\nпусть точка = новый Point()\nпусть координата = точка.<caret>у\n").candidate().name());
    }
    public void testJavaMethodLayout() {
        assertEquals("getX", only("подключить java.awt.Point\nпусть точка = новый Point()\nпусть результат = точка.<caret>пуеЧ()\n").candidate().name());
    }
    public void testJavaTypeAndAutoImport() {
        var fixes = corrections("пусть список = новый <caret>ФккфнДшые()\n");
        var fix = fixes.stream().filter(c -> "java.util.ArrayList".equals(c.candidate().importName())).findFirst().orElseThrow();
        new IrkutSmartInputFix(fix, myFixture.getFile().getText()).invoke(getProject(), myFixture.getEditor(), myFixture.getFile());
        assertTrue(myFixture.getFile().getText().contains("подключить java.util.ArrayList\n"));
        assertTrue(myFixture.getFile().getText().contains("новый ArrayList()"));
    }
    public void testImportPathAndFix() {
        var fix = only("подключить <caret>офмф.util.ФккфнДшые\n");
        assertEquals("java.util.ArrayList", fix.candidate().name());
        new IrkutSmartInputFix(fix, myFixture.getFile().getText()).invoke(getProject(), myFixture.getEditor(), myFixture.getFile());
        assertEquals("подключить java.util.ArrayList\n", myFixture.getFile().getText());
    }
    public void testRootPackageCorrectionAndFix() {
        var fix = only("подключить <caret>офмф\n");
        assertEquals("java", fix.candidate().name());
        assertTrue(IrkutSmartInputResolver.hasCorrection(myFixture.getFile(), fix.start()));
        new IrkutSmartInputFix(fix, myFixture.getFile().getText()).invoke(getProject(), myFixture.getEditor(), myFixture.getFile());
        assertEquals("подключить java\n", myFixture.getFile().getText());
    }
    public void testIntermediatePackageCorrection() {
        assertEquals("java.util", only("подключить <caret>офмф.гешд\n").candidate().name());
        assertEquals("java.util", only("подключить <caret>java.гешд\n").candidate().name());
    }
    public void testPackageCorrectionBeforeDot() {
        var fix = only("подключить <caret>офмф.\n");
        assertEquals("java", fix.candidate().name());
        new IrkutSmartInputFix(fix, myFixture.getFile().getText()).invoke(getProject(), myFixture.getEditor(), myFixture.getFile());
        assertEquals("подключить java.\n", myFixture.getFile().getText());
    }
    public void testRussianModulePrefixProtected() {
        assertTrue(corrections("модуль офмф.пример\nподключить <caret>офмф\n").isEmpty());
    }
    public void testRootPackageCompletion() {
        myFixture.configureByText("smart.irk", "подключить офмф<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("java"));
    }
    public void testRootPackagePartialCompletion() {
        myFixture.configureByText("smart.irk", "подключить офм<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("java"));
    }
    public void testRootPackageDiagnosticShown() {
        leaf("подключить <caret>офмф\n");
        assertTrue(myFixture.doHighlighting().stream().anyMatch(h -> h.getDescription() != null && h.getDescription().contains("офмф → java")));
    }
    public void testCompletionRepairsEarlierPackageSegment() {
        myFixture.configureByText("smart.irk", "подключить офмф.геш<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("util"));
        var lookup = myFixture.getLookup();
        assertNotNull(lookup);
        lookup.setCurrentItem(lookup.getItems().stream().filter(x -> x.getLookupString().equals("util")).findFirst().orElseThrow());
        myFixture.finishLookup(com.intellij.codeInsight.lookup.Lookup.NORMAL_SELECT_CHAR);
        assertEquals("подключить java.util\n", myFixture.getFile().getText());
    }
    public void testMissingImportNotCorrected() {
        assertTrue(corrections("подключить <caret>офмф.invalid.ФккфнДшые\n").isEmpty());
    }
    public void testQualifiedClassSegment() {
        assertEquals("ArrayList", only("пусть список = новый java.util.<caret>ФккфнДшые()\n").candidate().name());
    }
    public void testCorrectRussianNameProtected() {
        assertTrue(corrections("пусть x = 1\nпусть х = 2\nвывести(<caret>х)\n").isEmpty());
        assertTrue(corrections("пусть скорость = 42\nвывести(<caret>скорость)\n").isEmpty());
    }
    public void testDeclarationsAndStringsProtected() {
        assertTrue(corrections("пусть x = 1\nпусть <caret>х = 2\n").isEmpty());
        assertTrue(corrections("пусть x = 1\nвывести(\"<caret>х\")\n").isEmpty());
        assertTrue(corrections("пусть x = 1\n# <caret>х\n").isEmpty());
    }
    public void testWrongReceiverNotCorrected() {
        assertTrue(corrections("подключить java.util.ArrayList\nпусть список = новый ArrayList()\nпусть значение = список.<caret>х\n").isEmpty());
    }
    public void testSettingsAndUpdate() {
        var settings = IrkutProjectSettings.getInstance(getProject());
        boolean a = settings.smartLayout(), b = settings.smartHomoglyphs();
        try {
            settings.setSmartInput(false, true);
            assertTrue(corrections("подключить java.awt.Point\nпусть точка = новый Point()\nпусть результат = точка.<caret>пуеЧ()\n").isEmpty());
            assertEquals("x", only("подключить java.awt.Point\nпусть точка = новый Point()\nпусть координата = точка.<caret>х\n").candidate().name());
            settings.setSmartInput(true, false);
            settings.update(settings.sdkPath(), settings.javaExecutable(), settings.gradleExecutable());
            assertFalse(settings.smartHomoglyphs());
            assertTrue(corrections("подключить java.awt.Point\nпусть точка = новый Point()\nпусть координата = точка.<caret>х\n").isEmpty());
        } finally { settings.setSmartInput(a, b); }
    }
    public void testStaleFix() {
        var correction = only("пусть x = 1\nвывести(<caret>х)\n");
        var file = myFixture.getFile();
        var fix = new IrkutSmartInputFix(correction, file.getText());
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            var doc = myFixture.getEditor().getDocument();
            doc.insertString(0, "# изменено\n");
            PsiDocumentManager.getInstance(getProject()).commitDocument(doc);
        });
        assertFalse(fix.isAvailable(getProject(), myFixture.getEditor(), file));
        fix.invoke(getProject(), myFixture.getEditor(), file);
        assertTrue(file.getText().contains("вывести(х)"));
    }
    public void testCompletionWrongLayoutPrefix() {
        myFixture.configureByText("smart.irk", "подключить java.awt.Color\nпусть цвет = новый Сщд<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("Color"));
    }
    public void testCompletionUnimportedPrefix() {
        myFixture.configureByText("smart.irk", "пусть цвет = новый Сщд<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("Color"));
    }
    public void testImportCompletion() {
        myFixture.configureByText("smart.irk", "подключить java.awt.Сщд<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("Color"));
    }
    public void testCompletionHomoglyph() {
        myFixture.configureByText("smart.irk", "подключить java.awt.Point\nпусть точка = новый Point()\nпусть координата = точка.х<caret>\n");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("x"));
    }
    public void testDiagnosticShown() {
        leaf("подключить java.awt.Point\nпусть точка = новый Point()\nпусть координата = точка.<caret>х\n");
        assertTrue(myFixture.doHighlighting().stream().anyMatch(h -> h.getDescription() != null && h.getDescription().contains("U+0078")));
    }
}
