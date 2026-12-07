package org.irkut.idea.codeInsight;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import org.irkut.idea.lang.IrkutLanguage;
import org.jetbrains.annotations.NotNull;

public final class IrkutTextQuickFix implements IntentionAction {
    private final String label, original, replacement;
    private final int start, end;

    public IrkutTextQuickFix(String label, String original, int start, int end, String replacement) {
        this.label = label;
        this.original = original;
        this.start = start;
        this.end = end;
        this.replacement = replacement;
    }

    @Override public @NotNull String getText() { return label; }
    @Override public @NotNull String getFamilyName() { return IrkutBundle.message("fix.family"); }
    @Override public boolean startInWriteAction() { return false; }
    @Override public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        return file != null && file.isValid() && file.isWritable() && file.getLanguage() == IrkutLanguage.INSTANCE
                && start >= 0 && end >= start && end <= file.getTextLength() && original.equals(file.getText());
    }
    @Override public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            if (!isAvailable(project, editor, file)) return;
            var manager = PsiDocumentManager.getInstance(project);
            var document = manager.getDocument(file);
            if (document == null || !original.contentEquals(document.getCharsSequence())) return;
            document.replaceString(start, end, replacement);
            manager.commitDocument(document);
        });
    }
}
