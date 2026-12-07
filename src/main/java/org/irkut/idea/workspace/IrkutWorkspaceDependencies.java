package org.irkut.idea.workspace;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class IrkutWorkspaceDependencies {
    private static final String BEGIN = "// Irkut Workspace dependencies: begin";
    private static final String END = "// Irkut Workspace dependencies: end";
    private static final String COORDINATE = "[A-Za-z0-9_][A-Za-z0-9_.-]*:[A-Za-z0-9_][A-Za-z0-9_.-]*:[A-Za-z0-9_][A-Za-z0-9_.-]*";
    private static final Pattern ENTRY = Pattern.compile("\\s*implementation\\(\"(" + COORDINATE + ")\"\\)\\s*");

    private IrkutWorkspaceDependencies() {}

    private record Block(int start, int end, List<String> entries) {}

    public static List<String> entries(String source) { return block(source).entries(); }

    public static String add(String source, String value) {
        String coordinate = value.strip();
        if (!coordinate.matches(COORDINATE)) throw new IllegalArgumentException("Expected group:artifact:version");
        Block block = block(source);
        if (block.entries().contains(coordinate)) return source;
        String key = coordinate.substring(0, coordinate.lastIndexOf(':') + 1);
        String outside = block.start() < 0 ? source : source.substring(0, block.start()) + source.substring(block.end());
        if (outside.contains("\"" + key) || outside.contains("'" + key))
            throw new IllegalArgumentException("Dependency is already declared outside Workspace");
        var next = new ArrayList<>(block.entries());
        next.removeIf(entry -> entry.startsWith(key));
        next.add(coordinate);
        return render(source, block, next);
    }

    public static String remove(String source, String coordinate) {
        Block block = block(source);
        var next = new ArrayList<>(block.entries());
        if (!next.remove(coordinate)) return source;
        return render(source, block, next);
    }

    private static Block block(String source) {
        int begin = source.indexOf(BEGIN), end = source.indexOf(END);
        if (begin < 0 && end < 0) return new Block(-1, -1, List.of());
        if (begin < 0 || end < begin || source.indexOf(BEGIN, begin + BEGIN.length()) >= 0
                || source.indexOf(END, end + END.length()) >= 0
                || begin > 0 && source.charAt(begin - 1) != '\n')
            throw new IllegalArgumentException("Invalid Workspace dependency block");
        int finish = end + END.length();
        if (finish < source.length() && source.charAt(finish) != '\n' && source.charAt(finish) != '\r')
            throw new IllegalArgumentException("Invalid Workspace dependency block");
        var lines = source.substring(begin + BEGIN.length(), end).strip().lines().toList();
        if (lines.size() < 2 || !lines.getFirst().strip().equals("dependencies {")
                || !lines.getLast().strip().equals("}")) throw new IllegalArgumentException("Invalid Workspace dependency block");
        var entries = new ArrayList<String>();
        for (int i = 1; i < lines.size() - 1; i++) {
            var match = ENTRY.matcher(lines.get(i));
            if (!match.matches()) throw new IllegalArgumentException("Workspace dependency block contains custom code");
            entries.add(match.group(1));
        }
        return new Block(begin, finish, List.copyOf(entries));
    }

    private static String render(String source, Block block, List<String> entries) {
        String newline = source.contains("\r\n") ? "\r\n" : "\n";
        var text = new StringBuilder(BEGIN).append(newline).append("dependencies {").append(newline);
        for (String entry : entries) text.append("    implementation(\"").append(entry).append("\")").append(newline);
        text.append("}").append(newline).append(END);
        if (block.start() < 0) return source + (source.endsWith(newline) ? newline : newline + newline) + text + newline;
        return source.substring(0, block.start()) + text + source.substring(block.end());
    }
}
