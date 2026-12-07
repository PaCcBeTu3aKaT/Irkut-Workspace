package org.irkut.idea.smartinput;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.TreeSet;
import java.util.List;
import java.util.Locale;

public final class IrkutSmartInputNames {
    public enum Kind { LAYOUT, HOMOGLYPH }
    public record Variant(String name, Kind kind) {}
    private static final String RU = "йцукенгшщзхъфывапролджэячсмитьбюё";
    private static final String EN = "qwertyuiop[]asdfghjkl;'zxcvbnm,.`";
    private static final String LOOK_RU = "аеорсхуАВЕКМНОРСТХУ";
    private static final String LOOK_EN = "aeopcxyABEKMHOPCTXY";

    private IrkutSmartInputNames() {}

    public static boolean hasCyrillic(String text) {
        return text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC);
    }

    public static String convert(String text, Kind kind) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.UnicodeScript.of(ch) != Character.UnicodeScript.CYRILLIC) {
                out.append(ch);
                continue;
            }
            int pos = kind == Kind.LAYOUT ? RU.indexOf(Character.toLowerCase(ch)) : LOOK_RU.indexOf(ch);
            if (pos < 0) return null;
            char result = kind == Kind.LAYOUT ? EN.charAt(pos) : LOOK_EN.charAt(pos);
            if (kind == Kind.LAYOUT && Character.isUpperCase(ch)) result = Character.toUpperCase(result);
            if (!Character.isLetter(result)) return null;
            out.append(result);
        }
        return out.toString();
    }

    public static List<Variant> variants(String text, boolean layout, boolean homoglyph) {
        if (!hasCyrillic(text) || text.length() > 256) return List.of();
        List<Variant> result = new ArrayList<>(2);
        for (Kind kind : Kind.values()) {
            if (kind == Kind.LAYOUT ? !layout : !homoglyph) continue;
            String name = convert(text, kind);
            if (name == null || name.equals(text) || !validPath(name)) continue;
            if (result.stream().noneMatch(v -> v.name().equals(name))) result.add(new Variant(name, kind));
        }
        return List.copyOf(result);
    }

    static boolean shouldAutoPopupImport(String line, boolean layout, boolean homoglyphs) {
        String trimmed = line.stripLeading();
        if (!trimmed.startsWith("подключить") || trimmed.length() <= "подключить".length()
                || !Character.isWhitespace(trimmed.charAt("подключить".length()))) return false;
        String path = trimmed.substring("подключить".length()).stripLeading();
        if (!validPath(path)) return false;
        String segment = path.substring(path.lastIndexOf('.') + 1);
        return segment.length() >= 2 && !variants(segment, layout, homoglyphs).isEmpty();
    }

    static boolean shouldAutoPopup(String line, boolean layout, boolean homoglyphs) {
        if (shouldAutoPopupImport(line, layout, homoglyphs)) return true;
        String trimmed = line.stripLeading();
        if (trimmed.startsWith("подключить") || trimmed.startsWith("модуль")) return false;
        int end = line.length(), start = end;
        while (start > 0 && Character.isUnicodeIdentifierPart(line.charAt(start - 1))) start--;
        String prefix = line.substring(start, end);
        if (prefix.isEmpty() || !validPath(prefix)) return false;
        var variants = variants(prefix, layout, homoglyphs);
        if (variants.isEmpty()) return false;
        String before = line.substring(0, start).stripTrailing();
        if (before.matches("(?s).*(?:^|[^\\p{L}\\p{N}_])(?:пусть|перем|функция|класс|интерфейс|перечисление|свойство|для|поймать)$"))
            return false;
        if (before.endsWith(".")) return prefix.length() >= 2
                || variants.stream().anyMatch(v -> v.kind() == Kind.HOMOGLYPH);
        if (prefix.length() >= 3 && variants.stream().anyMatch(v -> Character.isUpperCase(v.name().charAt(0)))) return true;
        return prefix.length() >= 3;
    }

    static List<String> rankedClassPrefixes(String[] sorted, String prefix, int limit, Runnable checkCanceled) {
        if (prefix.isEmpty() || limit <= 0) return List.of();
        int at = Arrays.binarySearch(sorted, prefix);
        if (at < 0) at = -at - 1;
        else while (at > 0 && sorted[at - 1].equals(prefix)) at--;
        var names = new TreeSet<>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        for (int i = at; i < sorted.length && sorted[i].startsWith(prefix); i++) {
            checkCanceled.run();
            String name = sorted[i];
            if (names.size() < limit || names.comparator().compare(name, names.last()) < 0) {
                names.add(name);
                if (names.size() > limit) names.pollLast();
            }
        }
        return List.copyOf(names);
    }

    public static boolean validPath(String text) {
        String path = text.endsWith(".*") ? text.substring(0, text.length() - 2) : text;
        return !path.isEmpty() && java.util.Arrays.stream(path.split("\\.", -1))
                .allMatch(p -> !p.isEmpty() && (Character.isLetter(p.charAt(0)) || p.charAt(0) == '_')
                        && p.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '_'));
    }

    public static String alphabet(String text) {
        boolean ru = hasCyrillic(text);
        boolean en = text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN);
        return ru && en ? "mixed" : ru ? "cyrillic" : en ? "latin" : "";
    }

    public static boolean labelAlphabet(String text) {
        return alphabet(text).equals("mixed") || (text.length() <= 2 && text.chars().anyMatch(c -> LOOK_RU.indexOf(c) >= 0 || LOOK_EN.indexOf(c) >= 0));
    }

    public static String codePoints(String text) {
        return String.join(" ", text.codePoints().mapToObj(c -> String.format(Locale.ROOT, "U+%04X", c)).toList());
    }
}
