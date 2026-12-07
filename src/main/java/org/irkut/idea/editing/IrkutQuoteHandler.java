package org.irkut.idea.editing;

import com.intellij.codeInsight.editorActions.SimpleTokenSetQuoteHandler;
import org.irkut.idea.lexer.IrkutTokenTypes;

public final class IrkutQuoteHandler extends SimpleTokenSetQuoteHandler {
    public IrkutQuoteHandler() {
        super(IrkutTokenTypes.STRING, IrkutTokenTypes.INTERPOLATED_STRING);
    }
}
