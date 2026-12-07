package org.irkut.idea.rename;

import com.intellij.lang.refactoring.NamesValidator;
import com.intellij.openapi.project.Project;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;

public final class IrkutNamesValidator implements NamesValidator {
    @Override
    public boolean isKeyword(@NotNull String name, @NotNull Project project) {
        return isReserved(name);
    }

    @Override
    public boolean isIdentifier(@NotNull String name, @NotNull Project project) {
        return isValidIdentifier(name);
    }

    public static boolean isValidIdentifier(@NotNull String name) {
        if (name.isEmpty()) return false;
        IrkutLexer lexer = new IrkutLexer();
        lexer.start(name, 0, name.length(), 0);
        return lexer.getTokenType() == IrkutTokenTypes.IDENTIFIER
                && lexer.getTokenStart() == 0 && lexer.getTokenEnd() == name.length();
    }

    public static boolean isReserved(@NotNull String name) {
        if (name.isEmpty()) return false;
        IrkutLexer lexer = new IrkutLexer();
        lexer.start(name, 0, name.length(), 0);
        return lexer.getTokenStart() == 0 && lexer.getTokenEnd() == name.length()
                && lexer.getTokenType() != null && lexer.getTokenType() != IrkutTokenTypes.IDENTIFIER;
    }
}
