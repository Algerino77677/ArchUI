package dev.hudinfo.config;

import com.google.gson.JsonObject;

/** Pure configuration values; safe to exercise without bootstrapping Minecraft. */
public record EquipmentOptions(Mode mode, boolean showNumbers, boolean showPercentage,
        boolean showDurabilityBar, boolean showItemIcon, boolean showAttributes,
        boolean showTooltips, int lowDurabilityThreshold, boolean showEnchantments, Mode enchantmentMode,
        boolean enableItemComparison, Mode comparisonDetail, boolean enableDurabilityAlerts, int criticalDurabilityThreshold) {
    public enum Mode { COMPACT, DETAILED }
    public static EquipmentOptions defaults() { return new EquipmentOptions(Mode.COMPACT, true, true, true, true, false, true, 15,
        false, Mode.COMPACT, false, Mode.COMPACT, false, 5); }
    public static EquipmentOptions read(JsonObject json) {
        EquipmentOptions d = defaults();
        int threshold = integer(json, "lowDurabilityThreshold", 15, 100);
        return new EquipmentOptions(mode(json, "displayMode"), bool(json, "showNumbers", d.showNumbers), bool(json, "showPercentage", d.showPercentage),
            bool(json, "showDurabilityBar", d.showDurabilityBar), bool(json, "showItemIcon", d.showItemIcon),
            bool(json, "showAttributes", d.showAttributes), bool(json, "showTooltips", d.showTooltips), threshold,
            bool(json, "showEnchantments", false), mode(json, "enchantmentDisplayMode"), bool(json, "enableItemComparison", false),
            mode(json, "comparisonDetailLevel"), bool(json, "enableDurabilityAlerts", false), integer(json, "criticalDurabilityThreshold", 5, threshold));
    }
    private static Mode mode(JsonObject json, String key) {
        try { return Mode.valueOf(json.get(key).getAsString()); }
        catch (RuntimeException ex) { return Mode.COMPACT; }
    }
    private static int integer(JsonObject json, String key, int fallback, int maximum) {
        try { return Math.clamp(json.get(key).getAsInt(), 0, maximum); }
        catch (RuntimeException ex) { return Math.min(fallback, maximum); }
    }
    private static boolean bool(JsonObject json, String key, boolean fallback) {
        if (json == null || !json.has(key) || !json.get(key).isJsonPrimitive() || !json.getAsJsonPrimitive(key).isBoolean()) return fallback;
        return json.get(key).getAsBoolean();
    }
    public JsonObject write(JsonObject previous) {
        JsonObject json = previous == null ? new JsonObject() : previous.deepCopy();
        json.addProperty("displayMode", mode.name());
        json.addProperty("showNumbers", showNumbers);
        json.addProperty("showPercentage", showPercentage);
        json.addProperty("showDurabilityBar", showDurabilityBar);
        json.addProperty("showItemIcon", showItemIcon);
        json.addProperty("showAttributes", showAttributes);
        json.addProperty("showTooltips", showTooltips);
        json.addProperty("lowDurabilityThreshold", lowDurabilityThreshold);
        json.addProperty("showEnchantments", showEnchantments);
        json.addProperty("enchantmentDisplayMode", enchantmentMode.name());
        json.addProperty("enableItemComparison", enableItemComparison);
        json.addProperty("comparisonDetailLevel", comparisonDetail.name());
        json.addProperty("enableDurabilityAlerts", enableDurabilityAlerts);
        json.addProperty("criticalDurabilityThreshold", criticalDurabilityThreshold);
        return json;
    }
}
