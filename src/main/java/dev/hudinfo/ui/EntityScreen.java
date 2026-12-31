package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.EntityOptions;
import dev.hudinfo.config.HudConfig;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class EntityScreen extends ConfigScreen {
    private int page;
    public EntityScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> onSave) {
        super("hudinfo.entity.settings", app, parent, initial, onSave);
    }
    private HudConfig.Module module() { return draft.module("entity_info"); }
    EntityScreen openPage(int page) { this.page = page; return this; }
    @Override protected void init() {
        int x = width / 2 - 145;
        int w = 142;
        var options = EntityOptions.read(module().settings);
        moduleEnabledLink(x, 32, w, "entity_info");
        button(x + 148, 32, w, Component.translatable("hudinfo.page", page + 1, 4), () -> { page = (page + 1) % 4; rebuildWidgets(); });
        if (page == 0) {
            var distance = valueSlider(x, 60, 290, "hudinfo.entity.maximum_distance", 1, 64, 1, options.maximumDistance(), v -> set("maximumDistance", v));
            distance.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.entity.distance_help")));
            addRenderableWidget(distance);
            toggle(x, 84, "showPlayers", options.showPlayers());
            toggle(x + 148, 84, "showHostile", options.showHostile());
            tooltip(toggle(x, 108, "showPassive", options.showPassive()), "hudinfo.entity.category_help");
            toggle(x + 148, 108, "showWhileTargeting", options.showWhileTargeting());
            var delay = valueSlider(x, 132, 290, "hudinfo.entity.hide_delay", 0, 3, .1, options.hideDelay(), v -> set("hideDelay", v));
            delay.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.entity.delay_help")));
            addRenderableWidget(delay);
        } else if (page == 1) {
            button(x, 60, 290, Component.translatable("hudinfo.entity.mode", Component.translatable("hudinfo.equipment.mode." + options.mode().name().toLowerCase(java.util.Locale.ROOT))), () -> {
                set("displayMode", options.mode() == EntityOptions.Mode.COMPACT ? "DETAILED" : "COMPACT"); rebuildWidgets();
            });
            toggle(x, 84, "showName", options.showName());
            toggle(x + 148, 84, "showHealthBar", options.showHealthBar());
            toggle(x, 108, "showNumericHp", options.showNumericHp());
            toggle(x + 148, 108, "showArmor", options.showArmor());
        } else if (page == 2) {
            toggle(x, 60, "showToughness", options.showToughness());
            toggle(x + 148, 60, "showDistance", options.showDistance());
            tooltip(toggle(x, 84, "showAbsorption", options.showAbsorption()), "hudinfo.entity.absorption_help");
            toggle(x + 148, 84, "showEntityType", options.showEntityType());
            button(x, 132, 290, Component.translatable("hudinfo.equipment.reset_options"), () -> { module().settings = EntityOptions.defaults().write(module().settings); rebuildWidgets(); });
        } else {
            tooltip(button(x, 60, 290, Component.translatable("hudinfo.entity.option.extendedAttributes", onOff(options.extendedAttributes())), () -> {
                set("extendedAttributes", !options.extendedAttributes()); rebuildWidgets();
            }), "hudinfo.entity.attributes_help");
            tooltip(button(x, 84, 290, Component.translatable("hudinfo.entity.option.showTargetEffects", onOff(options.showTargetEffects())), () -> {
                set("showTargetEffects", !options.showTargetEffects()); rebuildWidgets();
            }), "hudinfo.entity.effects_help");
        }
        footer();
    }
    private Component onOff(boolean value) { return Component.translatable(value ? "options.on" : "options.off"); }
    private net.minecraft.client.gui.components.Button toggle(int x, int y, String key, boolean value) {
        return button(x, y, 142, Component.translatable("hudinfo.entity.option." + key, onOff(value)), () -> { set(key, !value); rebuildWidgets(); });
    }
    private void set(String key, Object value) {
        var json = module().settings.deepCopy();
        if (value instanceof Boolean b) json.addProperty(key, b);
        else if (value instanceof Number n) json.addProperty(key, n);
        else json.addProperty(key, value.toString());
        module().settings = json;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xF0101723);
        super.extractRenderState(g, mx, my, delta);
        int y = page == 3 ? 112 : 162;
        String help = page == 3 ? "hudinfo.entity.effects_help" : page == 2 ? "hudinfo.entity.detailed_help" : "hudinfo.entity.context_help";
        for (var line : font.split(Component.translatable(help), Math.max(30, Math.min(390, width - 20)))) {
            if (y + dev.hudinfo.theme.NativeTypography.lineHeight(font) >= height - 41) break;
            g.text(font, line, (width - font.width(line)) / 2, y, 0xFFCBD5E1, false);
            y += dev.hudinfo.theme.NativeTypography.lineHeight(font) + 2;
        }
        heading(g);
    }
}
