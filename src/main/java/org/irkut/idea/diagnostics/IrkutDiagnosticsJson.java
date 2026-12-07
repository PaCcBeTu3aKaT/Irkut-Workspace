package org.irkut.idea.diagnostics;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class IrkutDiagnosticsJson {
    private IrkutDiagnosticsJson() {
    }

    public static Result parse(String json) {
        if (json == null || json.length() > 1_000_000) {
            throw new IllegalArgumentException("Invalid diagnostics length");
        }
        Object parsed = new Reader(json).read();
        Map<?, ?> root = object(parsed);
        if (integer(root.get("schema_version")) != 1) {
            throw new IllegalArgumentException("Unsupported diagnostics schema");
        }
        if (!(root.get("success") instanceof Boolean success)) {
            throw new IllegalArgumentException("Missing diagnostics status");
        }
        if (!(root.get("diagnostics") instanceof List<?> items)) {
            throw new IllegalArgumentException("Missing diagnostics array");
        }
        List<Problem> problems = new ArrayList<>();
        for (Object item : items) {
            Map<?, ?> data = object(item);
            Map<?, ?> range = object(data.get("range"));
            String code = string(data.get("code"));
            String severity = string(data.get("severity"));
            String message = string(data.get("message"));
            String file = string(data.get("file"));
            int from = integer(range.get("start_byte"));
            int to = integer(range.get("end_byte"));
            if (code.isBlank() || message.isBlank() || file.isBlank() || from < 0 || to < from) {
                throw new IllegalArgumentException("Invalid diagnostic entry");
            }
            problems.add(new Problem(code, severity, message, file, from, to));
        }
        if (success && !problems.isEmpty()) {
            throw new IllegalArgumentException("Inconsistent diagnostics status");
        }
        return new Result(success, List.copyOf(problems));
    }

    public static Object parseMetadata(String json) {
        if (json == null || json.length() > 16_000_000) throw new IllegalArgumentException("Invalid metadata length");
        return new Reader(json).read();
    }

    private static Map<?, ?> object(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            throw new IllegalArgumentException("Expected JSON object");
        }
        return data;
    }

    private static String string(Object value) {
        if (!(value instanceof String result)) {
            throw new IllegalArgumentException("Expected JSON string");
        }
        return result;
    }

    private static int integer(Object value) {
        if (!(value instanceof Long result) || result < Integer.MIN_VALUE || result > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Expected integer");
        }
        return result.intValue();
    }

    public record Result(boolean success, List<Problem> problems) {
    }

    public record Problem(String code, String severity, String message, String file, int startByte, int endByte) {
    }

    private static final class Reader {
        private final String source;
        private int position;
        private int depth;

        private Reader(String source) {
            this.source = source;
        }

        private Object read() {
            skipSpace();
            Object result = value();
            skipSpace();
            if (position != source.length()) {
                throw invalid();
            }
            return result;
        }

        private Object value() {
            skipSpace();
            if (position == source.length() || depth > 32) {
                throw invalid();
            }
            char next = source.charAt(position);
            if (next == '{') {
                return object();
            }
            if (next == '[') {
                return array();
            }
            if (next == '"') {
                return quoted();
            }
            if (next == 't' && keyword("true")) {
                return true;
            }
            if (next == 'f' && keyword("false")) {
                return false;
            }
            if (next == 'n' && keyword("null")) {
                return null;
            }
            if (next == '-' || (next >= '0' && next <= '9')) {
                return number();
            }
            throw invalid();
        }

        private Map<String, Object> object() {
            depth++;
            expect('{');
            Map<String, Object> result = new LinkedHashMap<>();
            skipSpace();
            if (take('}')) {
                depth--;
                return result;
            }
            do {
                skipSpace();
                String key = quoted();
                skipSpace();
                expect(':');
                result.put(key, value());
                skipSpace();
                if (take('}')) {
                    depth--;
                    return result;
                }
                expect(',');
            } while (true);
        }

        private List<Object> array() {
            depth++;
            expect('[');
            List<Object> result = new ArrayList<>();
            skipSpace();
            if (take(']')) {
                depth--;
                return result;
            }
            do {
                result.add(value());
                skipSpace();
                if (take(']')) {
                    depth--;
                    return result;
                }
                expect(',');
            } while (true);
        }

        private String quoted() {
            expect('"');
            StringBuilder result = new StringBuilder();
            while (position < source.length()) {
                char next = source.charAt(position++);
                if (next == '"') {
                    return result.toString();
                }
                if (next == '\\') {
                    if (position >= source.length()) {
                        throw invalid();
                    }
                    char escape = source.charAt(position++);
                    switch (escape) {
                        case '"', '\\', '/' -> result.append(escape);
                        case 'b' -> result.append('\b');
                        case 'f' -> result.append('\f');
                        case 'n' -> result.append('\n');
                        case 'r' -> result.append('\r');
                        case 't' -> result.append('\t');
                        case 'u' -> {
                            if (position + 4 > source.length()) {
                                throw invalid();
                            }
                            String hex = source.substring(position, position + 4);
                            try {
                                result.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException ex) {
                                throw invalid();
                            }
                            position += 4;
                        }
                        default -> throw invalid();
                    }
                } else {
                    if (next < 32) {
                        throw invalid();
                    }
                    result.append(next);
                }
            }
            throw invalid();
        }

        private Long number() {
            int start = position;
            if (take('-') && position >= source.length()) {
                throw invalid();
            }
            if (take('0')) {
                if (position < source.length() && Character.isDigit(source.charAt(position))) {
                    throw invalid();
                }
            } else {
                if (position >= source.length() || source.charAt(position) < '1' || source.charAt(position) > '9') {
                    throw invalid();
                }
                while (position < source.length() && source.charAt(position) >= '0' && source.charAt(position) <= '9') {
                    position++;
                }
            }
            if (position < source.length() && (source.charAt(position) == '.' || source.charAt(position) == 'e' || source.charAt(position) == 'E')) {
                throw invalid();
            }
            try {
                return Long.parseLong(source.substring(start, position));
            } catch (NumberFormatException ex) {
                throw invalid();
            }
        }

        private boolean keyword(String value) {
            if (source.startsWith(value, position)) {
                position += value.length();
                return true;
            }
            return false;
        }

        private void skipSpace() {
            while (position < source.length()) {
                char next = source.charAt(position);
                if (next != ' ' && next != '\n' && next != '\r' && next != '\t') {
                    return;
                }
                position++;
            }
        }

        private void expect(char character) {
            if (!take(character)) {
                throw invalid();
            }
        }

        private boolean take(char character) {
            if (position < source.length() && source.charAt(position) == character) {
                position++;
                return true;
            }
            return false;
        }

        private IllegalArgumentException invalid() {
            return new IllegalArgumentException("Invalid JSON at character " + position);
        }
    }
}
