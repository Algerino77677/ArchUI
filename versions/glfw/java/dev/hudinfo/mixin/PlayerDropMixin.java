package dev.hudinfo.mixin;

import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class PlayerDropMixin {
    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void hudinfo$drop(boolean all, CallbackInfoReturnable<Boolean> result) {
        if (InventoryProtection.vetoDrop()) result.setReturnValue(false);
    }
}
