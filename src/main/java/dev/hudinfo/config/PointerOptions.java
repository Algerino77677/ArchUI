package dev.hudinfo.config;

import com.google.gson.JsonObject;
import dev.hudinfo.vanilla.StatusOptions;
import java.util.Set;

public record PointerOptions(Shape shape, String color, String friendly, String hostile,
                             boolean contextual, double size, double thickness, double gap,
                             double opacity, boolean outline, String neutral, String player, String block,
                             String hover, String pressed, boolean visible, boolean contextMarks) {
    public static final String CROSSHAIR = "crosshair";
    public static final String CURSOR = "gui_cursor";
    public static final Set<String> IDS = Set.of(CROSSHAIR, CURSOR);
    public static final Set<String> THEME = Set.of("color", "friendly", "hostile", "neutral", "player", "block", "hover", "pressed", "opacity", "outline");
    public static final Set<String> LAYOUT = Set.of("size", "thickness", "gap", "visible");
    public static final Set<String> BEHAVIOR = Set.of("shape", "contextual", "contextMarks");
    public enum Shape { VANILLA, CROSS, T, DOT, ARROW, DIAMOND, RING }

    public static JsonObject section(HudConfig config, String id) {
        return config.vanillaHud instanceof JsonObject root ? StatusOptions.child(root, id) : null;
    }

    public static JsonObject edit(HudConfig config, String id) {
        if (!(config.vanillaHud instanceof JsonObject)) config.vanillaHud = new JsonObject();
        var root = config.vanillaHud.getAsJsonObject();
        var value = section(config, id);
        if (value == null) {
            value = new JsonObject();
            root.add(id, value);
        }
        return value;
    }

    public static PointerOptions read(HudConfig config, String id) {
        var json = section(config, id);
        Shape shape = Shape.VANILLA;
        try {
            shape = Shape.valueOf(json.get("shape").getAsString());
        } catch (RuntimeException ignored) {}
        if (!shapes(id).contains(shape)) shape = Shape.VANILLA;
        return new PointerOptions(shape, color(json, "color", "FFFFFF"), color(json, "friendly", "7EE787"),
            color(json, "hostile", "FF6868"), flag(json, "contextual", false), number(json, "size", 1, .5, 2),
            number(json, "thickness", 1, 1, 3), number(json, "gap", 2, 0, 4),
            number(json, "opacity", 1, 0, 1), flag(json, "outline", true),
            color(json,"neutral","FFFFFF"),color(json,"player","7EC8FF"),color(json,"block","FFD479"),
            color(json,"hover","CDA6FF"),color(json,"pressed","A874FF"),flag(json,"visible",true)&&flag(json,"enabled",true),flag(json,"contextMarks",true));
    }

    public static java.util.List<Shape> shapes(String id) {
        return id.equals(CROSSHAIR) ? CrosshairShapes.VALUES : CursorShapes.VALUES;
    }

    private static final class CrosshairShapes {
        static final java.util.List<Shape> VALUES = java.util.List.of(Shape.VANILLA, Shape.CROSS, Shape.T, Shape.DOT, Shape.RING);
    }
    private static final class CursorShapes {
        static final java.util.List<Shape> VALUES = java.util.List.of(Shape.VANILLA, Shape.ARROW, Shape.DIAMOND, Shape.RING, Shape.DOT);
    }

    private static boolean flag(JsonObject data, String key, boolean fallback) {
        return data != null && data.has(key) && data.get(key).isJsonPrimitive() && data.getAsJsonPrimitive(key).isBoolean()
            ? data.get(key).getAsBoolean() : fallback;
    }

    private static double number(JsonObject data, String key, double fallback, double min, double max) {
        try { double v = data.get(key).getAsDouble(); return Double.isFinite(v) ? Math.clamp(v, min, max) : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static String color(JsonObject data, String key, String fallback) {
        try {
            String color = data.get(key).getAsString().toUpperCase(java.util.Locale.ROOT);
            return color.matches("[0-9A-F]{6}") ? color : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    public static final class Cache {
        private HudConfig config;
        private PointerOptions crosshair;
        private PointerOptions cursor;

        public PointerOptions get(HudConfig next, String id) {
            if (config != next) {
                config = next;
                crosshair = read(next, CROSSHAIR);
                cursor = read(next, CURSOR);
            }
            return id.equals(CROSSHAIR) ? crosshair : cursor;
        }
    }
}
