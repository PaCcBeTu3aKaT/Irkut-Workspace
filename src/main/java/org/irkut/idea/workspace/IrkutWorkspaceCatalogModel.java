package org.irkut.idea.workspace;

import org.irkut.idea.sdk.IrkutSdkCatalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public final class IrkutWorkspaceCatalogModel {
    public record PackageGroup(String name, List<IrkutSdkCatalog.Type> types) {
        public PackageGroup { types = List.copyOf(types); }
    }

    private IrkutWorkspaceCatalogModel() {}

    public static List<PackageGroup> search(IrkutSdkCatalog.Catalog catalog, String query) {
        String[] words = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        Map<String, List<IrkutSdkCatalog.Type>> groups = new TreeMap<>();
        for (var type : catalog.types().values()) {
            String name = type.qualifiedName().toLowerCase(Locale.ROOT);
            boolean direct = containsWords(name, words);
            if (!direct && type.members().stream().noneMatch(member ->
                    containsWords(name + " " + signature(type, member).toLowerCase(Locale.ROOT), words))) continue;
            groups.computeIfAbsent(type.packageName(), key -> new ArrayList<>()).add(type);
        }
        var result = new ArrayList<PackageGroup>();
        groups.forEach((name, types) -> {
            types.sort(Comparator.comparing(IrkutSdkCatalog.Type::name).thenComparing(IrkutSdkCatalog.Type::qualifiedName));
            result.add(new PackageGroup(name, types));
        });
        return List.copyOf(result);
    }

    private static boolean containsWords(String value, String[] words) {
        for (String word : words) if (!value.contains(word)) return false;
        return true;
    }

    public static List<String> signatures(IrkutSdkCatalog.Type type) {
        return type.members().stream().map(member -> signature(type, member)).distinct().sorted().toList();
    }

    public static String signature(IrkutSdkCatalog.Type type, IrkutSdkCatalog.Member member) {
        boolean constructor = member.name().equals("<init>") || member.kind().equalsIgnoreCase("constructor");
        String name = constructor ? type.name() : member.name();
        String prefix = member.isStatic() ? "static " : "";
        try {
            var descriptor = new Descriptor(member.descriptor());
            if (member.descriptor().startsWith("(")) {
                var parameters = descriptor.parameters();
                String result = descriptor.type();
                descriptor.requireEnd();
                if (member.parameters().size() == parameters.size() && member.parameters().stream().noneMatch(String::isBlank))
                    parameters = member.parameters();
                if (!member.result().isBlank()) result = member.result();
                return prefix + name + "(" + String.join(", ", parameters) + ")" + (constructor ? "" : ": " + result);
            }
            String result = descriptor.type();
            descriptor.requireEnd();
            return prefix + name + ": " + (member.result().isBlank() ? result : member.result());
        } catch (IllegalArgumentException ex) {
            if (member.kind().equalsIgnoreCase("field"))
                return prefix + name + (member.result().isBlank() ? "" : ": " + member.result());
            return prefix + name + "(" + String.join(", ", member.parameters()) + ")"
                    + (constructor || member.result().isBlank() ? "" : ": " + member.result())
                    + (member.descriptor().isBlank() ? "" : " [" + member.descriptor() + "]");
        }
    }

    private static final class Descriptor {
        private final String value;
        private int offset;
        Descriptor(String value) { this.value = value; }
        private char next() {
            if (offset >= value.length()) throw new IllegalArgumentException("Invalid JVM descriptor");
            return value.charAt(offset++);
        }
        List<String> parameters() {
            if (next() != '(') throw new IllegalArgumentException("Invalid method descriptor");
            var result = new ArrayList<String>();
            while (offset < value.length() && value.charAt(offset) != ')') result.add(type());
            if (next() != ')') throw new IllegalArgumentException("Invalid method descriptor");
            return List.copyOf(result);
        }
        String type() {
            int dimensions = 0;
            char token = next();
            while (token == '[') {
                dimensions++;
                token = next();
            }
            String name = switch (token) {
                case 'B' -> "byte";
                case 'C' -> "char";
                case 'D' -> "double";
                case 'F' -> "float";
                case 'I' -> "int";
                case 'J' -> "long";
                case 'S' -> "short";
                case 'Z' -> "boolean";
                case 'V' -> "void";
                case 'L' -> {
                    int end = value.indexOf(';', offset);
                    if (end < 0 || end == offset) throw new IllegalArgumentException("Invalid object descriptor");
                    String result = value.substring(offset, end).replace('/', '.');
                    offset = end + 1;
                    yield result;
                }
                default -> throw new IllegalArgumentException("Invalid JVM type");
            };
            return name + "[]".repeat(dimensions);
        }
        void requireEnd() {
            if (offset != value.length()) throw new IllegalArgumentException("Trailing descriptor data");
        }
    }
}
