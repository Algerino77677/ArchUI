package dev.hudinfo.mixin;

import net.minecraft.client.gui.BundleMouseActions;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Use the same indexed operation that the vanilla wheel dispatches. */
@Mixin(BundleMouseActions.class)
public interface BundleSelectionAccess {
    @Invoker("toggleSelectedBundleItem")
    void hudinfo$selectBundleEntry(ItemStack bundle, int menuSlot, int position);
}
