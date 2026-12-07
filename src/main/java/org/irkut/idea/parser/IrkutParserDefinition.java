package org.irkut.idea.parser;

import com.intellij.lang.ASTNode;
import com.intellij.lang.ParserDefinition;
import com.intellij.lang.PsiParser;
import com.intellij.lexer.Lexer;
import com.intellij.openapi.project.Project;
import com.intellij.psi.FileViewProvider;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IFileElementType;
import com.intellij.psi.tree.TokenSet;
import org.irkut.idea.lang.IrkutLanguage;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutCompositePsi;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.psi.IrkutFile;
import org.jetbrains.annotations.NotNull;

public final class IrkutParserDefinition implements ParserDefinition {
    public static final IFileElementType FILE = new IFileElementType(IrkutLanguage.INSTANCE);

    @Override
    public @NotNull Lexer createLexer(Project project) {
        return new IrkutLexer();
    }

    @Override
    public @NotNull PsiParser createParser(Project project) {
        return new IrkutParser();
    }

    @Override
    public @NotNull IFileElementType getFileNodeType() {
        return FILE;
    }

    @Override
    public @NotNull TokenSet getCommentTokens() {
        return IrkutTokenTypes.COMMENTS;
    }

    @Override
    public @NotNull TokenSet getStringLiteralElements() {
        return IrkutTokenTypes.STRINGS;
    }

    @Override
    public @NotNull PsiElement createElement(@NotNull ASTNode node) {
        if (node.getElementType() == IrkutElementTypes.CLASS
                || node.getElementType() == IrkutElementTypes.INTERFACE
                || node.getElementType() == IrkutElementTypes.FUNCTION
                || node.getElementType() == IrkutElementTypes.PROPERTY
                || node.getElementType() == IrkutElementTypes.VARIABLE
                || node.getElementType() == IrkutElementTypes.PARAMETER) {
            return new IrkutDeclarationPsi(node);
        }
        return new IrkutCompositePsi(node);
    }

    @Override
    public @NotNull PsiFile createFile(@NotNull FileViewProvider viewProvider) {
        return new IrkutFile(viewProvider);
    }
}
