package dev.hudinfo.mixin;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** After the audited optional3.0.1 reset, keep draw/scroll/hit bounds in the same committed domain. */
@Mixin(value=AbstractContainerScreen.class,priority=500)
public abstract class InventorySortingPositionsMixin {
 @Dynamic("Optional InventorySorting3.0.1 merged method; absent without the mod")
 @Inject(method="invsort$updateButtonPositions",at=@At("RETURN"),remap=false,require=0)
 private void hudinfo$projectSortButtons(CallbackInfo ci){dev.hudinfo.inventory.container.ClientSortPresentationBridge.refreshSorterPositions(this);}
}
