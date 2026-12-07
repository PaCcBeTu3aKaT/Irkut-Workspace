package org.irkut.idea.highlight;

import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lang.IrkutLanguage;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.jetbrains.annotations.NotNull;

public final class IrkutSemanticAnnotator implements Annotator {
    @Override
    public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (element.getNode() == null || element.getNode().getElementType() != IrkutTokenTypes.IDENTIFIER) return;
        PsiFile file = element.getContainingFile();
        if (file == null || file.getLanguage() != IrkutLanguage.INSTANCE) return;
        PsiElement resolved;
        boolean declaration = false;
        if (element.getParent() instanceof IrkutDeclarationPsi owner && owner.getNameIdentifier() == element) {
            resolved = owner;
            declaration = true;
        } else {
            if (DumbService.isDumb(file.getProject())) return;
            resolved = IrkutExtendedResolver.resolve(file, element.getText(), element.getTextOffset());
        }
        TextAttributesKey attributes = attributes(resolved, declaration);
        if (attributes == null) return;
        holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
                .range(element.getTextRange())
                .textAttributes(attributes)
                .create();
    }

    private static TextAttributesKey attributes(PsiElement resolved, boolean declaration) {
        if (resolved instanceof PsiClass) return IrkutSyntaxHighlighter.CLASS_REFERENCE;
        if (resolved instanceof PsiMethod) return IrkutSyntaxHighlighter.METHOD_CALL;
        if (resolved instanceof PsiField) return IrkutSyntaxHighlighter.FIELD;
        if (!(resolved instanceof IrkutDeclarationPsi symbol)) return null;
        IElementType kind = symbol.getNode().getElementType();
        if (kind == IrkutElementTypes.CLASS || kind == IrkutElementTypes.INTERFACE) {
            return declaration ? IrkutSyntaxHighlighter.CLASS_DECLARATION : IrkutSyntaxHighlighter.CLASS_REFERENCE;
        }
        if (kind == IrkutElementTypes.FUNCTION) {
            return declaration ? IrkutSyntaxHighlighter.METHOD_DECLARATION : IrkutSyntaxHighlighter.METHOD_CALL;
        }
        if (kind == IrkutElementTypes.PROPERTY) return IrkutSyntaxHighlighter.FIELD;
        if (kind == IrkutElementTypes.PARAMETER) return IrkutSyntaxHighlighter.PARAMETER;
        if (kind == IrkutElementTypes.VARIABLE) return IrkutSyntaxHighlighter.VARIABLE;
        return null;
    }
}
