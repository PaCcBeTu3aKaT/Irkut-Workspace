package org.irkut.idea.color;

import java.util.Set;

final class IrkutColorRegistry {
    static final String GDX = "com.badlogic.gdx.graphics.Color";
    static final String FX = "javafx.scene.paint.Color";
    static final String AWT = "java.awt.Color";
    static final Set<String> RENDERERS = Set.of("com.badlogic.gdx.graphics.g2d.Batch", "com.badlogic.gdx.graphics.g2d.SpriteBatch", "com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch", "com.badlogic.gdx.graphics.g2d.CpuSpriteBatch", "com.badlogic.gdx.graphics.glutils.ShapeRenderer");
    enum Form { GDX_RGBA, GDX_HEX, FX_RGB, FX_COLOR, FX_NEW, FX_HSB, FX_WEB, AWT_NEW }

    static boolean known(String owner) { return GDX.equals(owner) || FX.equals(owner) || AWT.equals(owner) || owner != null && RENDERERS.contains(owner); }

    static Form constructor(String owner) {
        if (GDX.equals(owner)) return Form.GDX_RGBA;
        if (FX.equals(owner)) return Form.FX_NEW;
        if (AWT.equals(owner)) return Form.AWT_NEW;
        return null;
    }
    static Form method(String owner, String name, boolean instance) {
        if (owner == null) return null;
        if (instance) return name.equals("setColor") && RENDERERS.contains(owner) ? Form.GDX_RGBA : GDX.equals(owner) && name.equals("set") ? Form.GDX_RGBA : null;
        if (GDX.equals(owner) && name.equals("valueOf")) return Form.GDX_HEX;
        if (!FX.equals(owner)) return null;
        return switch (name) {
            case "rgb" -> Form.FX_RGB;
            case "color" -> Form.FX_COLOR;
            case "hsb" -> Form.FX_HSB;
            case "web", "valueOf" -> Form.FX_WEB;
            default -> null;
        };
    }
}
