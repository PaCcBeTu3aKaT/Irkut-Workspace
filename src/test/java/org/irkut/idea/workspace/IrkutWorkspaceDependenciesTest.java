package org.irkut.idea.workspace;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class IrkutWorkspaceDependenciesTest {
    @Test public void addReplaceRemovePreservesUserCode() {
        String source = "plugins { id(\"org.irkut.jvm\") }\n";
        String added = IrkutWorkspaceDependencies.add(source, "org.example:demo:1.0");
        assertTrue(added.startsWith(source));
        assertEquals(List.of("org.example:demo:1.0"), IrkutWorkspaceDependencies.entries(added));
        assertEquals(added, IrkutWorkspaceDependencies.add(added, "org.example:demo:1.0"));
        String updated = IrkutWorkspaceDependencies.add(added, "org.example:demo:2.0");
        assertEquals(List.of("org.example:demo:2.0"), IrkutWorkspaceDependencies.entries(updated));
        String removed = IrkutWorkspaceDependencies.remove(updated, "org.example:demo:2.0");
        assertTrue(removed.startsWith(source));
        assertTrue(IrkutWorkspaceDependencies.entries(removed).isEmpty());
    }

    @Test public void refusesInjectionAndDuplicateManualDeclarations() {
        String source = "dependencies { implementation(\"org.example:demo:1.0\") }\n";
        assertThrows(IllegalArgumentException.class, () -> IrkutWorkspaceDependencies.add(source, "org.example:demo:2.0"));
        assertThrows(IllegalArgumentException.class, () -> IrkutWorkspaceDependencies.add(source, "a:b:1\")\nprintln(\"x"));
    }

    @Test public void refusesCustomCodeInsideManagedBlock() {
        String source = "// Irkut Workspace dependencies: begin\ndependencies {\n    custom()\n}\n// Irkut Workspace dependencies: end\n";
        assertThrows(IllegalArgumentException.class, () -> IrkutWorkspaceDependencies.add(source, "a:b:1"));
    }

    @Test public void preservesWindowsLineEndings() {
        String source = "plugins { }\r\n";
        String result = IrkutWorkspaceDependencies.add(source, "a:b:1");
        assertFalse(result.replace("\r\n", "").contains("\n"));
        assertEquals(List.of("a:b:1"), IrkutWorkspaceDependencies.entries(result));
    }
}
