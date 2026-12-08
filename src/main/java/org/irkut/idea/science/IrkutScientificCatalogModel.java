package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class IrkutScientificCatalogModel {
    enum Scope { ALL, MATH, PHYSICS }
    enum Support { READY, INSTANCE, SIGNATURE }
    record Entry(IrkutScientificTypedSdk.Function function, List<String> names, Support support, Scope scope) {
        Entry { names = List.copyOf(names); }
        String label() {
            String owner = function.owner();
            return owner.substring(owner.lastIndexOf('.') + 1) + "." + function.name()
                    + (names.size() > 1 ? " (" + String.join(", ", names.subList(1, names.size())) + ")" : "")
                    + " " + function.descriptor();
        }
    }

    private IrkutScientificCatalogModel() {}

    static Scope scope(String owner) {
        if (owner.startsWith("иркут.математика.")) return Scope.MATH;
        if (owner.startsWith("иркут.физика.")) return Scope.PHYSICS;
        return Scope.ALL;
    }

    static List<Entry> build(IrkutSdkCatalog.Catalog catalog, List<IrkutScientificAliases.Alias> aliases) {
        var supported = new ArrayList<IrkutScientificTypedSdk.Function>();
        var result = new ArrayList<Entry>();
        for (var type : catalog.types().values()) {
            Scope scope = scope(type.qualifiedName());
            if (scope == Scope.ALL || type.qualifiedName().contains(".внутреннее.") ||
                    !catalog.artifacts().contains(type.artifact())) continue;
            for (var member : type.members()) {
                if (!member.kind().equals("method") || member.name().startsWith("<")) continue;
                var function = new IrkutScientificTypedSdk.Function(type.qualifiedName(), member.name(),
                        member.descriptor(), type.artifact(), !member.isStatic());
                Support support = member.isStatic() || IrkutScientificWire.adapted(type.qualifiedName()) ? Support.READY : Support.INSTANCE;
                if (support == Support.READY) {
                    try { IrkutScientificWire.inputSignature(type.qualifiedName(), member.descriptor(), !member.isStatic()); }
                    catch (IllegalArgumentException ex) { support = Support.SIGNATURE; }
                }
                if (support == Support.READY) supported.add(function);
                else result.add(new Entry(function, List.of(member.name()), support, scope));
            }
        }
        for (var entry : IrkutScientificAliases.group(supported.stream().distinct().toList(), aliases))
            result.add(new Entry(entry.function(), entry.names(), Support.READY, scope(entry.function().owner())));
        return result.stream().distinct().sorted(Comparator.comparing(Entry::label)).toList();
    }

    static List<Entry> search(List<Entry> entries, Scope scope, boolean readyOnly, String query) {
        var words = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return entries.stream().filter(e -> scope == Scope.ALL || scope == e.scope())
                .filter(e -> !readyOnly || e.support() == Support.READY)
                .filter(e -> {
                    String target = (e.function().owner() + " " + String.join(" ", e.names()) + " "
                            + e.function().descriptor()).toLowerCase(Locale.ROOT);
                    for (String word : words) if (!target.contains(word)) return false;
                    return true;
                }).toList();
    }
}
