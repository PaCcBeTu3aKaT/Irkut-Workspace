package org.irkut.idea.science;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class IrkutScientificAliases {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final String HEADER = "Класс\tИсходное имя\tАльтернатива\tПараметры";
    record Alias(String owner, String original, String alternative, String parameters) {}
    record Entry(IrkutScientificTypedSdk.Function function, List<String> names) {
        Entry { names = List.copyOf(names); }
        @Override public String toString() {
            return function.owner() + "." + function.name() + " (" + String.join(", ", names) + ") "
                    + IrkutScientificWire.signature(function.descriptor()).toString();
        }
    }

    private IrkutScientificAliases() {}

    static List<Alias> read(Path root) throws IOException {
        if (root == null) return List.of();
        Path file = root.resolve("docs/aliases.tsv");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return List.of();
        try (var in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("SDK alias metadata too large");
            return parse(new String(bytes, StandardCharsets.UTF_8));
        }
    }

    static List<Alias> parse(String text) throws IOException {
        var lines = text.lines().toList();
        if (lines.isEmpty() || !lines.get(0).replace("\uFEFF", "").equals(HEADER))
            throw new IOException("Invalid SDK aliases header");
        var aliases = new ArrayList<Alias>();
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) continue;
            var fields = lines.get(i).split("\t", -1);
            if (fields.length != 4 || fields[0].isBlank() || fields[1].isBlank() || fields[2].isBlank())
                throw new IOException("Invalid SDK alias at line " + (i + 1));
            String parameters = String.join(", ", java.util.Arrays.stream(fields[3].split(",", -1))
                    .map(String::strip).toList());
            aliases.add(new Alias(fields[0], fields[1], fields[2], parameters));
        }
        return List.copyOf(aliases);
    }

    private record Key(String owner, String name, String parameters) {}

    static List<Entry> group(List<IrkutScientificTypedSdk.Function> functions, List<Alias> aliases) {
        var owners = new LinkedHashMap<String, Set<String>>();
        var index = new LinkedHashMap<Key, List<IrkutScientificTypedSdk.Function>>();
        var parent = new LinkedHashMap<IrkutScientificTypedSdk.Function, IrkutScientificTypedSdk.Function>();
        for (var f : functions) {
            String simple = f.owner().substring(f.owner().lastIndexOf('.') + 1);
            owners.computeIfAbsent(simple, k -> new LinkedHashSet<>()).add(f.owner());
            String params = String.join(", ", java.util.Arrays.stream(IrkutScientificWire.signature(f.descriptor()).parameterArray())
                    .map(Class::getTypeName).toList());
            index.computeIfAbsent(new Key(f.owner(), f.name(), params), k -> new ArrayList<>()).add(f);
            parent.put(f, f);
        }
        for (var alias : aliases) {
            var candidates = owners.getOrDefault(alias.owner(), Set.of());
            if (candidates.size() != 1) continue;
            String owner = candidates.iterator().next();
            var a = index.getOrDefault(new Key(owner, alias.original(), alias.parameters()), List.of());
            var b = index.getOrDefault(new Key(owner, alias.alternative(), alias.parameters()), List.of());
            if (a.size() != 1 || b.size() != 1) continue;
            var first = a.get(0);
            var second = b.get(0);
            if (!first.descriptor().equals(second.descriptor()) || !first.artifact().equals(second.artifact())) continue;
            parent.put(root(parent, second), root(parent, first));
        }
        var groups = new LinkedHashMap<IrkutScientificTypedSdk.Function, List<IrkutScientificTypedSdk.Function>>();
        for (var f : functions) groups.computeIfAbsent(root(parent, f), k -> new ArrayList<>()).add(f);
        var order = Comparator.<IrkutScientificTypedSdk.Function, Boolean>comparing(f -> !cyrillic(f.name()))
                .thenComparing(IrkutScientificTypedSdk.Function::name);
        return groups.values().stream().map(group -> {
            group.sort(order);
            return new Entry(group.get(0), group.stream().map(IrkutScientificTypedSdk.Function::name).distinct().toList());
        }).sorted(Comparator.comparing(Entry::toString)).toList();
    }

    private static IrkutScientificTypedSdk.Function root(
            Map<IrkutScientificTypedSdk.Function, IrkutScientificTypedSdk.Function> parent,
            IrkutScientificTypedSdk.Function value) {
        var current = value;
        while (!parent.get(current).equals(current)) current = parent.get(current);
        while (!value.equals(current)) {
            var next = parent.get(value);
            parent.put(value, current);
            value = next;
        }
        return current;
    }

    private static boolean cyrillic(String value) {
        return value.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC);
    }
}
