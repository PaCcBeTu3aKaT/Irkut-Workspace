package org.irkut.idea.resolve;

import com.intellij.psi.PsiFile;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

public final class IrkutSymbolResolver {
    private IrkutSymbolResolver() {
    }

    public static @Nullable IrkutDeclarationPsi resolve(@NotNull PsiFile file, @NotNull String name, int offset) {
        String receiver = receiverBefore(file.getText(), offset);
        if (receiver != null) return resolveMember(file, receiver, name, offset);
        return visible(file, offset).get(name);
    }

    public static @NotNull Map<String, IrkutDeclarationPsi> visible(@NotNull PsiFile file, int offset) {
        Map<String, IrkutDeclarationPsi> result = new LinkedHashMap<>();
        IrkutScopeTable.of(file).visibleGroups(offset).forEach((name, declarations) ->
                result.put(name, declarations.getFirst()));
        return result;
    }

    public static @NotNull Map<String, IrkutDeclarationPsi> members(@NotNull PsiFile file, @NotNull String receiver, int offset) {
        Map<String, IrkutDeclarationPsi> found = new LinkedHashMap<>();
        IrkutExtendedResolver.members(file, receiver, offset).forEach((name, declaration) -> {
            if (declaration instanceof IrkutDeclarationPsi d) found.put(name, d);
        });
        return found;
    }

    public static @Nullable String receiverBefore(@NotNull String text, int offset) {
        var receiver = org.irkut.idea.types.IrkutExpressionSyntax.receiverBefore(text, offset);
        return receiver == null ? null : receiver.text();
    }

    private static @Nullable IrkutDeclarationPsi resolveMember(PsiFile file, String receiver, String name, int offset) {
        return members(file, receiver, offset).get(name);
    }

    public static @Nullable String guessType(IrkutDeclarationPsi source) {
        var type = org.irkut.idea.types.IrkutTypeSystem.declarationType(source);
        return type == null ? null : type.name();
    }

}
