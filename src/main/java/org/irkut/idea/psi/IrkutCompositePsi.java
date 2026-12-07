package org.irkut.idea.psi;

import com.intellij.extapi.psi.ASTWrapperPsiElement;
import com.intellij.lang.ASTNode;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.resolve.IrkutSymbolReference;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class IrkutCompositePsi extends ASTWrapperPsiElement {
    public IrkutCompositePsi(@NotNull ASTNode node) {
        super(node);
    }

    @Override
    public PsiReference @NotNull [] getReferences() {
        List<PsiReference> refs = new ArrayList<>();
        PsiElement ownName = this instanceof IrkutDeclarationPsi declaration ? declaration.getNameIdentifier() : null;
        for (ASTNode node = getNode().getFirstChildNode(); node != null; node = node.getTreeNext()) {
            if (node.getElementType() != IrkutTokenTypes.IDENTIFIER) continue;
            PsiElement child = node.getPsi();
            if (child == ownName) continue;
            TextRange relative = child.getTextRange().shiftLeft(getTextRange().getStartOffset());
            refs.add(new IrkutSymbolReference(this, relative, child.getText()));
        }
        return refs.toArray(PsiReference.EMPTY_ARRAY);
    }
}
