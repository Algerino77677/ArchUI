package dev.hudinfo.ui;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry;
import dev.hudinfo.inventory.studio.InventoryPart;
import dev.hudinfo.studio.ContextRule;
import dev.hudinfo.vanilla.StatusOptions;
import dev.hudinfo.vanilla.VanillaOptions;
import dev.hudinfo.vanilla.VanillaPart;
import java.util.Arrays;

/** Adapts the runtime option readers to the existing Studio property resolver. */
final class StudioEffectiveOptions {
    private static final Gson GSON = new Gson();
    private static final String INVENTORY = "modules.inventory_ui.settings.";
    private static final JsonObject EMPTY = new JsonObject();

    private StudioEffectiveOptions() {}

    static StudioSources.ResolvedValue resolve(HudConfig config, String path) {
        if (path.startsWith(INVENTORY)) return inventory(config, path.substring(INVENTORY.length()));
        String[] parts = path.split("[.]", 4);
        if (parts.length == 4 && parts[0].equals("modules")) {
            var module = config.modules.get(parts[1]);
            if (module == null) return null;
            if (parts[2].equals("context")) {
                return leaf(json(ContextRule.read(module.context, parts[1])), module.context, parts[3]);
            }
            if (parts[2].equals("settings")) {
                var settings = module.settings;
                JsonObject normalized = switch (parts[1]) {
                    case "entity_info" -> EntityOptions.read(settings).write(null);
                    case "effect_info" -> EffectOptions.read(settings).write(null);
                    case "crop_info" -> CropOptions.read(settings).write(null);
                    case "food_info" -> {
                        var food = FoodOptions.read(settings);
                        var values = food.write(null);
                        values.addProperty("worldMode", food.worldMode().name());
                        yield values;
                    }
                    case "equipment_info", "equipment_armor", "equipment_main_hand", "equipment_off_hand" ->
                        EquipmentOptions.read(settings).write(null);
                    default -> null;
                };
                return leaf(normalized, settings, parts[3]);
            }
        }
        if (parts.length == 3 && parts[0].equals("modules")) {
            var module = config.modules.get(parts[1]);
            if (module == null) return null;
            return switch (parts[2]) {
                case "enabled" -> new StudioSources.ResolvedValue(GSON.toJsonTree(module.enabled), StudioBindings.Source.LOCAL);
                case "themeOverride" -> new StudioSources.ResolvedValue(GSON.toJsonTree(module.themeOverride == null
                    ? config.theme : module.themeOverride), module.themeOverride == null ? StudioBindings.Source.GLOBAL : StudioBindings.Source.LOCAL);
                default -> null;
            };
        }
        if (parts.length >= 3 && parts[0].equals("vanillaHud")) {
            var part = Arrays.stream(VanillaPart.values()).filter(value -> value.id.equals(parts[1])).findFirst().orElse(null);
            if (part == null) return null;
            var raw = config.vanillaHud instanceof JsonObject object ? child(object, part.id) : null;
            if (parts[2].equals("status") && parts.length == 4) {
                var status = StatusOptions.read(config, part);
                var leaf = parts[3].substring(parts[3].lastIndexOf('.') + 1);
                return leaf(leaf.equals("custom") || !parts[3].startsWith("theme.") || leaf.equals("opacity")
                    ? json(status) : json(status.style()), child(raw, "status"), parts[3], leaf);
            }
            return leaf(json(VanillaOptions.read(config, part)), raw, parts[2]);
        }
        if (path.equals("theme")) return global(GSON.toJsonTree(config.theme));
        if (path.equals("enabled")) return global(GSON.toJsonTree(config.enabled));
        if (path.startsWith("customStyle.")) return global(StudioInventoryBindings.value(json(config.customStyle), path.substring(12)));
        return null;
    }

    private static StudioSources.ResolvedValue inventory(HudConfig config, String path) {
        var module = config.modules.get("inventory_ui");
        if (module == null) return null;
        var root = module.settings;
        JsonObject local = root, group = null, effective = root;
        String context = "survival";
        boolean groupScope = false;
        if (path.startsWith("creative.")) {
            context = "creative";
            local = effective = CreativeOptions.section(root);
            path = path.substring(9);
        } else if (path.startsWith("containers.")) {
            var parts = path.substring(11).split("[.]", 3);
            groupScope = parts[0].equals("groups");
            if (parts.length < (groupScope ? 3 : 2)) return null;
            final boolean scoped = groupScope;
            var descriptor = ContainerScreenAdapterRegistry.all().stream()
                .filter(d -> scoped ? d.group().equals(parts[1]) : d.id().equals(parts[0])).findFirst().orElse(null);
            if (descriptor == null) return null;
            context = descriptor.id();
            var all = ContainerScreenOptions.section(root);
            group = child(child(all, "groups"), descriptor.group());
            local = groupScope ? group : child(all, context);
            effective = groupScope ? group : ContainerScreenOptions.effective(root, context);
            path = groupScope ? parts[2] : String.join(".", Arrays.copyOfRange(parts, 1, parts.length));
        }
        boolean information = path.startsWith("containerPreview.") || path.startsWith("containerInteraction.");
        if (information && !context.equals("survival")) effective = ContainerScreenOptions.overlay(root, effective);
        var value = inventoryValue(effective, path, context);
        if (value == null && path.startsWith("panelThemes.")) {
            value = StudioInventoryBindings.value(effective == null ? EMPTY : effective, path);
            if (value == null) value = GSON.toJsonTree(theme(effective, module, config.theme, context));
        }
        if (value == null) return null;
        var source = StudioBindings.Source.DEFAULT;
        if (present(local, path)) source = groupScope ? StudioBindings.Source.GROUP
            : context.equals("survival") ? StudioBindings.Source.GLOBAL : StudioBindings.Source.LOCAL;
        else if (present(group, path)) source = StudioBindings.Source.GROUP;
        else if (information && present(root, path) || path.startsWith("panelThemes.")) source = StudioBindings.Source.GLOBAL;
        return new StudioSources.ResolvedValue(value, source);
    }

