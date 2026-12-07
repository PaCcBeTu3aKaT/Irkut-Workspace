package org.irkut.idea.completion;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public record IrkutCompletionContext(@NotNull String prefix, @Nullable String receiver, boolean afterDot) {
    public static @NotNull IrkutCompletionContext at(@NotNull String text, int offset) {
        int end = Math.max(0, Math.min(offset, text.length()));
        int begin = identifierBegin(text, end);
        String prefix = text.substring(begin, end);
        int dot = begin - 1;
        while (dot >= 0 && (text.charAt(dot) == ' ' || text.charAt(dot) == '\t')) dot--;
        if (dot < 0 || text.charAt(dot) != '.') return new IrkutCompletionContext(prefix, null, false);
        var receiver = org.irkut.idea.types.IrkutExpressionSyntax.receiverBefore(text, begin);
        return new IrkutCompletionContext(prefix, receiver == null ? null : receiver.text(), true);
    }

    private static int identifierBegin(String text, int end) {
        int index = end;
        while (index > 0) {
            int cp = text.codePointBefore(index);
            if (cp != '_' && !Character.isUnicodeIdentifierPart(cp)) break;
            index -= Character.charCount(cp);
        }
        return index;
    }
}
