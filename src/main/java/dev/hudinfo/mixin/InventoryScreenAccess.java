package dev.hudinfo.mixin;

import java.util.Set;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 26.3 exposes neither native bounds nor gesture cancellation. No rendering or slot mutation hooks. */
@Mixin(AbstractContainerScreen.class)
public interface InventoryScreenAccess {
    @Invoker("onStopHovering") void hudinfo$endHover(Slot slot);
    @Invoker("getHoveredSlot") Slot hudinfo$slotAt(double x,double y);
    @Accessor("leftPos") int hudinfo$left();
    @Accessor("topPos") int hudinfo$top();
    @Accessor("imageHeight") int hudinfo$height();
    @Accessor("imageWidth") int hudinfo$width();
    @Accessor("titleLabelX") int hudinfo$titleLabelX();
    @Accessor("titleLabelY") int hudinfo$titleLabelY();
    @Accessor("hoveredSlot") Slot hudinfo$hoveredSlot();
    @Accessor("hoveredSlot") void hudinfo$hoveredSlot(Slot value);
    @Accessor("isQuickCrafting") void hudinfo$quickCrafting(boolean value);
    @Accessor("isQuickCrafting") boolean hudinfo$quickCrafting();
    @Accessor("quickCraftSlots") Set<Slot> hudinfo$quickCraftSlots();
    @Invoker("shouldAddSlotToQuickCraft")
    boolean hudinfo$canAddQuickCraftSlot(Slot slot, net.minecraft.world.item.ItemStack carried);
    @Accessor("quickCraftingButton") int hudinfo$quickCraftButton();
    @Accessor("doubleclick") void hudinfo$doubleclick(boolean value);
    @Accessor("doubleclick") boolean hudinfo$doubleclick();
    @Accessor("skipNextRelease") void hudinfo$skipRelease(boolean value);
    @Accessor("lastClickSlot") void hudinfo$lastClickSlot(Slot value);
}
