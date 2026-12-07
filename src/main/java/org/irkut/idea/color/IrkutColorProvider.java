package org.irkut.idea.color;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.ElementColorProvider;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import org.irkut.idea.psi.IrkutFile;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.ui.IrkutBundle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;

public final class IrkutColorProvider implements ElementColorProvider {
    @Override public @Nullable Color getColorFrom(@NotNull PsiElement element) {
        if (!element.isValid() || !(element.getContainingFile() instanceof IrkutFile) || !IrkutProjectSettings.getInstance(element.getProject()).colorPreview()) return null;
        var match = IrkutColorResolver.resolve(element);
        return match == null ? null : match.value().color();
    }

    @Override public void setColorTo(@NotNull PsiElement element, @NotNull Color color) {
        if (!element.isValid() || !(element.getContainingFile() instanceof IrkutFile file) || !file.isWritable()
                || !IrkutProjectSettings.getInstance(file.getProject()).colorPreview()) return;
        var project = file.getProject();
        var manager = PsiDocumentManager.getInstance(project);
        var document = manager.getDocument(file);
        if (document == null || !document.isWritable() || !manager.isCommitted(document)) return;
        var match = IrkutColorResolver.resolve(element);
        if (match == null) return;
        String replacement = match.replacement(color);
        if (replacement.equals(match.original())) return;
        WriteCommandAction.runWriteCommandAction(project, IrkutBundle.message("color.change"), null, () -> {
            if (!element.isValid() || !file.isValid() || !file.isWritable() || !document.isWritable() || !manager.isCommitted(document)) return;
            var current = IrkutColorResolver.resolve(element);
            if (current == null || !current.equals(match) || current.end() > document.getTextLength()
                    || !current.original().contentEquals(document.getCharsSequence().subSequence(current.start(),current.end()))) return;
            document.replaceString(current.start(),current.end(),replacement);
            manager.commitDocument(document);
        }, file);
    }
}
