package dev.hudinfo.recipe;

import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;

/** Reads public REI overlay bounds. The overlay retains all rendering and input ownership. */
final class ReiLayoutReservations {
    private static boolean checked, present;
    private static Method instance, visible, overlay, entries, favorites, entryValues, bounds, x, y, width, height;

    private static void discover() throws ReflectiveOperationException {
        if (checked) return;
        present = FabricLoader.getInstance().isModLoaded("roughlyenoughitems");
        if (present) {
            var runtime = Class.forName("me.shedaniel.rei.api.client.REIRuntime");
            var screen = Class.forName("me.shedaniel.rei.api.client.overlay.ScreenOverlay");
            var widget = Class.forName("me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds");
            var rectangle = Class.forName("me.shedaniel.math.Rectangle");
            instance = runtime.getMethod("getInstance"); visible = runtime.getMethod("isOverlayVisible");
            overlay = runtime.getMethod("getOverlay"); entries = screen.getMethod("getEntryList");
            favorites = screen.getMethod("getFavoritesList");
            entryValues = Class.forName("me.shedaniel.rei.api.client.overlay.OverlayListWidget").getMethod("getEntries");
            bounds = widget.getMethod("getBounds");
            x = rectangle.getMethod("getX"); y = rectangle.getMethod("getY");
            width = rectangle.getMethod("getWidth"); height = rectangle.getMethod("getHeight");
        }
        checked = true;
    }

    static List<Rect> areas() {
        try {
            discover();
            if (!present) return List.of();
            var runtime = instance.invoke(null);
            if (runtime == null || !Boolean.TRUE.equals(visible.invoke(runtime))) return List.of();
            var current = (Optional<?>) overlay.invoke(runtime);
            if (current.isEmpty()) return List.of();
            var result = new ArrayList<Rect>();
            add(result, entries.invoke(current.get()));
            var favorite = (Optional<?>) favorites.invoke(current.get());
            if (favorite.isPresent()) {
                // Empty favorites reserve no visual rail; their bottom add button remains REI-owned.
                try (var values = (java.util.stream.Stream<?>) entryValues.invoke(favorite.get())) {
                    if (values.findAny().isPresent()) add(result, favorite.get());
                }
            }
            return List.copyOf(result);
        } catch (ReflectiveOperationException | LinkageError ex) {
            throw new IllegalStateException("REI overlay geometry unavailable", ex);
        }
    }

    private static void add(List<Rect> result, Object widget) throws ReflectiveOperationException {
        if (widget == null) return;
        var value = bounds.invoke(widget);
        int left = ((Number) x.invoke(value)).intValue(), top = ((Number) y.invoke(value)).intValue();
        int w = ((Number) width.invoke(value)).intValue(), h = ((Number) height.invoke(value)).intValue();
        if (w > 0 && h > 0) result.add(new Rect(left, top, w, h));
    }
}
