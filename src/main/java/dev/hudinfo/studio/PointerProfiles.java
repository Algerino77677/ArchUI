package dev.hudinfo.studio;

import com.google.gson.JsonObject;
import dev.hudinfo.config.PointerOptions;
import dev.hudinfo.vanilla.StatusOptions;
import java.io.IOException;
import java.util.Set;

/** Keep pointer appearance, geometry and behavior in their existing profile scopes. */
final class PointerProfiles {
    private static final String KEY = "pointers";
    private PointerProfiles() {}

    static void capture(JsonObject vanilla, JsonObject theme, JsonObject behavior) {
        split(vanilla, theme, PointerOptions.THEME);
        split(vanilla, behavior, PointerOptions.BEHAVIOR);
    }

    private static void split(JsonObject vanilla, JsonObject scope, Set<String> keys) {
        var pointers = new JsonObject();
        for (String id : PointerOptions.IDS) {
            var settings = StatusOptions.child(vanilla, id);
            if (settings == null) continue;
            var extracted = new JsonObject();
            for (String key : keys) if (settings.has(key)) extracted.add(key, settings.remove(key));
            if (!extracted.isEmpty()) pointers.add(id, extracted);
            if (settings.isEmpty()) vanilla.remove(id);
        }
        if (!pointers.isEmpty()) scope.add(KEY, pointers);
    }

    static void restore(JsonObject vanilla, JsonObject scope, Set<String> keys) throws IOException {
        if (!scope.has(KEY)) return;
        var pointers = ProfileState.object(scope, KEY);
        for (String id : PointerOptions.IDS) {
            if (!pointers.has(id)) continue;
            var incoming = ProfileState.object(pointers, id);
            var settings = StatusOptions.child(vanilla, id);
            if (settings == null) {
                settings = new JsonObject();
                vanilla.add(id, settings);
            }
            for (String key : keys) if (incoming.has(key)) {
                if (settings.has(key)) throw new IOException("Duplicate pointer setting: " + id + "." + key);
                settings.add(key, incoming.get(key).deepCopy());
            }
        }
    }
}
