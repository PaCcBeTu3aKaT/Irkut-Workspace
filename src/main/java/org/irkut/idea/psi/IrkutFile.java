package org.irkut.idea.psi;

import com.intellij.extapi.psi.PsiFileBase;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.psi.FileViewProvider;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import org.jetbrains.annotations.Nullable;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.lang.IrkutLanguage;
import org.jetbrains.annotations.NotNull;

public final class IrkutFile extends PsiFileBase {
    public IrkutFile(@NotNull FileViewProvider provider) {
        super(provider, IrkutLanguage.INSTANCE);
    }

    @Override
    public @NotNull FileType getFileType() {
        return IrkutFileType.INSTANCE;
    }

    @Override
    public @Nullable PsiReference findReferenceAt(int offset) {
        if (offset < 0 || offset >= getTextLength()) return null;
        for (PsiElement element = findElementAt(offset); element != null && element != this; element = element.getParent()) {
            int relative = offset - element.getTextRange().getStartOffset();
            for (PsiReference reference : element.getReferences()) {
                var range = reference.getRangeInElement();
                if (relative >= range.getStartOffset() && relative < range.getEndOffset()) return reference;
            }
        }
        return super.findReferenceAt(offset);
    }

    @Override
    public String toString() {
        return "Irkut File";
    }
}
