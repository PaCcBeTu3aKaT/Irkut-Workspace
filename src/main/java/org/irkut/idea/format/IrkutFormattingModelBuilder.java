package org.irkut.idea.format;

import com.intellij.formatting.FormattingContext;
import com.intellij.formatting.FormattingModel;
import com.intellij.formatting.FormattingModelBuilder;
import com.intellij.formatting.FormattingModelProvider;
import org.jetbrains.annotations.NotNull;

public final class IrkutFormattingModelBuilder implements FormattingModelBuilder {
    @Override
    public @NotNull FormattingModel createModel(@NotNull FormattingContext context) {
        return FormattingModelProvider.createFormattingModelForPsiFile(
                context.getContainingFile(),
                new IrkutFormattingBlock(context.getNode()),
                context.getCodeStyleSettings());
    }
}
