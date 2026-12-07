package org.irkut.idea.color;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

final class IrkutColorHistory {
    static final int LIMIT = 20;

    private IrkutColorHistory() {}

    static Color withAlpha(Color rgb, int alpha) {
        return new Color(rgb.getRed(), rgb.getGreen(), rgb.getBlue(), alpha);
    }

    static String hex(Color color) {
        return String.format(Locale.ROOT, "%02X%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
    }

    static List<Color> remember(List<Color> history, Color color) {
        var result = new ArrayList<Color>();
        result.add(color);
        for (Color previous : history) {
            if (result.size() == LIMIT) break;
            if (!result.contains(previous)) result.add(previous);
        }
        return List.copyOf(result);
    }

    static String encode(List<Color> history) {
        var out = new StringJoiner(",");
        for (int i = 0; i < Math.min(LIMIT, history.size()); i++) out.add(hex(history.get(i)));
        return out.toString();
    }

    static List<Color> decode(String value) {
        if (value == null || value.length() > 4096) return List.of();
        var result = new ArrayList<Color>();
        for (String token : value.split(",")) {
            if (result.size() == LIMIT) break;
            if (!token.matches("[0-9a-fA-F]{8}")) continue;
            long rgba = Long.parseLong(token, 16);
            Color color = new Color((int)(rgba >>> 24), (int)(rgba >>> 16) & 255, (int)(rgba >>> 8) & 255, (int)rgba & 255);
            if (!result.contains(color)) result.add(color);
        }
        return List.copyOf(result);
    }

    static List<Color> decodeLegacy(String value) {
        if (value == null || value.length() > 4096) return List.of();
        List<Color> result = List.of();
        for (String token : value.split(",,,")) {
            var channels = token.split("-", -1);
            if (channels.length != 4) continue;
            try {
                var color = new Color(Integer.parseInt(channels[0]), Integer.parseInt(channels[1]), Integer.parseInt(channels[2]), Integer.parseInt(channels[3]));
                result = remember(result, color);
            } catch (IllegalArgumentException ignored) {}
        }
        return result;
    }
}
