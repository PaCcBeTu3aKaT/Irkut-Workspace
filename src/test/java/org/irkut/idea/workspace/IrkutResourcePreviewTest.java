package org.irkut.idea.workspace;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class IrkutResourcePreviewTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void createsBoundedRasterPreviewAndThumbnail() throws Exception {
        Path project = temp.newFolder().toPath();
        Path assets = Files.createDirectories(project.resolve("assets"));
        Path file = assets.resolve("image.png");
        ImageIO.write(new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
        var result = IrkutResourcePreview.read(project, file);
        assertEquals(800, result.width());
        assertEquals(400, result.height());
        assertNotNull(result.image());
        assertTrue(result.image().getWidth() <= 320);
        assertTrue(result.image().getHeight() <= 200);
        assertTrue(result.thumbnail().getWidth() <= 22);
    }

    @Test public void textPreviewHandlesUtf8Boundary() throws Exception {
        Path project = temp.newFolder().toPath();
        Path assets = Files.createDirectories(project.resolve("assets"));
        Path file = assets.resolve("example.irkui");
        Files.writeString(file, "a".repeat(16383) + "ш" + "more");
        var result = IrkutResourcePreview.read(project, file);
        assertTrue(result.truncated());
        assertEquals("a".repeat(16383), result.text());
    }

    @Test public void binaryAndOutsideFilesAreNotDecoded() throws Exception {
        Path project = temp.newFolder().toPath();
        Path assets = Files.createDirectories(project.resolve("assets"));
        Path binary = assets.resolve("fake.json");
        Files.write(binary, new byte[]{0, 1, 2});
        assertTrue(IrkutResourcePreview.read(project, binary).text().isEmpty());
        Path outside = Files.writeString(project.resolve("outside.txt"), "outside");
        assertThrows(IOException.class, () -> IrkutResourcePreview.read(project, outside));
    }
}
