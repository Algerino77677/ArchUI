package dev.hudinfo.compat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;

/** Fabric in 26.1 and 26.2 reports cumulative height only. Keep the cumulative
 * anchor and derive the dimensions of the individual vanilla element here. */
public final class LegacyHud {
    private LegacyHud() {}

    public static int height(Identifier part) {
        if (!(Minecraft.getInstance().getCameraEntity() instanceof Player p)) return 10;
        if (VanillaHudElements.ARMOR_BAR.equals(part)) return p.getArmorValue() > 0 ? 10 : 0;
        if (VanillaHudElements.AIR_BAR.equals(part))
            return p.isEyeInFluid(FluidTags.WATER) || p.getAirSupply() < p.getMaxAirSupply() ? 10 : 0;
        double health = Math.max(p.getMaxHealth(), Math.ceil(p.getHealth())) + Math.ceil(p.getAbsorptionAmount());
        int rows = Math.max(1, (int) Math.ceil(health / 20.0));
        return 10 + (rows - 1) * Math.max(3, 12 - rows);
    }
}
