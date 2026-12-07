package org.irkut.idea.codeInsight;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class IrkutSignatures {
    private IrkutSignatures() {}

    public static @NotNull List<String> parameters(@NotNull PsiElement target) {
        List<String> params = new ArrayList<>();
        if (target instanceof PsiMethod method) {
            for (PsiParameter p : method.getParameterList().getParameters()) {
                params.add(p.getName() + " " + p.getType().getPresentableText());
            }
        } else if (target instanceof IrkutDeclarationPsi declaration) {
            for (PsiElement child : declaration.getChildren()) {
                if (child.getNode().getElementType() != IrkutElementTypes.PARAMETERS) continue;
                for (PsiElement p : child.getChildren()) {
                    if (p.getNode().getElementType() == IrkutElementTypes.PARAMETER) params.add(p.getText().trim());
                }
                break;
            }
        }
        return params;
    }

    public static boolean acceptsArity(@NotNull PsiElement target, int arity) {
        List<String> params = parameters(target);
        if (target instanceof PsiMethod method && method.isVarArgs()) return arity >= params.size() - 1;
        int required = params.size();
        if (target instanceof IrkutDeclarationPsi) {
            required = (int) params.stream().filter(p -> !p.contains("=")).count();
        }
        return arity >= required && arity <= params.size();
    }

    public static boolean isCallable(@NotNull PsiElement target) {
        if (target instanceof PsiMethod) return true;
        if (!(target instanceof IrkutDeclarationPsi d)) return false;
        IElementType kind = d.getNode().getElementType();
        return kind == IrkutElementTypes.FUNCTION || kind == IrkutElementTypes.CONSTRUCTOR;
    }

    public static @NotNull String text(@NotNull PsiElement target) {
        String name = target instanceof PsiMethod method ? method.getName() :
                target instanceof IrkutDeclarationPsi declaration ? declaration.getName() : "?";
        return name + "(" + String.join(", ", parameters(target)) + ")";
    }
}
