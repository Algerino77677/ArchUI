package dev.hudinfo.vanilla;

import net.minecraft.client.gui.contextualbar.ContextualBar;

public interface StatusHudAccess {
    ContextualBar hudinfo$contextualBar();
    boolean hudinfo$healthBlink();
    void hudinfo$airWithoutIcons(net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement original,
        net.minecraft.client.gui.GuiGraphicsExtractor target,net.minecraft.client.DeltaTracker delta);
}
