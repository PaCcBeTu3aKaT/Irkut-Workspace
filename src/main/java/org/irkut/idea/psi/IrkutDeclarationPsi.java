package org.irkut.idea.psi;

import com.intellij.lang.ASTNode;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiNameIdentifierOwner;
import com.intellij.psi.search.LocalSearchScope;
import com.intellij.psi.search.SearchScope;
import com.intellij.util.IncorrectOperationException;
import org.irkut.idea.rename.IrkutIdentifierFactory;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class IrkutDeclarationPsi extends IrkutCompositePsi implements PsiNameIdentifierOwner {
    public IrkutDeclarationPsi(@NotNull ASTNode node) {
        super(node);
    }

    @Override
    public @Nullable String getName() {
        PsiElement identifier = getNameIdentifier();
        return identifier == null ? null : identifier.getText();
    }

    public @Nullable String getDeclaredName() {
        return getName();
    }

    @Override
    public @Nullable PsiElement getNameIdentifier() {
        for (ASTNode child = getNode().getFirstChildNode(); child != null; child = child.getTreeNext()) {
            if (child.getElementType() == IrkutTokenTypes.IDENTIFIER) {
                return child.getPsi();
            }
        }
        return null;
    }

    @Override
    public int getTextOffset() {
        PsiElement identifier = getNameIdentifier();
        return identifier == null ? super.getTextOffset() : identifier.getTextOffset();
    }

    @Override
    public @NotNull PsiElement setName(@NotNull String name) throws IncorrectOperationException {
        PsiElement identifier = getNameIdentifier();
        if (identifier == null) throw new IncorrectOperationException("Не найдено имя объявления");
        identifier.replace(IrkutIdentifierFactory.identifier(this, name));
        return this;
    }

    @Override
    public @NotNull SearchScope getUseScope() {
        if (getNode().getElementType() == IrkutElementTypes.PARAMETER) {
            PsiElement function = getParent();
            while (function != null && !(function instanceof com.intellij.psi.PsiFile)) {
                ASTNode node = function.getNode();
                if (node != null && (node.getElementType() == IrkutElementTypes.FUNCTION
                        || node.getElementType() == IrkutElementTypes.CONSTRUCTOR)) return new LocalSearchScope(function);
                function = function.getParent();
            }
        }
        if (getNode().getElementType() == IrkutElementTypes.VARIABLE) {
            PsiElement scope = getParent();
            if (scope != null && scope.getNode() != null && scope.getNode().getElementType() == IrkutElementTypes.BLOCK
                    && !(scope.getParent() instanceof IrkutDeclarationPsi declaration
                    && (declaration.getNode().getElementType() == IrkutElementTypes.CLASS
                    || declaration.getNode().getElementType() == IrkutElementTypes.INTERFACE))) {
                return new LocalSearchScope(scope);
            }
        }
        return super.getUseScope();
    }
}
