package dev.hudinfo.config;

import com.google.gson.JsonObject;

/** Additive settings stored in the existing entity_info module. */
public record EntityOptions(double maximumDistance, boolean showPlayers, boolean showHostile,
        boolean showPassive, boolean showName, boolean showWhileTargeting, double hideDelay,
        Mode mode, boolean showHealthBar, boolean showNumericHp, boolean showArmor,
        boolean showToughness, boolean showDistance, boolean showAbsorption, boolean showEntityType,
        boolean extendedAttributes, boolean showTargetEffects, boolean showEntityHead) {
    public enum Mode { COMPACT, DETAILED, COMPARISON_AWARE }
    public static final String[] TOGGLES = {"showPlayers", "showHostile", "showPassive", "showName",
        "showWhileTargeting", "showHealthBar", "showNumericHp", "showArmor", "showToughness",
        "showDistance", "showAbsorption", "showEntityType", "showEntityHead"};
    public static final String[] OPTIONAL_TOGGLES = {"extendedAttributes", "showTargetEffects"};
    public static EntityOptions defaults() { return read(new JsonObject()); }
    public static EntityOptions read(JsonObject json) {
        Mode mode;
        try { mode = Mode.valueOf(json.get("displayMode").getAsString()); }
        catch (RuntimeException ex) { mode = Mode.COMPACT; }
        // Retain the legacy enum and its saved key. Pair comparison no longer owns a display mode.
        if (mode == Mode.COMPARISON_AWARE) mode = Mode.COMPACT;
        return new EntityOptions(number(json, "maximumDistance", 16, 1, 64),
            bool(json, "showPlayers"), bool(json, "showHostile"), bool(json, "showPassive"),
            bool(json, "showName"), bool(json, "showWhileTargeting"), number(json, "hideDelay", 0, 0, 3),
            mode, bool(json, "showHealthBar"), bool(json, "showNumericHp"), bool(json, "showArmor"),
            bool(json, "showToughness"), bool(json, "showDistance"), bool(json, "showAbsorption"), bool(json, "showEntityType"),
            optional(json, "extendedAttributes"), optional(json, "showTargetEffects"),bool(json,"showEntityHead"));
    }
    private static boolean optional(JsonObject json, String key) {
        return json != null && json.has(key) && json.get(key).isJsonPrimitive()
            && json.getAsJsonPrimitive(key).isBoolean() && json.get(key).getAsBoolean();
    }
    private static boolean bool(JsonObject json, String key) {
        return json == null || !json.has(key) || !json.get(key).isJsonPrimitive()
            || !json.getAsJsonPrimitive(key).isBoolean() || json.get(key).getAsBoolean();
    }
    private static double number(JsonObject json, String key, double fallback, double min, double max) {
        try {
            if (!json.get(key).isJsonPrimitive() || !json.getAsJsonPrimitive(key).isNumber()) return fallback;
            return HudConfig.clamp(json.get(key).getAsDouble(), min, max, fallback);
        } catch (RuntimeException ex) { return fallback; }
    }
    public long delayMillis() { return Math.round(hideDelay * 1000); }
    public boolean accepts(boolean player, boolean hostile) {
        return player ? showPlayers : hostile ? showHostile : showPassive;
    }
    public JsonObject write(JsonObject previous) {
        JsonObject json = previous == null ? new JsonObject() : previous.deepCopy();
        json.addProperty("maximumDistance", maximumDistance);
        json.addProperty("hideDelay", hideDelay);
        json.addProperty("displayMode", mode.name());
        boolean[] values = {showPlayers, showHostile, showPassive, showName, showWhileTargeting,
            showHealthBar, showNumericHp, showArmor, showToughness, showDistance, showAbsorption, showEntityType,showEntityHead};
        for (int i = 0; i < TOGGLES.length; i++) json.addProperty(TOGGLES[i], values[i]);
        json.addProperty("extendedAttributes", extendedAttributes);
        json.addProperty("showTargetEffects", showTargetEffects);
        return json;
    }
}
