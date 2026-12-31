package dev.hudinfo.ui;

import com.google.gson.JsonObject;
import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.vanilla.VanillaPart;
import dev.hudinfo.widget.WidgetOptions;
import java.util.List;

final class StudioPositionReset {
    static HudConfig proposal(StudioScreen screen) {
        var preview = ConfigStore.copy(screen.draft());
        apply(screen, preview);
        return preview;
    }

    /** Only positions are authorized. The preview document never becomes the working draft. */
    static void apply(StudioScreen screen, HudConfig current) {
        var defaults = new HudConfig();
        for (var widget : screen.app.registry().hud()) {
            var module = current.modules.get(widget.id());
            var base = defaults.modules.get(widget.id());
            if (module == null || base == null) continue;
            module.layout.anchor = base.layout.anchor;
            module.layout.x = base.layout.x;
            module.layout.y = base.layout.y;
        }
        // Instances can exist in this draft before the runtime registry synchronizes.
        int index = 0;
        for (var entry : current.modules.entrySet()) {
            if (!WidgetOptions.custom(entry.getKey())) continue;
            var module = entry.getValue();
            if (module != null && WidgetOptions.valid(entry.getKey(), module)) {
                WidgetOptions.initialPosition(module.layout, index);
            }
            index++;
        }
        if (current.vanillaHud instanceof JsonObject root) {
            for (var part : VanillaPart.values()) {
                if (root.get(part.id) instanceof JsonObject local) {
                    for (String key : List.of("anchor", "x", "y", "positioned")) local.remove(key);
                }
            }
        }
    }
}
