package dev.hudinfo.mixin;

import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Inventory Essentials has both native-click and Balm payload implementations.
 * A veto consumes the command, so it cannot fall through to a second gesture. */
@Pseudo
@Mixin(targets={"net.blay09.mods.inventoryessentials.client.ClientOnlyInventoryControls",
                "net.blay09.mods.inventoryessentials.client.ServerSupportedInventoryControls"},remap=false)
abstract class EssentialsTransferMixin {
    @Inject(method={"singleTransfer","bulkTransferByType","bulkTransferSingle","bulkTransferAll","sort"},
            at=@At("HEAD"),cancellable=true,require=0)
    private void hudinfo$transfer(AbstractContainerScreen<?> screen,Slot slot,CallbackInfoReturnable<Boolean> ci) {
        if(InventoryProtection.supportsEssentials() && InventoryProtection.vetoBatch(screen,false,"batch_blocked"))
            ci.setReturnValue(true);
    }
    @Inject(method={"restockInventory","restockContainer","dumpToContainer"},
            at=@At("HEAD"),cancellable=true,require=0)
    private void hudinfo$all(AbstractContainerScreen<?> screen,CallbackInfoReturnable<Boolean> ci) {
        if(InventoryProtection.supportsEssentials() && InventoryProtection.vetoBatch(screen,false,"batch_blocked"))
            ci.setReturnValue(true);
    }
    @Inject(method="dropByType",at=@At("HEAD"),cancellable=true,require=0)
    private void hudinfo$drop(AbstractContainerScreen<?> screen,@Coerce Object source,CallbackInfoReturnable<Boolean> ci) {
        if(InventoryProtection.supportsEssentials() && InventoryProtection.vetoBatch(screen,true,"batch_blocked"))
            ci.setReturnValue(true);
    }
}
