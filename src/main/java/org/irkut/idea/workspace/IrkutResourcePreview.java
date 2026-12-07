package org.irkut.idea.workspace;

import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

public final class IrkutResourcePreview {
    private static final long IMAGE_BYTES = 64L * 1024 * 1024;
    private static final long IMAGE_PIXELS = 32_000_000;
    private static final int TEXT_BYTES = 16_384;
    public record Result(IrkutResourceIndex.Kind kind, long size, int width, int height,
                         BufferedImage image, BufferedImage thumbnail, String text, boolean truncated, boolean limited) {}

    private IrkutResourcePreview() {}

    public static Result read(Path project, Path file) throws IOException {
        Path path = file.toAbsolutePath().normalize();
        if (path.getParent() == null) throw new IOException("Invalid resource path");
        IrkutWorkspaceResources.destination(project, path.getParent());
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular resource file");
        long size = Files.size(path);
        String name = path.getFileName().toString();
        var kind = IrkutResourceIndex.kind(name);
        if (kind == IrkutResourceIndex.Kind.IMAGE) {
            if (size > IMAGE_BYTES) return metadata(kind, size, true);
            try (var input = new FileImageInputStream(path.toFile())) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) return metadata(kind, size, false);
                var reader = readers.next();
                try {
                    reader.setInput(input, true, true);
                    int width = reader.getWidth(0), height = reader.getHeight(0);
                    if (width <= 0 || height <= 0 || (long) width * height > IMAGE_PIXELS)
                        return new Result(kind, size, width, height, null, null, "", false, true);
                    var param = reader.getDefaultReadParam();
                    int step = Math.max(1, (int) Math.ceil(Math.max(width / 320.0, height / 200.0)));
                    param.setSourceSubsampling(step, step, 0, 0);
                    var sampled = reader.read(0, param);
                    if (sampled == null) return metadata(kind, size, false);
                    var preview = scale(sampled, 320, 200);
                    return new Result(kind, size, width, height, preview, scale(preview, 22, 22), "", false, false);
                } finally {
                    reader.dispose();
                }
            }
        }
        if (IrkutResourceIndex.textPreview(name)) {
            byte[] bytes;
            try (var input = Files.newInputStream(path)) { bytes = input.readNBytes(TEXT_BYTES + 1); }
            boolean truncated = bytes.length > TEXT_BYTES;
            int length = Math.min(bytes.length, TEXT_BYTES);
            if (truncated && (bytes[length] & 0xC0) == 0x80) {
                while (length > 0 && (bytes[length] & 0xC0) == 0x80) length--;
            }
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes, 0, length)).toString();
            } catch (java.nio.charset.CharacterCodingException error) { return metadata(kind, size, false); }
            if (text.codePoints().anyMatch(c -> c == 0 || c < 32 && c != '\n' && c != '\r' && c != '\t'))
                return metadata(kind, size, false);
            return new Result(kind, size, 0, 0, null, null, text, truncated, false);
        }
        return metadata(kind, size, false);
    }

    private static Result metadata(IrkutResourceIndex.Kind kind, long size, boolean limited) {
        return new Result(kind, size, 0, 0, null, null, "", false, limited);
    }

    private static BufferedImage scale(BufferedImage source, int maxWidth, int maxHeight) {
        double ratio = Math.min(1.0, Math.min((double)maxWidth / source.getWidth(), (double)maxHeight / source.getHeight()));
        int width = Math.max(1, (int)Math.round(source.getWidth() * ratio));
        int height = Math.max(1, (int)Math.round(source.getHeight() * ratio));
        var target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally { graphics.dispose(); }
        return target;
    }
}
