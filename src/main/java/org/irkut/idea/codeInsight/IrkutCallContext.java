package org.irkut.idea.codeInsight;

import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

public record IrkutCallContext(String name, int nameOffset, int opening, int parameterIndex) {
    private record Frame(char bracket, int offset, int argumentIndex) {
        private Frame nextArgument() { return new Frame(bracket, offset, argumentIndex + 1); }
    }

    public static @Nullable IrkutCallContext at(@NotNull PsiFile file, int caretOffset) {
        String text = file.getText();
        int limit = Math.max(0, Math.min(caretOffset, text.length()));
        Deque<Frame> frames = new ArrayDeque<>();
        IrkutLexer lexer = new IrkutLexer();
        lexer.start(text, 0, text.length(), 0);
        while (lexer.getTokenType() != null && lexer.getTokenStart() < limit) {
            IElementType kind = lexer.getTokenType();
            if (kind == IrkutTokenTypes.LPAREN || kind == IrkutTokenTypes.LBRACKET || kind == IrkutTokenTypes.LBRACE) {
                frames.push(new Frame(text.charAt(lexer.getTokenStart()), lexer.getTokenStart(), 0));
            } else if (kind == IrkutTokenTypes.RPAREN || kind == IrkutTokenTypes.RBRACKET || kind == IrkutTokenTypes.RBRACE) {
                if (!frames.isEmpty()) frames.pop();
            } else if (kind == IrkutTokenTypes.PUNCTUATION && ",".equals(lexer.getTokenText())
                    && !frames.isEmpty() && frames.peek().bracket == '(') {
                frames.push(frames.pop().nextArgument());
            }
            lexer.advance();
        }
        for (Frame frame : frames) {
            if (frame.bracket != '(') continue;
            int end = frame.offset;
            int index = end - 1;
            while (index >= 0 && Character.isWhitespace(text.charAt(index))) index--;
            int nameEnd = index + 1;
            while (index >= 0 && (Character.isUnicodeIdentifierPart(text.charAt(index)) || text.charAt(index) == '_')) index--;
            int start = index + 1;
            if (start >= nameEnd) continue;
            String name = text.substring(start, nameEnd);
            if (name.equals("если") || name.equals("пока") || name.equals("для") || name.equals("поймать")
                    || name.equals("функция") || name.equals("создать")) continue;
            return new IrkutCallContext(name, start, frame.offset, frame.argumentIndex);
        }
        return null;
    }
}
