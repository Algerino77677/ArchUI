package dev.hudinfo.config;

import com.google.gson.JsonObject;

public record EffectOptions(Mode mode, boolean showHud, boolean showNames, boolean showLevels,
        boolean showTimers, boolean showIcons, boolean showDurationBars, Sort sorting, boolean groupByCategory,
        Direction direction, int columns, int spacing, int maximumVisible, int warningThreshold,
        boolean expirationWarning, boolean hideVanillaIcons) {
    public enum Mode { MINIMAL, COMPACT, DETAILED }
    public enum Sort { NAME, DURATION, CATEGORY, REGISTRY }
    public enum Direction { HORIZONTAL, VERTICAL }
    public static final String[] TOGGLES = {"showHud", "showNames", "showLevels", "showTimers", "showIcons",
        "showDurationBars", "groupByCategory", "expirationWarning", "hideVanillaIcons"};
    public static EffectOptions defaults() { return read(null); }
    public static EffectOptions read(JsonObject json) {
        return new EffectOptions(choice(json, "displayMode", Mode.COMPACT), bool(json, "showHud", true),
            bool(json, "showNames", true), bool(json, "showLevels", true), bool(json, "showTimers", true),
            bool(json, "showIcons", true), bool(json, "showDurationBars", false), choice(json, "sorting", Sort.CATEGORY),
            bool(json, "groupByCategory", false), choice(json, "direction", Direction.VERTICAL),
            number(json, "columns", 1, 1, 8), number(json, "spacing", 4, 0, 16), number(json, "maximumVisible", 12, 1, 32),
            number(json, "warningThreshold", 10, 1, 120), bool(json, "expirationWarning", false), bool(json, "hideVanillaIcons", false));
    }
    private static boolean bool(JsonObject j, String key, boolean fallback) {
        return j != null && j.has(key) && j.get(key).isJsonPrimitive() && j.getAsJsonPrimitive(key).isBoolean() ? j.get(key).getAsBoolean() : fallback;
    }
    private static int number(JsonObject j, String key, int fallback, int min, int max) {
        try { return j.get(key).isJsonPrimitive() && j.getAsJsonPrimitive(key).isNumber()
            ? (int) HudConfig.clamp(j.get(key).getAsDouble(), min, max, fallback) : fallback; }
        catch (RuntimeException ex) { return fallback; }
    }
    private static <T extends Enum<T>> T choice(JsonObject j, String key, T fallback) {
        try { return Enum.valueOf(fallback.getDeclaringClass(), j.get(key).getAsString()); }
        catch (RuntimeException ex) { return fallback; }
    }
    public boolean hasFields() {
        return showIcons || showTimers || mode != Mode.MINIMAL && showLevels || mode != Mode.MINIMAL && showNames || mode == Mode.DETAILED && showDurationBars;
    }
    public JsonObject write(JsonObject previous) {
        var j = previous == null ? new JsonObject() : previous.deepCopy();
        boolean[] flags = {showHud, showNames, showLevels, showTimers, showIcons, showDurationBars, groupByCategory, expirationWarning, hideVanillaIcons};
        for (int i=0;i<TOGGLES.length;i++) j.addProperty(TOGGLES[i], flags[i]);
        j.addProperty("displayMode", mode.name()); j.addProperty("sorting", sorting.name()); j.addProperty("direction", direction.name());
        j.addProperty("columns", columns); j.addProperty("spacing", spacing); j.addProperty("maximumVisible", maximumVisible); j.addProperty("warningThreshold", warningThreshold);
        return j;
    }
}
