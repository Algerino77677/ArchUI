package dev.hudinfo.config;

import com.google.gson.JsonObject;

public record EnvironmentOptions(Mode mode, boolean blockLight, boolean skyLight) {
    public enum Mode { COMPACT, DETAILED, CONTEXTUAL, HIDDEN }

    public static EnvironmentOptions read(JsonObject settings) {
        Mode mode = Mode.CONTEXTUAL;
        if (settings != null && settings.get("displayMode") instanceof com.google.gson.JsonPrimitive value && value.isString()) {
            try { mode = Mode.valueOf(value.getAsString()); }
            catch (IllegalArgumentException ignored) { }
        }
        return new EnvironmentOptions(mode, flag(settings, "blockLight"), flag(settings, "skyLight"));
    }

    private static boolean flag(JsonObject settings, String key) {
        return settings == null || !(settings.get(key) instanceof com.google.gson.JsonPrimitive value)
            || !value.isBoolean() || value.getAsBoolean();
    }
}
