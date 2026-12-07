package org.irkut.idea.workspace;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class IrkutResourceIndexTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void searchByPathAndKindAcrossResourceRoots() throws Exception {
        Path project = temp.newFolder().toPath();
        Path textures = Files.createDirectories(project.resolve("src/main/resources/текстуры"));
        Files.writeString(textures.resolve("Герой.PNG"), "");
        Files.writeString(textures.resolve("Герой.svg"), "");
        Path assets = Files.createDirectories(project.resolve("assets"));
        Files.writeString(assets.resolve("scene.glb"), "");
        Files.writeString(project.resolve("outside.png"), "");
        Files.writeString(Files.createDirectory(assets.resolve(".hidden")).resolve("hidden.png"), "");
        var result = IrkutResourceIndex.search(project, "ТЕКСТУРЫ герой", IrkutResourceIndex.Kind.IMAGE, 100);
        assertEquals(1, result.entries().size());
        assertEquals("src/main/resources/текстуры/Герой.PNG", result.entries().getFirst().relative());
        assertEquals(1, IrkutResourceIndex.search(project, "", IrkutResourceIndex.Kind.MODEL, 100).entries().size());
        assertEquals(3, IrkutResourceIndex.search(project, "", IrkutResourceIndex.Kind.ALL, 100).entries().size());
    }

    @Test public void reportsLimitOnlyWhenMoreMatchesExist() throws Exception {
        Path project = temp.newFolder().toPath();
        Path assets = Files.createDirectories(project.resolve("assets"));
        Files.writeString(assets.resolve("a.txt"), "");
        assertFalse(IrkutResourceIndex.search(project, "", IrkutResourceIndex.Kind.ALL, 1).truncated());
        Files.writeString(assets.resolve("b.txt"), "");
        assertTrue(IrkutResourceIndex.search(project, "", IrkutResourceIndex.Kind.ALL, 1).truncated());
    }
}
