package org.irkut.idea.diagnostics;

public final class IrkutUtf8Ranges {
    private IrkutUtf8Ranges() {
    }

    public static Range fromBytes(String text, int startByte, int endByte) {
        if (text.isEmpty() || startByte < 0 || endByte < startByte) {
            return null;
        }
        int byteOffset = 0;
        int start = -1;
        int end = -1;
        for (int index = 0; index < text.length();) {
            int codePoint = text.codePointAt(index);
            int charLength = Character.charCount(codePoint);
            int byteLength = utf8Length(codePoint);
            int nextByte = byteOffset + byteLength;
            if (start < 0 && startByte < nextByte) {
                start = index;
            }
            if (end < 0 && endByte <= nextByte) {
                end = index + charLength;
            }
            index += charLength;
            byteOffset = nextByte;
        }
        if (startByte > byteOffset || endByte > byteOffset) {
            return null;
        }
        if (start < 0) {
            start = text.length() - Character.charCount(text.codePointBefore(text.length()));
        }
        if (end < 0) {
            end = text.length();
        }
        if (end <= start) {
            end = Math.min(text.length(), start + Character.charCount(text.codePointAt(start)));
        }
        return new Range(start, end);
    }

    private static int utf8Length(int codePoint) {
        if (codePoint <= 0x7f || codePoint >= 0xd800 && codePoint <= 0xdfff) {
            return 1;
        }
        if (codePoint <= 0x7ff) {
            return 2;
        }
        if (codePoint <= 0xffff) {
            return 3;
        }
        return 4;
    }

    public record Range(int start, int end) {
        public Range {
            if (start < 0 || end <= start) {
                throw new IllegalArgumentException("Invalid source range");
            }
        }
    }
}
