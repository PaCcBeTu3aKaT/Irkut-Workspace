package org.irkut.idea.folding;

import com.intellij.lang.ASTNode;
import com.intellij.lang.folding.FoldingBuilderEx;
import com.intellij.lang.folding.FoldingDescriptor;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.util.PsiTreeUtil;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutElementTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class IrkutFoldingBuilder extends FoldingBuilderEx implements DumbAware {
    @Override
    public FoldingDescriptor @NotNull [] buildFoldRegions(@NotNull PsiElement root,
            @NotNull Document document, boolean quick) {
        List<FoldingDescriptor> result = new ArrayList<>();
        PsiTreeUtil.processElements(root, element -> {
            ASTNode node = element.getNode();
            if (node == null) return true;
            boolean block = node.getElementType() == IrkutElementTypes.BLOCK;
            boolean comment = node.getElementType() == IrkutTokenTypes.BLOCK_COMMENT;
            if (!block && !comment) return true;
            TextRange range = element.getTextRange();
            int start = range.getStartOffset();
            int end = range.getEndOffset();
            if (end > start + (block ? 2 : 6)
                    && document.getLineNumber(start) < document.getLineNumber(end - 1)) {
                TextRange content = block ? new TextRange(start + 1, end - 1) : range;
                result.add(new FoldingDescriptor(node, content));
            }
            return true;
        });
        return result.toArray(new FoldingDescriptor[0]);
    }

    @Override
    public @Nullable String getPlaceholderText(@NotNull ASTNode node) {
        return node.getElementType() == IrkutTokenTypes.BLOCK_COMMENT ? "### … ###" : " … ";
    }

    @Override
    public boolean isCollapsedByDefault(@NotNull ASTNode node) { return false; }
}
