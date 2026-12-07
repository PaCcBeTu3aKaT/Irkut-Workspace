package org.irkut.idea.types;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public record IrkutType(String name, List<IrkutType> arguments, boolean nullable) {
    public IrkutType { arguments = List.copyOf(arguments); }
    public IrkutType(String name) { this(name, List.of(), false); }
    public IrkutType optional() { return nullable ? this : new IrkutType(name, arguments, true); }
    public IrkutType required() { return nullable ? new IrkutType(name, arguments, false) : this; }
    public IrkutType substitute(Map<String, IrkutType> bindings) {
        IrkutType bound = arguments.isEmpty() ? bindings.get(name) : null;
        if (bound != null) return nullable ? bound.optional() : bound;
        return new IrkutType(name, arguments.stream().map(t -> t.substitute(bindings)).toList(), nullable);
    }
    @Override public String toString() {
        return name + (arguments.isEmpty() ? "" : arguments.stream().map(IrkutType::toString)
                .collect(Collectors.joining(", ", "<", ">"))) + (nullable ? "?" : "");
    }
}
