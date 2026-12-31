package dev.hudinfo.module;

import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.theme.ThemeStyle;
import dev.hudinfo.theme.HudPainter;
import net.minecraft.client.Minecraft;

public interface HudElement extends InfoModule {
    default void configure(HudConfig.Module settings, boolean preview) {}
    default void configure(HudConfig config, boolean preview) { configure(config.module(id()), preview); }
    default void configureIndicator(dev.hudinfo.studio.IndicatorStyle style) {}
    default void configureIndicator(dev.hudinfo.studio.IndicatorStyle style,int explicitColors){configureIndicator(style);}
    default boolean visibleInInventory(Minecraft client) { return false; }
    default Double durabilityPercent() { return null; }
    default boolean showInEditor(HudConfig config) { return true; }
    default boolean visible(Minecraft client) { return client.player != null && client.level != null; }
    default boolean visibleInStudio(Minecraft client) { return visible(client); }
    Size measure(Minecraft client, ThemeStyle style, boolean preview);
    void render(HudPainter painter, boolean preview);
}
