package org.irkut.idea.resolve;

import com.intellij.openapi.util.TextRange;
import com.intellij.util.IncorrectOperationException;
import org.irkut.idea.rename.IrkutIdentifierFactory;
import org.irkut.idea.lexer.IrkutTokenTypes;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReferenceBase;
import com.intellij.psi.PsiPolyVariantReference;
import com.intellij.psi.ResolveResult;
import com.intellij.psi.PsiElementResolveResult;
import org.irkut.idea.psi.IrkutCompositePsi;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class IrkutSymbolReference extends PsiReferenceBase<IrkutCompositePsi> implements PsiPolyVariantReference {
    private final String symbol;

    public IrkutSymbolReference(@NotNull IrkutCompositePsi element, @NotNull TextRange range, @NotNull String symbol) {
        super(element, range, true);
        this.symbol = symbol;
    }

    @Override
    public @NotNull PsiElement handleElementRename(@NotNull String newElementName) throws IncorrectOperationException {
        IrkutCompositePsi owner = getElement();
        PsiElement leaf = owner.findElementAt(getRangeInElement().getStartOffset());
        if (leaf == null || leaf.getNode() == null || leaf.getNode().getElementType() != IrkutTokenTypes.IDENTIFIER
                || !symbol.equals(leaf.getText())) {
            throw new IncorrectOperationException("Не найден переименовываемый идентификатор");
        }
        leaf.replace(IrkutIdentifierFactory.identifier(owner, newElementName));
        return owner;
    }

    @Override
    public @Nullable PsiElement resolve() {
        IrkutCompositePsi owner = getElement();
        if (owner.getContainingFile() == null) return null;
        return IrkutExtendedResolver.resolve(owner.getContainingFile(), symbol,
                owner.getTextRange().getStartOffset() + getRangeInElement().getStartOffset());
    }

    @Override
    public ResolveResult @NotNull [] multiResolve(boolean incompleteCode) {
        IrkutCompositePsi owner = getElement();
        if (owner.getContainingFile() == null) return ResolveResult.EMPTY_ARRAY;
        return IrkutExtendedResolver.candidates(owner.getContainingFile(), symbol,
                owner.getTextRange().getStartOffset() + getRangeInElement().getStartOffset())
                .stream().map(PsiElementResolveResult::new).toArray(ResolveResult[]::new);
    }

    @Override
    public Object @NotNull [] getVariants() {
        IrkutCompositePsi owner = getElement();
        if (owner.getContainingFile() == null) return new Object[0];
        var file = owner.getContainingFile();
        int offset = owner.getTextRange().getStartOffset() + getRangeInElement().getStartOffset();
        String receiver = IrkutSymbolResolver.receiverBefore(file.getText(), offset);
        return (receiver == null ? IrkutExtendedResolver.visible(file, offset)
                : IrkutExtendedResolver.members(file, receiver, offset)).keySet().toArray();
    }
}
