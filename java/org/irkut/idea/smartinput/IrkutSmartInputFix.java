package org.irkut.idea.smartinput;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import org.irkut.idea.library.IrkutLibraryContext;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.ui.IrkutBundle;
import org.jetbrains.annotations.NotNull;

public final class IrkutSmartInputFix implements IntentionAction {
    private final IrkutSmartInputResolver.Correction correction;
    private final String snapshot;

    public IrkutSmartInputFix(IrkutSmartInputResolver.Correction correction, String snapshot) {
        this.correction = correction;
        this.snapshot = snapshot;
    }

    @Override public @NotNull String getText() { return IrkutSmartInputResolver.fixLabel(correction); }
    @Override public @NotNull String getFamilyName() { return IrkutBundle.message("smart.family"); }
    @Override public boolean startInWriteAction() { return false; }

    @Override public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        if (file == null || !file.isValid() || !file.isWritable() || !IrkutSmartInputResolver.ready(file)
                || !snapshot.equals(file.getText())) return false;
        var leaf = file.findElementAt(correction.start());
        if (leaf == null) return false;
        var owner = IrkutSmartInputResolver.importOwner(leaf);
        return IrkutSmartInputResolver.corrections(owner == null ? leaf : owner).contains(correction);
    }

    @Override public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            if (!isAvailable(project, editor, file)) return;
            var manager = PsiDocumentManager.getInstance(project);
            var document = manager.getDocument(file);
            if (document == null || !snapshot.contentEquals(document.getCharsSequence()) ) return;
            var candidate = correction.candidate();
            String qualified = candidate.importName();
            boolean needsImport = qualified != null && !IrkutProjectSymbols.imports(file).contains(qualified)
                    && !IrkutProjectSymbols.imports(file).contains(qualified.substring(0, qualified.lastIndexOf('.')) + ".*");
            int importOffset = needsImport ? IrkutLibraryContext.insertionOffset(snapshot) : -1;
            document.replaceString(correction.start(), correction.end(), candidate.name());
            if (needsImport) {
                String lead = importOffset > 0 && snapshot.charAt(importOffset - 1) != '\n' ? "\n" : "";
                document.insertString(importOffset, lead + "подключить " + qualified + "\n");
            }
            manager.commitDocument(document);
        });
    }
}
