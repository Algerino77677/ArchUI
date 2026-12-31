package dev.hudinfo.module;

import dev.hudinfo.config.HudConfig;
import net.minecraft.client.Minecraft;

/** Common lifecycle/data contract; rendering is deliberately left to specialized interfaces. */
public interface InfoModule {
    String id();
    default boolean enabled(HudConfig config) { return config.enabled && config.module(id()).enabled; }
    default String nameKey() { return "hudinfo.module." + id(); }
    default String descriptionKey() { return nameKey() + ".description"; }
    default void onEnable(Minecraft client) {}
    default void onDisable(Minecraft client) {}
    default void onWorldLeave() {}
    default void onResourcesReloaded() {}
    default void tick(Minecraft client, HudConfig.Module settings) {}
    default void observe(Minecraft client, HudConfig.Module settings, long worldEpoch, long observedTick) {
        tick(client, settings);
    }
}
