package org.irkut.idea.types;

import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;

import java.util.ArrayList;
import java.util.List;

public final class IrkutExpressionSyntax {
    private IrkutExpressionSyntax() {}
    public record Token(String text, int start, int end, IElementType kind) {}
    public record Receiver(String text, int start) {}

    public static List<Token> tokens(String text) {
        var result = new ArrayList<Token>();
        var lexer = new IrkutLexer();
        lexer.start(text, 0, text.length(), 0);
        while (lexer.getTokenType() != null) {
            var kind = lexer.getTokenType();
            if (kind != TokenType.WHITE_SPACE && kind != IrkutTokenTypes.LINE_COMMENT && kind != IrkutTokenTypes.BLOCK_COMMENT)
                result.add(new Token(lexer.getTokenText(), lexer.getTokenStart(), lexer.getTokenEnd(), kind));
            lexer.advance();
        }
        return result;
    }

    public static boolean name(Token t) {
        return t.kind() == IrkutTokenTypes.IDENTIFIER || t.kind() == IrkutTokenTypes.TYPE
                || t.kind() == IrkutTokenTypes.BUILTIN || t.text().equals("это");
    }

    public static Receiver receiverBefore(String text, int offset) {
        int dot = Math.min(offset, text.length()) - 1;
        while (dot >= 0 && (text.charAt(dot) == ' ' || text.charAt(dot) == '\t')) dot--;
        if (dot < 0 || text.charAt(dot) != '.') return null;
        int end = dot > 0 && text.charAt(dot - 1) == '?' ? dot - 1 : dot;
        while (end > 0 && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == '\t')) end--;
        int start = end;
        while (start > 0 && text.charAt(start - 1) != '\n' && text.charAt(start - 1) != '\r') start--;
        List<Token> ts = tokens(text.substring(start, end));
        if (ts.isEmpty() || ts.getLast().end() != end - start) return null;
        int i = suffixStart(ts, ts.size() - 1, 0);
        if (i < 0) return null;
        int at = start + ts.get(i).start();
        return new Receiver(text.substring(at, end), at);
    }

    private static int suffixStart(List<Token> ts, int i, int depth) {
        if (i < 0 || depth > 64) return -1;
        Token last = ts.get(i);
        int begin = i;
        if (last.text().equals(")") || last.text().equals("]")) {
            String open = last.text().equals(")") ? "(" : "[";
            int nesting = 1;
            while (--begin >= 0) {
                String t = ts.get(begin).text();
                if (t.equals(last.text())) nesting++;
                else if (t.equals(open) && --nesting == 0) break;
            }
            if (begin < 0) return -1;
            int prev = begin - 1;
            if (prev >= 0 && ts.get(prev).text().equals(">")) {
                int level = 1;
                while (--prev >= 0) {
                    if (ts.get(prev).text().equals(">")) level++;
                    else if (ts.get(prev).text().equals("<") && --level == 0) break;
                }
                prev--;
                if (prev < 0 || !name(ts.get(prev))) return -1;
            }
            if (prev >= 0 && (name(ts.get(prev)) || ts.get(prev).text().equals(")") || ts.get(prev).text().equals("]"))) {
                int earlier = suffixStart(ts, prev, depth + 1);
                if (earlier < 0) return -1;
                begin = earlier;
            }
        } else if (!name(last) && last.kind() != IrkutTokenTypes.CHARACTER && last.kind() != IrkutTokenTypes.STRING && last.kind() != IrkutTokenTypes.INTERPOLATED_STRING
                && last.kind() != IrkutTokenTypes.NUMBER) return -1;
        if (begin > 0 && (ts.get(begin - 1).text().equals(".") || ts.get(begin - 1).text().equals("?."))) {
            int earlier = suffixStart(ts, begin - 2, depth + 1);
            if (earlier < 0) return -1;
            begin = earlier;
        }
        if (begin > 0 && ts.get(begin - 1).text().equals("новый")) begin--;
        return begin;
    }
}
