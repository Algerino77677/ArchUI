package dev.hudinfo.module;

import dev.hudinfo.theme.ThemeStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.HitResult;

public interface TargetOverlay extends InfoModule {
    void renderTarget(GuiGraphicsExtractor graphics, HitResult target, ThemeStyle style);
}
