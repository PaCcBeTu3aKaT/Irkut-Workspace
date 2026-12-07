package org.irkut.idea.codeInsight;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;

public final class IrkutBracketQuickFix implements IntentionAction {
    private final String bracket;
    private final int position;
    private final String original;

    public IrkutBracketQuickFix(@NotNull String bracket, int position, @NotNull String original) {
        this.bracket = bracket;
        this.position = position;
        this.original = original;
    }

    @Override
    public @NotNull String getText() { return IrkutBundle.message("fix.bracket") + bracket; }

    @Override
    public @NotNull String getFamilyName() { return IrkutBundle.message("fix.family"); }

    @Override
    public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        return file != null && file.isValid() && file.isWritable() && file.getLanguage().isKindOf(org.irkut.idea.lang.IrkutLanguage.INSTANCE)
                && position >= 0 && position <= file.getTextLength() && original.equals(file.getText());
    }

    @Override
    public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        if (!isAvailable(project, editor, file)) return;
        WriteCommandAction.runWriteCommandAction(project, () -> {
            com.intellij.psi.PsiDocumentManager manager = com.intellij.psi.PsiDocumentManager.getInstance(project);
            com.intellij.openapi.editor.Document document = manager.getDocument(file);
            if (!isAvailable(project, editor, file) || document == null || !original.contentEquals(document.getCharsSequence())) return;
            document.insertString(position, bracket);
            manager.commitDocument(document);
        });
    }

    @Override
    public boolean startInWriteAction() { return false; }
}
