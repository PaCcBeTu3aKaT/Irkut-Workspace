package org.irkut.idea.codeInsight;

import com.intellij.codeInsight.hints.HintInfo;
import com.intellij.codeInsight.hints.InlayInfo;
import com.intellij.codeInsight.hints.InlayParameterHintsProvider;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class IrkutInlayHintsProvider implements InlayParameterHintsProvider {
    private static final Pattern NAMED_ARGUMENT = Pattern.compile("[\\p{L}_][\\p{L}\\p{N}_]*\\s*=(?!=|>)");
    @Override
    public @NotNull List<InlayInfo> getParameterHints(@NotNull PsiElement element) {
        if (element instanceof IrkutDeclarationPsi declaration
                && declaration.getNode().getElementType() == IrkutElementTypes.VARIABLE) {
            return typeHint(declaration);
        }
        if (element.getNode() == null || element.getNode().getElementType() != IrkutElementTypes.GROUP
                || !element.getText().startsWith("(")) return List.of();
        PsiFile file = element.getContainingFile();
        if (file == null || element.getTextLength() > 10000) return List.of();
        int start = element.getTextOffset();
        IrkutCallContext call = IrkutCallContext.at(file, start + 1);
        if (call == null || call.opening() != start) return List.of();
        List<PsiElement> targets = IrkutExtendedResolver.candidates(file, call.name(), call.nameOffset())
                .stream().filter(IrkutSignatures::isCallable).toList();
        if (targets.size() != 1) return List.of();
        List<String> params = IrkutSignatures.parameters(targets.getFirst());
        if (params.isEmpty()) return List.of();
        List<Integer> starts = argumentStarts(element);
        List<InlayInfo> result = new ArrayList<>();
        String source = file.getText();
        for (int i = 0; i < Math.min(params.size(), starts.size()); i++) {
            String name = params.get(i).split("[\\s:=]", 2)[0];
            if (isNamedArgument(source, starts.get(i))) return List.of();
            if (!name.isBlank()) {
                result.add(new InlayInfo(name + ":", starts.get(i)));
            }
        }
        return result;
    }

    private static List<InlayInfo> typeHint(IrkutDeclarationPsi declaration) {
        PsiElement identifier = declaration.getNameIdentifier();
        if (identifier == null) return List.of();
        String text = declaration.getText();
        int nameEnd = identifier.getTextRange().getEndOffset() - declaration.getTextRange().getStartOffset();
        String tail = text.substring(nameEnd).stripLeading();
        if (!tail.startsWith("=")) return List.of();
        var inferred = org.irkut.idea.types.IrkutTypeSystem.declarationType(declaration);
        if (inferred == null) return List.of();
        return List.of(new InlayInfo(": " + inferred, identifier.getTextRange().getEndOffset()));
    }

    private static boolean isNamedArgument(String text, int start) {
        return NAMED_ARGUMENT
                .matcher(text).region(start, text.length()).lookingAt();
    }

    private static @NotNull List<Integer> argumentStarts(PsiElement group) {
        List<Integer> result = new ArrayList<>();
        String text = group.getText();
        IrkutLexer lexer = new IrkutLexer();
        lexer.start(text, 0, text.length(), 0);
        int depth = 0;
        boolean expecting = false;
        while (lexer.getTokenType() != null) {
            IElementType token = lexer.getTokenType();
            boolean opening = token == IrkutTokenTypes.LPAREN || token == IrkutTokenTypes.LBRACKET
                    || token == IrkutTokenTypes.LBRACE;
            boolean closing = token == IrkutTokenTypes.RPAREN || token == IrkutTokenTypes.RBRACKET
                    || token == IrkutTokenTypes.RBRACE;
            if (depth == 1 && expecting && token != com.intellij.psi.TokenType.WHITE_SPACE
                    && token != IrkutTokenTypes.LINE_COMMENT && token != IrkutTokenTypes.BLOCK_COMMENT
                    && !closing && !(token == IrkutTokenTypes.PUNCTUATION && ",".equals(lexer.getTokenText()))) {
                result.add(group.getTextOffset() + lexer.getTokenStart());
                expecting = false;
            }
            if (opening) {
                depth++;
                if (depth == 1) expecting = true;
            } else if (closing) {
                depth--;
                if (depth <= 0) break;
            } else if (depth == 1 && token == IrkutTokenTypes.PUNCTUATION && ",".equals(lexer.getTokenText())) {
                expecting = true;
            }
            lexer.advance();
        }
        return result;
    }

    @Override
    public @Nullable HintInfo getHintInfo(@NotNull PsiElement element) { return null; }

    @Override
    public @NotNull Set<String> getDefaultBlackList() { return Set.of(); }
}
