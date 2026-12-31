package dev.hudinfo.mixin;

import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$CreativeModeTabAdapter")
public interface TabIdentity {
    @Accessor("tab") CreativeModeTab archui$tab();
}
