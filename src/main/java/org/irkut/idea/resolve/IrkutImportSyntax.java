package org.irkut.idea.resolve;

import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class IrkutImportSyntax {
    private static final String ID = "[\\p{L}_][\\p{L}\\p{N}_]*";
    private static final Pattern MODULE = Pattern.compile("^\\s*модуль\\s+(" + ID + "(?:\\." + ID + ")*)\\s*;?\\s*$");
    private static final Pattern IMPORT = Pattern.compile("^\\s*подключить\\s+(" + ID + "(?:\\." + ID + ")*(?:\\.\\*)?)\\s*;?\\s*$");

    private IrkutImportSyntax() {
    }

    public static @Nullable String module(@Nullable String declaration) {
        return capture(MODULE, declaration);
    }

    public static @Nullable String imported(@Nullable String declaration) {
        return capture(IMPORT, declaration);
    }

    private static @Nullable String capture(Pattern pattern, String text) {
        if (text == null) return null;
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }
}
