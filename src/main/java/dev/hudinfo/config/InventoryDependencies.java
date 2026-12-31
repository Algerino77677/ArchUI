package dev.hudinfo.config;

import com.google.gson.JsonObject;
import dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry;
import dev.hudinfo.theme.ThemeId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Inventories share policy where their runtime resolver inherits it. Keys contain only config values. */
public final class InventoryDependencies {
    private InventoryDependencies() {}
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    public record Revisions(long geometry, long style, long information) {
        public static final Revisions INITIAL = new Revisions(0, 0, 0);
    }

    private record Key(boolean enabled, JsonObject options, Object style, Object information) {}
    private record Style(ThemeId theme, Object custom, Object moduleStyle, Object localTheme, Object panels,
                         Object browserTheme, Object browserPanels, double opacity) {}
    private record Information(boolean enabled, Preview preview, ContainerInteractionOptions interaction, int safeArea) {}
    private record Preview(ContainerPreviewOptions options, ContainerBrowserOptions policy,
                           ContainerBrowserOptions.Geometry hover, ContainerBrowserOptions.Geometry pinned) {}

    static Map<String, Revisions> update(Map<String, Revisions> previous, HudConfig before, HudConfig after) {
        var result = new LinkedHashMap<String, Revisions>();
        update(result, previous, before, after, "survival");
        update(result, previous, before, after, "creative");
        for (var descriptor : ContainerScreenAdapterRegistry.all())
            update(result, previous, before, after, descriptor.id());
        return Map.copyOf(result);
    }

    private static void update(Map<String, Revisions> result, Map<String, Revisions> previous,
            HudConfig before, HudConfig after, String id) {
        Key old = key(before, id), next = key(after, id);
        Revisions stamp = previous.getOrDefault(id, Revisions.INITIAL);
        result.put(id, new Revisions(
            stamp.geometry() + (old.enabled() != next.enabled() || !old.options().equals(next.options()) ? 1 : 0),
            stamp.style() + (!Objects.equals(old.style(), next.style()) ? 1 : 0),
            stamp.information() + (!Objects.equals(old.information(), next.information()) ? 1 : 0)));
    }

    public static JsonObject localOptions(JsonObject root, String id) {
        return switch (id) {
            case "survival" -> root;
            case "creative" -> CreativeOptions.section(root);
            default -> ContainerScreenOptions.effective(root, id);
        };
    }

    public static JsonObject informationSettings(JsonObject root, String id) {
        return id.equals("survival") ? root : ContainerScreenOptions.overlay(root, localOptions(root, id));
    }

    private static Preview previewKey(JsonObject effective) {
        return new Preview(ContainerPreviewOptions.read(ContainerPreviewOptions.section(effective)),
            ContainerBrowserOptions.read(effective), ContainerBrowserOptions.layout(effective, ContainerBrowserOptions.HOVER),
            ContainerBrowserOptions.layout(effective, ContainerBrowserOptions.PINNED));
    }

    private static Key key(HudConfig cfg, String id) {
        var module = cfg.modules.get("inventory_ui");
        if (module == null) module = new HudConfig.Module();
        var root = module.settings;
        var local = localOptions(root, id);
        var options = local == null ? new JsonObject() : local.deepCopy();
        for (var field : new String[]{"creative","containers","containerPreview","containerInteraction","themeOverride","panelThemes"})
            options.remove(field);
        boolean survival = id.equals("survival");
        if (survival) options.addProperty("moduleScale", module.layout.scale);
        var effective = informationSettings(root, id);
        var themeSettings = survival ? root : local;
        var themeId = cfg.theme;
        var style = new Style(themeId, GSON.toJsonTree(cfg.customStyle),
            module.styleOverride != null ? GSON.toJsonTree(module.styleOverride) : module.themeOverride,
            themeSettings == null ? null : themeSettings.get("themeOverride"),
            themeSettings == null ? null : themeSettings.get("panelThemes"),
            effective.get("themeOverride"), effective.get("panelThemes"), survival ? module.layout.opacity : 1);
        int safeArea = switch (id) {
            case "survival" -> InventoryStudioOptions.read(InventoryStudioOptions.section(root)).safeArea();
            case "creative" -> CreativeOptions.studio(local).safeArea();
            default -> ContainerScreenOptions.studio(local, id).safeArea();
        };
        // Both policies are used by the Browser. Legacy Preview also reads Survival directly.
        var information = new Information(cfg.enabled, previewKey(effective),
            ContainerInteractionOptions.read(ContainerInteractionOptions.section(effective)), safeArea);
        return new Key(cfg.enabled && (module.enabled || !survival && !id.equals("creative")), options, style, information);
    }
}
