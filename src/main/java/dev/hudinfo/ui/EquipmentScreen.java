package dev.hudinfo.ui;

import com.google.gson.JsonObject;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.EquipmentOptions;
import dev.hudinfo.config.HudConfig;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class EquipmentScreen extends ConfigScreen {
    private static final String[] TARGETS = {"equipment_main_hand", "equipment_off_hand", "equipment_armor", "equipment_info"};
    private int target;
    private int page;
    private ValueSlider criticalThreshold;
    public EquipmentScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> onSave) {
        super("hudinfo.equipment.settings", app, parent, initial, onSave);
    }
    EquipmentScreen openTarget(String id) {
        int index = java.util.Arrays.asList(TARGETS).indexOf(id);
        if (index >= 0) target = index;
        return this;
    }

    private void handToggle(int x, int y, StudioProperties.Property<Boolean> property, String key, boolean fallback) {
        if (target != 0) {
            toggle(x,y,key,fallback).active = target != 3;
            return;
        }
        boolean current = property.read().apply(draft);
        button(x,y,142,Component.translatable(property.target().focus(),Component.translatable(current?"options.on":"options.off")),
            () -> { property.write().accept(draft,!current); rebuildWidgets(); });
    }
    EquipmentScreen openPage(int value) { page=value; return this; }
    private HudConfig.Module module() { return draft.module(TARGETS[target]); }
    @Override protected void init() {
        criticalThreshold = null;
        int x = width / 2 - 145;
        int w = 142;
        button(x, 32, 290, Component.translatable("hudinfo.equipment.target", Component.translatable("hudinfo.module." + TARGETS[target])), () -> {
            target = (target + 1) % TARGETS.length;
            page = 0;
            rebuildWidgets();
        });
        moduleEnabledLink(x, 56, w, TARGETS[target]);
        boolean general = TARGETS[target].equals("equipment_info");
        button(x + 148, 56, w, Component.translatable("hudinfo.page", page + 1, 3), () -> { page = (page + 1) % 3; rebuildWidgets(); });
        EquipmentOptions options = EquipmentOptions.read(module().settings);
        if (page == 0) {
            button(x, 84, w, Component.translatable("hudinfo.equipment.mode", Component.translatable("hudinfo.equipment.mode." + options.mode().name().toLowerCase(java.util.Locale.ROOT))), () -> {
                set("displayMode", options.mode() == EquipmentOptions.Mode.COMPACT ? "DETAILED" : "COMPACT");
                rebuildWidgets();
            }).active = !general;
            handToggle(x + 148,84,StudioProperties.MAIN_HAND_NUMBERS,"showNumbers",options.showNumbers());
            toggle(x, 108, "showPercentage", options.showPercentage()).active = !general;
            handToggle(x + 148,108,StudioProperties.MAIN_HAND_BAR,"showDurabilityBar",options.showDurabilityBar());
            toggle(x, 132, "showItemIcon", options.showItemIcon()).active = !general;
            tooltip(toggle(x + 148, 132, "showAttributes", options.showAttributes()), general ? "hudinfo.equipment.tooltip_attributes_help" : "hudinfo.equipment.attributes_help");
        } else if (page == 1) {
            var slider = valueSlider(x, 84, w, "hudinfo.equipment.threshold", 0, 100, 1, options.lowDurabilityThreshold(), value -> {
                set("lowDurabilityThreshold", (int) value);
                int critical = EquipmentOptions.read(module().settings).criticalDurabilityThreshold();
                set("criticalDurabilityThreshold", critical);
                if (criticalThreshold != null) criticalThreshold.setMaximum(value, critical);
            });
            addRenderableWidget(slider);
            slider.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.alert.threshold_help")));
            var critical = valueSlider(x + 148, 84, w, "hudinfo.equipment.critical", 0, options.lowDurabilityThreshold(), 1, options.criticalDurabilityThreshold(), value -> set("criticalDurabilityThreshold", (int) value));
            criticalThreshold = critical;
            critical.setMaximum(options.lowDurabilityThreshold(), options.criticalDurabilityThreshold());
            critical.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.alert.threshold_help")));
            addRenderableWidget(critical);
            var tooltips = toggle(x, 108, "showTooltips", options.showTooltips());
            tooltip(tooltips, "hudinfo.equipment.tooltip_help");
            tooltips.active = general;
            button(x + 148, 108, w, Component.translatable("hudinfo.equipment.reset_options"), () -> {
                module().settings = EquipmentOptions.defaults().write(module().settings);
                rebuildWidgets();
            });
            tooltip(button(x, 132, 290, Component.translatable("hudinfo.equipment.demo", Component.translatable(draft.showDemoHud ? "options.on" : "options.off")), () -> {
                draft.showDemoHud = !draft.showDemoHud;
                rebuildWidgets();
            }), "hudinfo.equipment.demo_help");
        } else {
            withHelp(toggle(x, 84, "showEnchantments", options.showEnchantments()), "hudinfo.enchantments.help").active = !general;
            button(x + 148, 84, w, Component.translatable("hudinfo.enchantments.mode", Component.translatable("hudinfo.equipment.mode." + options.enchantmentMode().name().toLowerCase(java.util.Locale.ROOT))), () -> {
                set("enchantmentDisplayMode", options.enchantmentMode() == EquipmentOptions.Mode.COMPACT ? "DETAILED" : "COMPACT"); rebuildWidgets();
            }).active = !general;
            withHelp(toggle(x, 108, "enableItemComparison", options.enableItemComparison()), "hudinfo.comparison.help").active = general;
            button(x + 148, 108, w, Component.translatable("hudinfo.comparison.mode", Component.translatable("hudinfo.equipment.mode." + options.comparisonDetail().name().toLowerCase(java.util.Locale.ROOT))), () -> {
                set("comparisonDetailLevel", options.comparisonDetail() == EquipmentOptions.Mode.COMPACT ? "DETAILED" : "COMPACT"); rebuildWidgets();
            }).active = general;
            withHelp(toggle(x, 132, "enableDurabilityAlerts", options.enableDurabilityAlerts()), "hudinfo.alert.help").active = general;
        }
        refreshSources();
        footer();
    }
    private net.minecraft.client.gui.components.Button withHelp(net.minecraft.client.gui.components.Button button, String key) {
        super.tooltip(button, key);
        return button;
    }
    private net.minecraft.client.gui.components.Button toggle(int x, int y, String key, boolean value) {
        return button(x, y, 142, Component.translatable("hudinfo.equipment.option." + key, Component.translatable(value ? "options.on" : "options.off")), () -> {
            set(key, !value);
            rebuildWidgets();
        });
    }
    private void refreshSources(){for(var binding:StudioBindings.equipment(TARGETS[target]))for(var child:children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents label&&label.getKey().equals(binding.control()))widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(StudioSources.label(binding.source().apply(draft))));}
    private void set(String key, Object value) {
        StudioBindings.setEquipment(draft,TARGETS[target],key,value);refreshSources();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xF0101723);
        super.extractRenderState(g, mx, my, delta);
        g.centeredText(font, Component.translatable("hudinfo.equipment.empty_hint"), width / 2, 165, 0xFFCBD5E1);
        heading(g);
    }
}
