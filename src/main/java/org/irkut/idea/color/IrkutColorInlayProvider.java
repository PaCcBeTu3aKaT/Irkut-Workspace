package org.irkut.idea.color;

import com.intellij.codeInsight.hints.*;
import com.intellij.codeInsight.hints.presentation.BasePresentation;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.SmartPointerManager;
import com.intellij.psi.SmartPsiElementPointer;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.psi.IrkutFile;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.ui.IrkutBundle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;

public final class IrkutColorInlayProvider implements InlayHintsProvider<NoSettings> {
    private static final SettingsKey<NoSettings> KEY = new SettingsKey<>("irkut.colors");

    @Override public @NotNull String getName() { return IrkutBundle.message("color.settings"); }
    @Override public @NotNull SettingsKey<NoSettings> getKey() { return KEY; }
    @Override public @NotNull NoSettings createSettings() { return new NoSettings(); }
    @Override public @Nullable String getPreviewText() {
        return "подключить com.badlogic.gdx.graphics.Color\nпусть цвет = Color.valueOf(\"3366CC\")\n";
    }
    @Override public @NotNull ImmediateConfigurable createConfigurable(@NotNull NoSettings settings) {
        return new ImmediateConfigurable() {
            @Override public @NotNull JComponent createComponent(@NotNull ChangeListener listener) { return new JPanel(); }
        };
    }
    @Override public boolean isVisibleInSettings() { return false; }

    @Override public @Nullable InlayHintsCollector getCollectorFor(@NotNull PsiFile file, @NotNull Editor editor,
            @NotNull NoSettings settings, @NotNull InlayHintsSink sink) {
        if (!(file instanceof IrkutFile)) return null;
        return new FactoryInlayHintsCollector(editor) {
            @Override public boolean collect(@NotNull PsiElement element, @NotNull Editor editor, @NotNull InlayHintsSink sink) {
                if (!IrkutProjectSettings.getInstance(file.getProject()).colorPreview()) return false;
                var match = IrkutColorResolver.resolve(element);
                if (match != null) {
                    var pointer = SmartPointerManager.getInstance(file.getProject()).createSmartPsiElementPointer(element);
                    sink.addInlineElement(match.callEnd(), true, new Swatch(editor, pointer, match.value().color()), false);
                }
                return true;
            }
        };
    }

    static final class Swatch extends BasePresentation {
        private final Editor editor;
        private final SmartPsiElementPointer<PsiElement> pointer;
        private final Color color;
        Swatch(Editor editor, SmartPsiElementPointer<PsiElement> pointer, Color color) {
            this.editor = editor;
            this.pointer = pointer;
            this.color = color;
        }
        private int size() { return Math.max(4, Math.min(JBUI.scale(13), editor.getLineHeight() - 2)); }
        private int pad() { return JBUI.scale(3); }
        @Override public int getWidth() { return size() + 2 * pad(); }
        @Override public int getHeight() { return editor.getLineHeight(); }
        @Override public void paint(@NotNull Graphics2D g, @NotNull TextAttributes attributes) {
            var copy = (Graphics2D) g.create();
            try {
                int size = size(), x = pad(), y = (getHeight() - size) / 2;
                int inner = size - 2;
                copy.setColor(new Color(210,210,210));
                copy.fillRect(x+1,y+1,inner,inner);
                if (color.getAlpha() != 255) {
                    int cell = Math.max(1, inner / 2);
                    copy.setColor(new Color(125,125,125));
                    for (int yy=0; yy<inner; yy+=cell) for (int xx=0; xx<inner; xx+=cell) {
                        if (((xx/cell+yy/cell)&1)==0) copy.fillRect(x+1+xx,y+1+yy,Math.min(cell,inner-xx),Math.min(cell,inner-yy));
                    }
                }
                copy.setColor(color);
                copy.fillRect(x+1,y+1,inner,inner);
                copy.setColor(new Color(128,128,128));
                copy.drawRect(x,y,size-1,size-1);
            } finally { copy.dispose(); }
        }
        @Override public void mouseMoved(@NotNull MouseEvent event, @NotNull Point translated) {
            if (editor instanceof EditorEx ex && !editor.isDisposed()) {
                ex.setCustomCursor(this, editor.isViewer() || !editor.getDocument().isWritable() ? null : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            }
        }
        @Override public void mouseExited() {
            if (editor instanceof EditorEx ex && !editor.isDisposed()) ex.setCustomCursor(this, null);
        }
        @Override public void mouseClicked(@NotNull MouseEvent event, @NotNull Point translated) {
            if (!SwingUtilities.isLeftMouseButton(event) || event.getClickCount() != 1) return;
            event.consume();
            mouseExited();
            ApplicationManager.getApplication().invokeLater(this::choose);
        }
        private void choose() {
            if (editor.isDisposed() || editor.isViewer()) return;
            var project = editor.getProject();
            if (project == null || project.isDisposed()) return;
            var doc = editor.getDocument();
            var manager = PsiDocumentManager.getInstance(project);
            if (!doc.isWritable() || !manager.isCommitted(doc)) return;
            var element = pointer.getElement();
            if (element == null || !element.isValid() || !element.getContainingFile().isWritable()) return;
            var provider = new IrkutColorProvider();
            var current = provider.getColorFrom(element);
            if (current == null || !current.equals(color)) return;
            long stamp = doc.getModificationStamp();
            var dialog = new IrkutColorDialog(project, current);
            if (!dialog.showAndGet()) return;
            Color selected = dialog.result();
            if (selected == null || editor.isDisposed() || project.isDisposed() || doc.getModificationStamp() != stamp) return;
            element = pointer.getElement();
            if (element != null && current.equals(provider.getColorFrom(element))) {
                provider.setColorTo(element, selected);
                dialog.remember(selected);
            }
        }
        @Override public @NotNull String toString() { return String.format("#%08X", color.getRGB()); }
    }
}
