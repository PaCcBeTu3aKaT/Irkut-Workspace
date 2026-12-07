package org.irkut.idea.editing;

import com.intellij.lang.BracePair;
import com.intellij.lang.PairedBraceMatcher;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class IrkutBraceMatcher implements PairedBraceMatcher {
    private static final BracePair[] PAIRS = {
            new BracePair(IrkutTokenTypes.LPAREN, IrkutTokenTypes.RPAREN, false),
            new BracePair(IrkutTokenTypes.LBRACKET, IrkutTokenTypes.RBRACKET, false),
            new BracePair(IrkutTokenTypes.LBRACE, IrkutTokenTypes.RBRACE, true)
    };

    @Override
    public BracePair @NotNull [] getPairs() {
        return PAIRS;
    }

    @Override
    public boolean isPairedBracesAllowedBeforeType(@NotNull IElementType opening, @Nullable IElementType next) {
        return true;
    }

    @Override
    public int getCodeConstructStart(PsiFile file, int openingBraceOffset) {
        return openingBraceOffset;
    }
}
