package org.irkut.idea.rename;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiFileFactory;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.IncorrectOperationException;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.jetbrains.annotations.NotNull;

public final class IrkutIdentifierFactory {
    private IrkutIdentifierFactory() {
    }

    public static @NotNull PsiElement identifier(@NotNull PsiElement context, @NotNull String name) {
        if (!IrkutNamesValidator.isValidIdentifier(name)) {
            throw new IncorrectOperationException("Недопустимое имя Иркута: " + name);
        }
        PsiFile temporary = PsiFileFactory.getInstance(context.getProject()).createFileFromText(
                "__irkut_identifier.irk", IrkutFileType.INSTANCE, "пусть " + name + " = 0");
        IrkutDeclarationPsi declaration = PsiTreeUtil.findChildOfType(temporary, IrkutDeclarationPsi.class);
        PsiElement identifier = declaration == null ? null : declaration.getNameIdentifier();
        if (identifier == null || !name.equals(identifier.getText())) {
            throw new IncorrectOperationException("Невозможно создать идентификатор Иркута: " + name);
        }
        return identifier.copy();
    }
}
