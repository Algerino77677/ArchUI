package dev.hudinfo.config;

import com.google.gson.JsonObject;

public enum BlockInfoOptions {
    COMPACT, DETAILED, CONTEXTUAL, HIDDEN;

    public static BlockInfoOptions read(JsonObject settings) {
        var value = settings == null ? null : settings.get("displayMode");
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            try {
                return valueOf(value.getAsString());
            } catch (IllegalArgumentException ignored) {
                // Unknown values use the default and are preserved until edited.
            }
        }
        return CONTEXTUAL;
    }
}
