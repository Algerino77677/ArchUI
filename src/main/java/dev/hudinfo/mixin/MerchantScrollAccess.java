package dev.hudinfo.mixin;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Viewport only. The selected offer and every trade action remain vanilla. */
@Mixin(MerchantScreen.class)
public interface MerchantScrollAccess {
    @Accessor("scrollOff") int hudinfo$merchantScroll();
    @Accessor("scrollOff") void hudinfo$merchantScroll(int row);
}
