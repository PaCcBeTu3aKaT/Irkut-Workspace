package org.irkut.idea.format;

import com.intellij.psi.formatter.common.AbstractBlock;
import com.intellij.formatting.Alignment;
import com.intellij.formatting.Block;
import com.intellij.formatting.ChildAttributes;
import com.intellij.formatting.Indent;
import com.intellij.formatting.Spacing;
import com.intellij.formatting.Wrap;
import com.intellij.lang.ASTNode;
import com.intellij.psi.TokenType;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutElementTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class IrkutFormattingBlock extends AbstractBlock {
    private static final Set<String> ARITHMETIC_OPERATORS = Set.of("+", "-", "*", "/", "%");
    private static final Set<String> SPACED_OPERATORS = Set.of(
            "=", "+=", "-=", "*=", "/=", "%=", "==", "!=", ">=", "<=", "<", ">",
            "//", "&&", "||", "=>", "??");

    public IrkutFormattingBlock(@NotNull ASTNode node) {
        super(node, Wrap.createWrap(com.intellij.formatting.WrapType.NONE, false), (Alignment) null);
    }

    @Override
    protected @NotNull List<Block> buildChildren() {
        List<Block> children = new ArrayList<>();
        for (ASTNode child = myNode.getFirstChildNode(); child != null; child = child.getTreeNext()) {
            if (child.getElementType() != TokenType.WHITE_SPACE && child.getTextLength() > 0) {
                children.add(new IrkutFormattingBlock(child));
            }
        }
        return children;
    }

    @Override
    public @Nullable Indent getIndent() {
        ASTNode parent = myNode.getTreeParent();
        if (parent != null && parent.getElementType() == IrkutElementTypes.BLOCK
                && myNode.getElementType() != IrkutTokenTypes.LBRACE
                && myNode.getElementType() != IrkutTokenTypes.RBRACE) {
            return Indent.getNormalIndent();
        }
        return Indent.getNoneIndent();
    }

    @Override
    public @Nullable Spacing getSpacing(@Nullable Block first, @NotNull Block second) {
        if (!(first instanceof IrkutFormattingBlock left) || !(second instanceof IrkutFormattingBlock right)) return null;
        ASTNode a = left.getNode();
        ASTNode b = right.getNode();
        if (myNode.getElementType() == IrkutElementTypes.BLOCK) {
            if (a.getElementType() == IrkutTokenTypes.LBRACE && b.getElementType() == IrkutTokenTypes.RBRACE) {
                return spaces(0);
            }
            if (a.getElementType() == IrkutTokenTypes.LBRACE || b.getElementType() == IrkutTokenTypes.RBRACE) {
                return line();
            }
            return line();
        }
        String previous = a.getText();
        String next = b.getText();
        if (",".equals(next) || ";".equals(next) || ".".equals(next) || "?.".equals(next)) return spaces(0);
        if (",".equals(previous) || ";".equals(previous)) return spaces(1);
        if (".".equals(previous) || "?.".equals(previous) || "..".equals(previous) || "..".equals(next)) return spaces(0);
        if (b.getElementType() == IrkutTokenTypes.RPAREN || b.getElementType() == IrkutTokenTypes.RBRACKET) return spaces(0);
        if (a.getElementType() == IrkutTokenTypes.LPAREN || a.getElementType() == IrkutTokenTypes.LBRACKET) return spaces(0);
        if (b.getElementType() == IrkutTokenTypes.LPAREN) {
            return spaces(Set.of("если", "пока", "для", "поймать", "переключить").contains(previous) ? 1 : 0);
        }
        if (b.getElementType() == IrkutTokenTypes.LBRACKET) return spaces(0);
        if (a.getElementType() == IrkutTokenTypes.LBRACE || b.getElementType() == IrkutTokenTypes.RBRACE) return line();
        if (b.getElementType() == IrkutTokenTypes.LBRACE) return spaces(1);
        if (SPACED_OPERATORS.contains(previous) || SPACED_OPERATORS.contains(next)
                || isBinaryArithmetic(a) || isBinaryArithmetic(b)) return spaces(1);
        if (":".equals(next)) return spaces(0);
        if (":".equals(previous)) return spaces(1);
        if (wordEnd(previous) && wordStart(next)) return spaces(1);
        if (a.getElementType() == IrkutTokenTypes.RPAREN && wordStart(next)) return spaces(1);
        return Spacing.createSpacing(0, 1, 0, true, 2);
    }

    @Override
    public @NotNull ChildAttributes getChildAttributes(int newChildIndex) {
        return new ChildAttributes(myNode.getElementType() == IrkutElementTypes.BLOCK
                ? Indent.getNormalIndent() : Indent.getNoneIndent(), null);
    }

    @Override
    public boolean isLeaf() {
        return myNode.getFirstChildNode() == null;
    }

    private static @NotNull Spacing spaces(int count) {
        return Spacing.createSpacing(count, count, 0, true, 2);
    }

    private static @NotNull Spacing line() {
        return Spacing.createSpacing(0, 0, 1, true, 2);
    }

    private static boolean isBinaryArithmetic(@NotNull ASTNode node) {
        if (!ARITHMETIC_OPERATORS.contains(node.getText())) return false;
        ASTNode previous = node.getTreePrev();
        while (previous != null && previous.getElementType() == TokenType.WHITE_SPACE) {
            previous = previous.getTreePrev();
        }
        if (previous == null || previous.getElementType() == IrkutTokenTypes.KEYWORD) return false;
        String text = previous.getText();
        if (text.isEmpty()) return false;
        int last = text.codePointBefore(text.length());
        return Character.isUnicodeIdentifierPart(last) || last == ')' || last == ']' || last == '"';
    }

    private static boolean wordStart(@NotNull String s) {
        return !s.isEmpty() && (Character.isUnicodeIdentifierStart(s.codePointAt(0)) || Character.isDigit(s.codePointAt(0)));
    }

    private static boolean wordEnd(@NotNull String s) {
        return !s.isEmpty() && Character.isUnicodeIdentifierPart(s.codePointBefore(s.length()));
    }
}
