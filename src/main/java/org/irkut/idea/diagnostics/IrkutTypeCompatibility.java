package org.irkut.idea.diagnostics;

import org.irkut.idea.types.IrkutType;
import java.util.Set;

public final class IrkutTypeCompatibility {
    private static final Set<String> SIMPLE = Set.of("байт", "целое16", "символ", "целое32", "целое64", "дробное32", "дробное64", "логическое", "строка");
    private IrkutTypeCompatibility() {}

    public static boolean definitelyIncompatible(IrkutType actual, IrkutType expected) {
        if (actual == null || expected == null || !expected.arguments().isEmpty()) return false;
        if (!SIMPLE.contains(expected.name())) return false;
        if (actual.name().equals("пусто")) return !expected.nullable();
        if (!SIMPLE.contains(actual.name()) || !actual.arguments().isEmpty()) return false;
        if (actual.nullable()) return false;
        String a = actual.name(), e = expected.name();
        if (a.equals(e)) return false;
        if (a.equals("целое32") && Set.of("байт", "целое16").contains(e)) return false;
        if (a.equals("дробное64") && e.equals("дробное32")) return false;
        return !switch (a) {
            case "байт" -> Set.of("целое16", "целое32", "целое64", "дробное32", "дробное64").contains(e);
            case "целое16", "символ" -> Set.of("целое32", "целое64", "дробное32", "дробное64").contains(e);
            case "целое32" -> Set.of("целое64", "дробное32", "дробное64").contains(e);
            case "дробное32" -> e.equals("дробное64");
            default -> false;
        };
    }

    public static boolean simple(IrkutType type) {
        return type != null && !type.nullable() && type.arguments().isEmpty() && SIMPLE.contains(type.name());
    }
}
