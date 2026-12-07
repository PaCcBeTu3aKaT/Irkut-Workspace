package org.irkut.idea.workspace;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.*;

public class IrkutWorkspaceResourcesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void copiesBinaryAndCreatesCyrillicFolder() throws IOException {
        Path project = temp.newFolder().toPath();
        Path root = Files.createDirectories(project.resolve("src/main/resources"));
        Path folder = IrkutWorkspaceResources.createFolder(project, root, "текстуры");
        byte[] content = {0, 1, -1, 42};
        Path source = temp.newFile("example.png").toPath();
        Files.write(source, content);
        assertEquals(List.of(folder.resolve("example.png")), IrkutWorkspaceResources.copyFiles(project, folder, List.of(source)));
        assertArrayEquals(content, Files.readAllBytes(folder.resolve("example.png")));
    }

    @Test public void refusesOverwriteAndOutOfTreeDestination() throws IOException {
        Path project = temp.newFolder().toPath();
        Path root = Files.createDirectories(project.resolve("assets"));
        Path a = temp.newFile("a.png").toPath(), b = temp.newFile("b.png").toPath();
        Files.writeString(root.resolve("b.png"), "original");
        assertThrows(IOException.class, () -> IrkutWorkspaceResources.copyFiles(project, root, List.of(a, b)));
        assertFalse(Files.exists(root.resolve("a.png")));
        assertEquals("original", Files.readString(root.resolve("b.png")));
        assertThrows(IOException.class, () -> IrkutWorkspaceResources.copyFiles(project, project, List.of(a)));
    }

    @Test public void rejectsUnsafeNames() throws IOException {
        Path project = temp.newFolder().toPath();
        Path root = Files.createDirectories(project.resolve("resources"));
        for (String name : List.of("../outside", "a/b", "NUL", ".", "test:bad"))
            assertThrows(IllegalArgumentException.class, () -> IrkutWorkspaceResources.createFolder(project, root, name));
    }
}
