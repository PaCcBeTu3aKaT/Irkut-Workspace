package org.irkut.idea.codeInsight;

import com.intellij.lang.parameterInfo.CreateParameterInfoContext;
import com.intellij.lang.parameterInfo.ParameterInfoHandler;
import com.intellij.lang.parameterInfo.ParameterInfoUIContext;
import com.intellij.lang.parameterInfo.UpdateParameterInfoContext;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.jetbrains.annotations.NotNull;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class IrkutParameterInfoHandler implements ParameterInfoHandler<PsiElement, PsiElement> {
    private static @Nullable PsiElement owner(@NotNull PsiFile file, int caret) {
        IrkutCallContext call = IrkutCallContext.at(file, caret);
        if (call == null) {
            String text = file.getText();
            int end = Math.min(caret, text.length());
            while (end < text.length() && Character.isUnicodeIdentifierPart(text.charAt(end))) end++;
            while (end < text.length() && Character.isWhitespace(text.charAt(end))) end++;
            if (end < text.length() && text.charAt(end) == '(') call = IrkutCallContext.at(file, end + 1);
        }
        if (call == null) return null;
        PsiElement element = file.findElementAt(call.opening());
        while (element != null) {
            if (element.getNode() != null && element.getNode().getElementType() == IrkutElementTypes.GROUP
                    && element.getTextRange().getStartOffset() == call.opening()) return element;
            element = element.getParent();
        }
        return null;
    }

    private static @Nullable IrkutDeclarationPsi declarationOwner(PsiFile file, int offset) {
        PsiElement leaf = file.findElementAt(offset);
        IrkutDeclarationPsi declaration = PsiTreeUtil.getParentOfType(leaf, IrkutDeclarationPsi.class, false);
        if (declaration == null || !IrkutSignatures.isCallable(declaration)) return null;
        PsiElement name = declaration.getNameIdentifier();
        return name != null && name.getTextRange().containsOffset(offset) ? declaration : null;
    }

    @Override
    public @Nullable PsiElement findElementForParameterInfo(@NotNull CreateParameterInfoContext context) {
        PsiElement group = owner(context.getFile(), context.getOffset());
        if (group == null) {
            IrkutDeclarationPsi declaration = declarationOwner(context.getFile(), context.getOffset());
            if (declaration == null) return null;
            context.setItemsToShow(new PsiElement[]{declaration});
            return declaration;
        }
        IrkutCallContext call = IrkutCallContext.at(context.getFile(), group.getTextRange().getStartOffset() + 1);
        if (call == null) return null;
        List<PsiElement> targets = IrkutExtendedResolver.overloads(context.getFile(), call.name(), call.nameOffset())
                .stream().filter(IrkutSignatures::isCallable).toList();
        if (targets.isEmpty()) return null;
        context.setItemsToShow(targets.toArray(PsiElement[]::new));
        return group;
    }

    @Override
    public void showParameterInfo(@NotNull PsiElement element, @NotNull CreateParameterInfoContext context) {
        context.showHint(element, element.getTextOffset(), this);
    }

    @Override
    public @Nullable PsiElement findElementForUpdatingParameterInfo(@NotNull UpdateParameterInfoContext context) {
        PsiElement result = owner(context.getFile(), context.getOffset());
        return result != null ? result : declarationOwner(context.getFile(), context.getOffset());
    }

    @Override
    public void updateParameterInfo(@NotNull PsiElement owner, @NotNull UpdateParameterInfoContext context) {
        IrkutCallContext call = IrkutCallContext.at(context.getFile(), context.getOffset());
        if (call != null) context.setCurrentParameter(call.parameterIndex());
        context.setParameterOwner(owner);
    }

    @Override
    public void updateUI(@NotNull PsiElement target, @NotNull ParameterInfoUIContext context) {
        List<String> params = IrkutSignatures.parameters(target);
        String signature = IrkutSignatures.text(target);
        int active = context.getCurrentParameterIndex();
        int left = -1;
        int right = -1;
        if (active >= 0 && active < params.size()) {
            String name = target instanceof com.intellij.psi.PsiMethod method ? method.getName()
                    : target instanceof org.irkut.idea.psi.IrkutDeclarationPsi d ? d.getName() : "?";
            left = (name == null ? 1 : name.length()) + 1;
            for (int i = 0; i < active; i++) left += params.get(i).length() + 2;
            right = left + params.get(active).length();
        }
        context.setupUIComponentPresentation(signature, left, right, false, false, false,
                context.getDefaultParameterColor());
    }
}
