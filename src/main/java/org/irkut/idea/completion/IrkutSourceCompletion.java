package org.irkut.idea.completion;

import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class IrkutSourceCompletion {
    private static final String IDENTIFIER = "[\\p{L}_][\\p{L}\\p{N}_]*";
    private static final Pattern CLASS = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:класс|интерфейс)\\s+(" + IDENTIFIER + ")(?=[^\\p{L}\\p{N}_]|$)");
    private static final Pattern MEMBER = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:функция|свойство)\\s+(" + IDENTIFIER + ")");

    private IrkutSourceCompletion() {
    }

    public static @NotNull Set<String> localMembers(@NotNull String original, @NotNull String receiver, int offset) {
        String sanitized = maskNonCode(original);
        String type = typeOfReceiver(sanitized, receiver, offset);
        if (type == null) return Set.of();
        return classMembers(sanitized, type);
    }

    private static @Nullable String typeOfReceiver(String text, String receiver, int offset) {
        int limit = Math.max(0, Math.min(offset, text.length()));
        String boundary = "(?![\\p{L}\\p{N}_])";
        String begin = "(?<![\\p{L}\\p{N}_])";
        Pattern declared = Pattern.compile(begin + "(?:пусть|перем|свойство)\\s+" + Pattern.quote(receiver) + boundary
                + "[^\\r\\n;{}]*?" + begin + "новый\\s+(" + IDENTIFIER + ")");
        Matcher matches = declared.matcher(text);
        String type = null;
        while (matches.find() && matches.start() < limit) type = matches.group(1);
        if (type != null) return type;
        Pattern annotated = Pattern.compile(begin + "(?:пусть|перем|свойство)\\s+" + Pattern.quote(receiver) + boundary
                + "\\s*:\\s*(" + IDENTIFIER + ")");
        matches = annotated.matcher(text);
        while (matches.find() && matches.start() < limit) type = matches.group(1);
        if (type != null) return type;
        Pattern parameter = Pattern.compile(begin + Pattern.quote(receiver) + "\\s+(" + IDENTIFIER + ")");
        matches = parameter.matcher(text);
        while (matches.find() && matches.start() < limit) type = matches.group(1);
        return type;
    }

    private static @NotNull Set<String> classMembers(String text, String type) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        Matcher classes = CLASS.matcher(text);
        while (classes.find()) {
            if (!type.equals(classes.group(1))) continue;
            int opening = text.indexOf('{', classes.end());
            if (opening < 0) continue;
            int depth = 1;
            Matcher member = MEMBER.matcher(text);
            int i = opening + 1;
            while (i < text.length() && depth > 0) {
                char c = text.charAt(i);
                if (c == '{') depth++;
                else if (c == '}') depth--;
                if (depth == 1) {
                    member.region(i, text.length());
                    if (member.lookingAt()) {
                        result.add(member.group(1));
                        i = member.end();
                        continue;
                    }
                }
                i++;
            }
        }
        return result;
    }

    private static @NotNull String maskNonCode(String original) {
        char[] code = original.toCharArray();
        IrkutLexer lexer = new IrkutLexer();
        lexer.start(original, 0, original.length(), 0);
        while (lexer.getTokenType() != null) {
            IElementType type = lexer.getTokenType();
            if (type == IrkutTokenTypes.STRING || type == IrkutTokenTypes.INTERPOLATED_STRING
                    || type == IrkutTokenTypes.LINE_COMMENT || type == IrkutTokenTypes.BLOCK_COMMENT) {
                for (int i = lexer.getTokenStart(); i < lexer.getTokenEnd(); i++) {
                    if (code[i] != '\n' && code[i] != '\r') code[i] = ' ';
                }
            }
            lexer.advance();
        }
        return new String(code);
    }
}
