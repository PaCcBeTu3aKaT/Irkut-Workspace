package org.irkut.idea.codeInsight;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import org.irkut.idea.diagnostics.IrkutTypeCompatibility;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.psi.IrkutFile;
import org.irkut.idea.types.IrkutExpressionSyntax;
import org.irkut.idea.types.IrkutTypeSystem;
import org.jetbrains.annotations.NotNull;

public final class IrkutExplicitTypeIntention implements IntentionAction {
    @Override public @NotNull String getText() { return IrkutBundle.message("fix.explicit"); }
    @Override public @NotNull String getFamilyName() { return IrkutBundle.message("fix.refactor"); }
    @Override public boolean startInWriteAction() { return false; }
    private IrkutTextQuickFix fix(Project project, Editor editor, PsiFile file) {
        if (!(file instanceof IrkutFile) || editor == null || !file.isWritable()
                || com.intellij.openapi.project.DumbService.isDumb(project)) return null;
        int offset = editor.getCaretModel().getOffset();
        if (offset >= file.getTextLength()) return null;
        var d = PsiTreeUtil.getParentOfType(file.findElementAt(offset), IrkutDeclarationPsi.class, false);
        if (d == null || d.getNode().getElementType() != IrkutElementTypes.VARIABLE || d.getNameIdentifier() == null) return null;
        var ts = IrkutExpressionSyntax.tokens(d.getText());
        if (d.getTextLength() > 10000 || com.intellij.psi.util.PsiTreeUtil.findChildOfType(d, com.intellij.psi.PsiErrorElement.class) != null) return null;
        if (ts.size() < 4 || !ts.getFirst().text().equals("пусть") || !ts.get(2).text().equals("=")) return null;
        var type = IrkutTypeSystem.declarationType(d);
        if (!IrkutTypeCompatibility.simple(type)) return null;
        int at = d.getNameIdentifier().getTextRange().getEndOffset();
        return new IrkutTextQuickFix(getText(), file.getText(), at, at, " " + type);
    }
    @Override public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) { return fix(project, editor, file) != null; }
    @Override public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        var fix = fix(project, editor, file);
        if (fix != null) fix.invoke(project, editor, file);
    }
}
