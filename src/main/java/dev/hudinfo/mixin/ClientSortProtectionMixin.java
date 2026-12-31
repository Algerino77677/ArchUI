package dev.hudinfo.mixin;
import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Exact inspected ClientSort 3.104.1 native operation entry; reject the entire batch, never a partial sort. */
@Pseudo @Mixin(targets="dev.terminalmc.clientsort.client.inventory.operator.SingleUseOperator",remap=false)
public class ClientSortProtectionMixin {
 private static boolean supported(){return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("clientsort").map(m->m.getMetadata().getVersion().getFriendlyString().equals("3.104.1")).orElse(false);}
 @Inject(method="sort(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lnet/minecraft/world/inventory/Slot;ZLdev/terminalmc/clientsort/client/order/SortOrder;)Z",at=@At("HEAD"),cancellable=true,require=0)
 private static void sort(AbstractContainerScreen<?> s,Slot slot,boolean reverse,@Coerce Object order,CallbackInfoReturnable<Boolean> ci){if(supported()&&InventoryProtection.vetoSort(s))ci.setReturnValue(false);}
 @Inject(method={"fillStacks(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lnet/minecraft/world/inventory/Slot;Z)Z","transferMatching(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lnet/minecraft/world/inventory/Slot;Z)Z","transfer(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lnet/minecraft/world/inventory/Slot;Z)Z"},at=@At("HEAD"),cancellable=true,require=0)
 private static void bulk(AbstractContainerScreen<?> s,Slot slot,boolean reverse,CallbackInfoReturnable<Boolean> ci){if(supported()&&InventoryProtection.vetoSort(s))ci.setReturnValue(false);}
}