    private static dev.hudinfo.theme.ThemeId theme(JsonObject settings, HudConfig.Module module,
            dev.hudinfo.theme.ThemeId global, String context) {
        try {
            if (settings != null && settings.has("themeOverride"))
                return dev.hudinfo.theme.ThemeId.valueOf(settings.get("themeOverride").getAsString());
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            // Invalid local values inherit the runtime fallback.
        }
        return context.equals("survival") && module.themeOverride != null ? module.themeOverride : global;
    }

    private static JsonElement inventoryValue(JsonObject settings, String path, String context) {
        String[] parts = path.split("[.]", 4);
        var values = settings == null ? EMPTY : settings;
        if (parts[0].equals("nativeSlots") && parts.length >= 3) {
            var slots = NativeSlotOptions.read(NativeSlotOptions.section(values));
            return StudioInventoryBindings.value(slots.write(null), path.substring(12));
        }
        if (path.startsWith("presentation.nativeWidgets."))
            return widget(child(values, "presentation"), path.substring(27));
        if (path.startsWith("nativeWidgets.")) return widget(values, path.substring(14));
        if (path.startsWith("presentation.inventoryStudio.") || path.startsWith("inventoryStudio.")) {
            var options = switch (context) {
                case "survival" -> InventoryStudioOptions.read(InventoryStudioOptions.section(values));
                case "creative" -> CreativeOptions.studio(values);
                default -> ContainerScreenOptions.studio(values, context);
            };
            String leaf = path.substring(path.indexOf("inventoryStudio.") + 16);
            return StudioInventoryBindings.value(options.write(null), leaf);
        }
        if (path.startsWith("containerPreview.browserLayout.") && parts.length == 4)
            return StudioInventoryBindings.value(json(ContainerBrowserOptions.layout(values, parts[2])), parts[3]);
        if (path.startsWith("containerPreview.browser.") && parts.length >= 3)
            return StudioInventoryBindings.value(json(ContainerBrowserOptions.read(values)), path.substring(25));
        if (path.startsWith("containerPreview."))
            return StudioInventoryBindings.value(ContainerPreviewOptions.read(ContainerPreviewOptions.section(values)).write(null), path.substring(17));
        if (path.startsWith("containerInteraction."))
            return StudioInventoryBindings.value(ContainerInteractionOptions.read(ContainerInteractionOptions.section(values)).write(null), path.substring(21));
        var options = switch (context) {
            case "survival" -> InventoryOptions.read(values);
            case "creative" -> CreativeOptions.read(values);
            default -> ContainerScreenOptions.read(values);
        };
        if (path.startsWith("presentation.grid.")) path = path.substring(13);
        return StudioInventoryBindings.value(options.write(null), path);
    }

    private static JsonElement widget(JsonObject settings, String address) {
        String[] parts = address.split("[.]", 2);
        if (parts.length != 2 || !NativeWidgetOptions.ROLES.contains(parts[0])) return null;
        return StudioInventoryBindings.value(json(NativeWidgetOptions.read(settings, parts[0])), parts[1]);
    }

    private static JsonObject json(Object value) { return GSON.toJsonTree(value).getAsJsonObject(); }

    private static JsonObject child(JsonObject value, String key) { return ContainerBrowserOptions.object(value, key); }

    private static boolean present(JsonObject raw, String path) {
        return raw != null && StudioInventoryBindings.value(raw, path) != null;
    }

    private static StudioSources.ResolvedValue global(JsonElement value) {
        return value == null ? null : new StudioSources.ResolvedValue(value, StudioBindings.Source.GLOBAL);
    }

    private static StudioSources.ResolvedValue leaf(JsonObject normalized, JsonObject raw, String path) {
        return leaf(normalized, raw, path, path);
    }

    private static StudioSources.ResolvedValue leaf(JsonObject normalized, JsonObject raw, String path, String valuePath) {
        if (normalized == null) return null;
        var value = StudioInventoryBindings.value(normalized, valuePath);
        return value == null ? null : new StudioSources.ResolvedValue(value,
            present(raw, path) ? StudioBindings.Source.LOCAL : StudioBindings.Source.DEFAULT);
    }
}
