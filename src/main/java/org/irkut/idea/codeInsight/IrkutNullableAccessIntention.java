package org.irkut.idea.codeInsight;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.irkut.idea.diagnostics.IrkutLocalDiagnostics;
import org.irkut.idea.psi.IrkutFile;
import org.irkut.idea.ui.IrkutBundle;
import org.jetbrains.annotations.NotNull;

public final class IrkutNullableAccessIntention implements IntentionAction {
    @Override public @NotNull String getText() { return IrkutBundle.message("diag.safe"); }
    @Override public @NotNull String getFamilyName() { return IrkutBundle.message("fix.family"); }
    @Override public boolean startInWriteAction() { return false; }

    private IrkutTextQuickFix fix(Project project, Editor editor, PsiFile file) {
        if (!(file instanceof IrkutFile) || editor == null || !file.isWritable()
                || DumbService.isDumb(project) || file.getTextLength() > 200000) return null;
        int caret = editor.getCaretModel().getOffset();
        for (int offset : new int[]{caret, caret - 1}) {
            if (offset < 0 || offset >= file.getTextLength()) continue;
            for (PsiElement element = file.findElementAt(offset); element != null && element != file; element = element.getParent()) {
                var problem = IrkutLocalDiagnostics.nullableAt(element, caret);
                if (problem == null || problem.edit() == null) continue;
                var edit = problem.edit();
                return new IrkutTextQuickFix(edit.label(), file.getText(), edit.start(), edit.end(), edit.replacement());
            }
        }
        return null;
    }

    @Override public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) { return fix(project, editor, file) != null; }
    @Override public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        var fix = fix(project, editor, file);
        if (fix != null) fix.invoke(project, editor, file);
    }
}
