package org.irkut.idea.color;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.sdk.IrkutProjectSettings;
import java.awt.Color;

public final class IrkutColorProviderTest extends BasePlatformTestCase {
    private final IrkutColorProvider provider = new IrkutColorProvider();
    private PsiElement anchor(String text) {
        var file = myFixture.configureByText("color.irk",text);
        var leaf = file.findElementAt(myFixture.getEditor().getCaretModel().getOffset());
        assertNotNull(leaf);
        return leaf;
    }
    private PsiElement current(String name) {
        var file = myFixture.getFile();
        var leaf = file.findElementAt(file.getText().lastIndexOf(name));
        assertNotNull(leaf);
        return leaf;
    }
    public void testLibGdxHexAndChange() {
        var leaf=anchor("подключить com.badlogic.gdx.graphics.Color\nпусть цвет = Color.<caret>valueOf(\"#3366cc\")\n");
        assertEquals(new Color(51,102,204),provider.getColorFrom(leaf));
        provider.setColorTo(leaf,new Color(255,238,0,128));
        assertTrue(myFixture.getFile().getText().contains("Color.valueOf(\"#ffee0080\")"));
        assertEquals(new Color(255,238,0,128),provider.getColorFrom(current("valueOf")));
        provider.setColorTo(current("valueOf"),new Color(1,2,3));
        assertTrue(myFixture.getFile().getText().contains("Color.valueOf(\"#010203FF\")") || myFixture.getFile().getText().contains("Color.valueOf(\"#010203ff\")"));
    }
    public void testLibGdxConstructorAndRenderer() {
        var leaf=anchor("""
                подключить com.badlogic.gdx.graphics.Color
                подключить com.badlogic.gdx.graphics.glutils.ShapeRenderer
                пусть цвет = новый <caret>Color(0.2f, 0.4f, 0.8f, 1f)
                функция красить(отрисовщик ShapeRenderer) { отрисовщик.setColor(0f,1f,0f,1f) }
                """);
        assertEquals(new Color(51,102,204),provider.getColorFrom(leaf));
        assertEquals(Color.GREEN,provider.getColorFrom(current("setColor")));
    }
    public void testJavaFxRgbAddsAlphaAndPreservesComments() {
        var leaf=anchor("подключить javafx.scene.paint.Color\nпусть цвет = Color.<caret>rgb(51, # красный\n 102, 204)\n");
        assertEquals(new Color(51,102,204),provider.getColorFrom(leaf));
        provider.setColorTo(leaf,new Color(1,2,3,128));
        String result=myFixture.getFile().getText();
        assertTrue(result,result.contains("rgb(1, # красный\n 2, 3, "));
        assertEquals(new Color(1,2,3,128),provider.getColorFrom(current("rgb")));
    }
    public void testFullyQualifiedAwt() {
        var leaf=anchor("пусть цвет = новый java.awt.<caret>Color(255,128,0)\n");
        assertEquals(new Color(255,128,0),provider.getColorFrom(leaf));
        provider.setColorTo(leaf,new Color(51,102,204,128));
        assertTrue(myFixture.getFile().getText().contains("java.awt.Color(51,102,204, 128)"));
    }
    public void testLocalClassIsNotJavaColor() {
        var leaf=anchor("класс Color { создать(а целое32, б целое32, в целое32) {} }\nпусть цвет = новый <caret>Color(255,128,0)\n");
        assertNull(provider.getColorFrom(leaf));
    }
    public void testLocalVariableShadowsImportedClass() {
        var leaf=anchor("подключить javafx.scene.paint.Color\nкласс Свой { функция rgb(а целое32, б целое32, в целое32) {} }\nпусть Color = новый Свой()\nColor.<caret>rgb(255,128,0)\n");
        assertNull(provider.getColorFrom(leaf));
    }
    public void testAmbiguousExplicitImports() {
        var leaf=anchor("подключить javafx.scene.paint.Color\nподключить java.awt.Color\nпусть цвет = новый <caret>Color(255,128,0)\n");
        assertNull(provider.getColorFrom(leaf));
    }
    public void testPlainStringAndDynamicArgumentIgnored() {
        var leaf=anchor("подключить javafx.scene.paint.Color\nпусть строкаЦвета = \"#3366CC\"\nпусть канал = 51\nпусть цвет = Color.<caret>rgb(канал,102,204)\n");
        assertNull(provider.getColorFrom(leaf));
        assertNull(provider.getColorFrom(current("#3366CC")));
    }
    public void testColorSettingAndUnrelatedUpdate() {
        var leaf=anchor("подключить java.awt.Color\nпусть цвет = новый <caret>Color(255,128,0)\n");
        var settings=IrkutProjectSettings.getInstance(getProject());
        boolean old=settings.colorPreview();
        try {
            settings.setColorPreview(false);
            assertNull(provider.getColorFrom(leaf));
            settings.update(settings.sdkPath(),settings.javaExecutable(),settings.gradleExecutable());
            assertFalse(settings.colorPreview());
            provider.setColorTo(leaf,Color.GREEN);
            assertTrue(myFixture.getFile().getText().contains("Color(255,128,0)"));
            settings.setColorPreview(true);
            assertEquals(new Color(255,128,0),provider.getColorFrom(leaf));
        } finally { settings.setColorPreview(old); }
    }
    public void testCacheTracksTextChanges() {
        var leaf=anchor("подключить java.awt.Color\nпусть цвет = новый <caret>Color(255,128,0)\n");
        assertEquals(new Color(255,128,0),provider.getColorFrom(leaf));
        WriteCommandAction.runWriteCommandAction(getProject(),() -> {
            var doc=myFixture.getEditor().getDocument();
            int start=doc.getText().indexOf("255");
            doc.replaceString(start,start+3,"51");
            PsiDocumentManager.getInstance(getProject()).commitDocument(doc);
        });
        assertEquals(new Color(51,128,0),provider.getColorFrom(current("Color")));
    }
    public void testInlineOffsetAfterClosingParenthesis() {
        var leaf = anchor("подключить java.awt.Color\nпусть цвет = новый <caret>Color((51 + 1), 102, 204) # цвет\n");
        var match = IrkutColorResolver.resolve(leaf);
        assertNotNull(match);
        String text = myFixture.getFile().getText();
        assertEquals(text.indexOf(") #") + 1, match.callEnd());
        assertEquals(')', text.charAt(match.callEnd() - 1));
    }
    public void testInlineOffsetForMultilineCall() {
        var leaf = anchor("подключить javafx.scene.paint.Color\nпусть цвет = Color.<caret>rgb(51,\n 102,\n 204\n)\n");
        var match = IrkutColorResolver.resolve(leaf);
        assertNotNull(match);
        assertEquals(myFixture.getFile().getText().lastIndexOf(')') + 1, match.callEnd());
    }
    public void testCollectorUsesInlineOffsetsAndSetting() {
        var file = myFixture.configureByText("color.irk", "подключить java.awt.Color\nпусть цвет = новый Color(51, 102, 204)\nпусть текст = \"#3366CC\"\n");
        var editor = myFixture.getEditor();
        var offsets = new java.util.ArrayList<Integer>();
        var sink = (com.intellij.codeInsight.hints.InlayHintsSink) java.lang.reflect.Proxy.newProxyInstance(
                com.intellij.codeInsight.hints.InlayHintsSink.class.getClassLoader(),
                new Class<?>[]{com.intellij.codeInsight.hints.InlayHintsSink.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addInlineElement")) offsets.add((Integer) args[0]);
                    return null;
                });
        var inlays = new IrkutColorInlayProvider();
        var settings = IrkutProjectSettings.getInstance(getProject());
        boolean old = settings.colorPreview();
        try {
            settings.setColorPreview(true);
            var collector = inlays.getCollectorFor(file, editor, inlays.createSettings(), sink);
            assertNotNull(collector);
            for (int i = 0; i < file.getTextLength();) {
                var leaf = file.findElementAt(i);
                assertNotNull(leaf);
                collector.collect(leaf, editor, sink);
                i = leaf.getTextRange().getEndOffset();
            }
            assertEquals(java.util.List.of(file.getText().indexOf(')') + 1), offsets);
            settings.setColorPreview(false);
            offsets.clear();
            var disabled = inlays.getCollectorFor(file, editor, inlays.createSettings(), sink);
            if (disabled != null) disabled.collect(file.findElementAt(file.getText().lastIndexOf("Color")), editor, sink);
            assertTrue(offsets.isEmpty());
        } finally { settings.setColorPreview(old); }
    }
    public void testAlphaChangesFromRecentColor() {
        var leaf = anchor("подключить com.badlogic.gdx.graphics.Color\nпусть цвет = Color.<caret>valueOf(\"03FF00\")\n");
        var recent = IrkutColorHistory.decode("03FF0080").getFirst();
        provider.setColorTo(leaf, recent);
        assertTrue(myFixture.getFile().getText().contains("valueOf(\"03FF0080\")"));
        assertEquals(recent, provider.getColorFrom(current("valueOf")));
        var clear = IrkutColorHistory.withAlpha(recent, 0);
        provider.setColorTo(current("valueOf"), clear);
        assertTrue(myFixture.getFile().getText().contains("valueOf(\"03FF0000\")"));
        assertEquals(clear, provider.getColorFrom(current("valueOf")));
        provider.setColorTo(current("valueOf"), IrkutColorHistory.withAlpha(recent, 255));
        assertTrue(myFixture.getFile().getText().contains("valueOf(\"03FF00FF\")"));
    }

}
