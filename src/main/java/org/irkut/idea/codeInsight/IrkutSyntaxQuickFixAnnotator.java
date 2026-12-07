package org.irkut.idea.codeInsight;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiErrorElement;
import org.jetbrains.annotations.NotNull;

public final class IrkutSyntaxQuickFixAnnotator implements Annotator {
    @Override
    public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (element.getTextLength() == 0) return;
        for (PsiElement child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (!(child instanceof PsiErrorElement error)) continue;
            String message = error.getErrorDescription();
            String bracket = null;
            for (String language : new String[]{"ru", "en"}) {
                String prefix = IrkutBundle.messageFor(language, "parser.closing");
                if (!message.startsWith(prefix)) continue;
                String suffix = message.substring(prefix.length());
                if (java.util.Set.of(")", "}", "]").contains(suffix)) bracket = suffix;
            }
            if (bracket == null) continue;
            int position = error.getTextRange().getStartOffset();
            int anchor = Math.max(element.getTextRange().getStartOffset(),
                    Math.min(position, element.getTextRange().getEndOffset() - 1));
            holder.newAnnotation(HighlightSeverity.ERROR, message).range(new TextRange(anchor, anchor + 1))
                    .withFix(new IrkutBracketQuickFix(bracket, position, element.getContainingFile().getText())).create();
        }
    }
}
