package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class IrkutScientificTypedSdk {
    record Function(String owner, String name, String descriptor, Path artifact, boolean instance) {
        Function(String owner, String name, String descriptor, Path artifact) {
            this(owner, name, descriptor, artifact, false);
        }
        @Override public String toString() { return owner + "." + name + descriptor; }
    }

    private IrkutScientificTypedSdk() {}

    static List<Function> functions(IrkutSdkCatalog.Catalog catalog) {
        var result = new ArrayList<Function>();
        for (var type : catalog.types().values()) {
            if (!type.qualifiedName().startsWith("иркут.") || !catalog.artifacts().contains(type.artifact())
                    || type.qualifiedName().startsWith("иркут.наука.внутреннее.")) continue;
            for (var member : type.members()) {
                if (!member.kind().equals("method") || member.name().startsWith("<") ||
                        (!member.isStatic() && !IrkutScientificWire.adapted(type.qualifiedName()))) continue;
                try {
                    IrkutScientificWire.inputSignature(type.qualifiedName(), member.descriptor(), !member.isStatic());
                    result.add(new Function(type.qualifiedName(), member.name(), member.descriptor(), type.artifact(), !member.isStatic()));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return result.stream().distinct().sorted(Comparator.comparing(Function::toString)).toList();
    }

    static IrkutScientificSession openSession(Function function, IrkutSdkCatalog.Catalog catalog, String configuredJava)
            throws IOException, InterruptedException {
        return IrkutScientificSession.open(function, catalog, configuredJava);
    }

    static Object invoke(Function function, IrkutSdkCatalog.Catalog catalog, String configuredJava,
                         Object... arguments) throws IOException, InterruptedException {
        if (!functions(catalog).contains(function)) throw new IllegalArgumentException("Unsupported SDK function");
        if (arguments.length != IrkutScientificWire.inputSignature(function.owner(), function.descriptor(), function.instance()).parameterCount())
            throw new IllegalArgumentException("Invalid argument count");
        try (var session = openSession(function, catalog, configuredJava)) {
            return session.invoke(function, arguments);
        }
    }
}
