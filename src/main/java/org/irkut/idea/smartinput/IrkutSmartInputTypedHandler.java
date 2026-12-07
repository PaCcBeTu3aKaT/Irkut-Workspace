package org.irkut.idea.smartinput;

import com.intellij.codeInsight.AutoPopupController;
import com.intellij.codeInsight.CodeInsightSettings;
import com.intellij.codeInsight.completion.CompletionType;
import com.intellij.codeInsight.editorActions.TypedHandlerDelegate;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.jetbrains.annotations.NotNull;

public final class IrkutSmartInputTypedHandler extends TypedHandlerDelegate {
    @Override public @NotNull Result checkAutoPopup(char typed, @NotNull Project project, @NotNull Editor editor, @NotNull PsiFile file) {
        if (!CodeInsightSettings.getInstance().AUTO_POPUP_COMPLETION_LOOKUP || !IrkutSmartInputResolver.ready(file)
                || editor.getSelectionModel().hasSelection() || editor.getCaretModel().getCaretCount() != 1
                || !Character.isUnicodeIdentifierPart(typed)) return Result.CONTINUE;
        int offset = editor.getCaretModel().getOffset();
        var doc = editor.getDocument();
        int lineStart = doc.getLineStartOffset(doc.getLineNumber(offset));
        if (offset - lineStart > 512) return Result.CONTINUE;
        String prospective = doc.getCharsSequence().subSequence(lineStart, offset).toString() + typed;
        var settings = IrkutProjectSettings.getInstance(project);
        if (!IrkutSmartInputNames.shouldAutoPopup(prospective, settings.smartLayout(), settings.smartHomoglyphs())) return Result.CONTINUE;
        if (offset > 0 && file.getTextLength() > 0) {
            var leaf = file.findElementAt(Math.min(offset - 1, file.getTextLength() - 1));
            if (leaf != null && leaf.getNode() != null && protectedToken(leaf.getNode().getElementType())) return Result.CONTINUE;
        }
        var lexer = new IrkutLexer();
        lexer.start(prospective);
        while (lexer.getTokenType() != null) {
            if (lexer.getTokenEnd() == prospective.length() && protectedToken(lexer.getTokenType())) return Result.CONTINUE;
            lexer.advance();
        }
        AutoPopupController.getInstance(project).scheduleAutoPopup(editor, CompletionType.BASIC, null);
        return Result.STOP;
    }

    private static boolean protectedToken(com.intellij.psi.tree.IElementType token) {
        return token == IrkutTokenTypes.LINE_COMMENT || token == IrkutTokenTypes.BLOCK_COMMENT
                || token == IrkutTokenTypes.STRING || token == IrkutTokenTypes.INTERPOLATED_STRING
                || token == IrkutTokenTypes.CHARACTER;
    }
}
