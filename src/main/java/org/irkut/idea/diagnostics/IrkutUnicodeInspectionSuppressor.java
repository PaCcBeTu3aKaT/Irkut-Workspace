package org.irkut.idea.diagnostics;

import com.intellij.codeInspection.InspectionSuppressor;
import com.intellij.codeInspection.SuppressQuickFix;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiNameIdentifierOwner;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class IrkutUnicodeInspectionSuppressor implements InspectionSuppressor {
    @Override public boolean isSuppressedFor(@NotNull PsiElement element, @NotNull String toolId) {
        if (!"NonAsciiCharacters".equals(toolId) || !(element.getContainingFile() instanceof IrkutFile)) return false;
        PsiElement identifier = element instanceof PsiNameIdentifierOwner owner ? owner.getNameIdentifier() : element;
        return identifier != null && identifier.getNode() != null
                && identifier.getNode().getElementType() == IrkutTokenTypes.IDENTIFIER
                && ordinaryCyrillic(identifier.getText());
    }

    public static boolean ordinaryCyrillic(String text) {
        boolean cyrillic = false;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetter(cp) && Character.UnicodeScript.of(cp) == Character.UnicodeScript.CYRILLIC) cyrillic = true;
            else if (cp != '_' && !(cp >= '0' && cp <= '9')) return false;
        }
        return cyrillic;
    }

    @Override public SuppressQuickFix @NotNull [] getSuppressActions(@Nullable PsiElement element, @NotNull String toolId) {
        return new SuppressQuickFix[0];
    }
}
