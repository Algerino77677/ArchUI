package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import dev.hudinfo.protection.ProtectionControls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The group now draws slots with absolute coordinates. Keep the native item and highlight together. */
@Mixin(SlotGroup.class)
abstract class SlotProjectionMixin {
    @WrapOperation(method="extractWidgetRenderState", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/gui/components/inventory/SlotWidget;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void archui$project(SlotWidget widget, GuiGraphicsExtractor g, Operation<Void> original) {
        var current = Minecraft.getInstance().gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> screen)) {
            original.call(widget, g);
            return;
        }
        var slot = widget.slot();
        var survival = NativeSlotAdapter.get(screen);
        boolean moved = survival != null && survival.box(slot) != null;
        if (moved && !survival.visible(slot)) return;
        var container = ContainerScreenAdapter.get(screen);
        boolean adjusted = container != null && container.moved(slot);
        if (adjusted && container.cell(slot) == null) return;
        var creative = CreativeNativeAdapter.get(screen);
        var access = (InventoryScreenAccess)screen;
        int left = access.hudinfo$left(), top = access.hudinfo$top();
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(left, top);
            boolean hover = widget.isFocused() || widget.isMouseOver(g.mouseX(), g.mouseY());
            if (moved) {
                survival.transform(g, slot);
                survival.well(g, slot, hover);
            } else if (adjusted) {
                container.transform(g, slot);
                container.decorateSlot(g, slot, hover);
            } else if (creative != null) {
                if (creative.moved(slot)) {
                    creative.slotTransform(g, slot);
                    if (creative.truePresentation()) {
                        creative.paintWell(g, slot.x-1, slot.y-1, 18, 18,
                            creative.plan().type() == net.minecraft.world.item.CreativeModeTab.Type.INVENTORY
                            && slot.index == 46);
                    } else {
                        var tabs = (net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)screen;
                        g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, tabs.getSelectedTab().getBackgroundTexture(),
                            slot.x-1, slot.y-1, (float)(slot.x-1), (float)(slot.y-1), 18, 18, 256, 256);
                    }
                }
                if (creative.moved(slot) || creative.truePresentation()) creative.decorateSlot(g, slot, hover);
            }
            pose.translate(-left, -top);
            original.call(widget, g);
            pose.translate(left, top);
            ProtectionControls.decorate(g, slot);
        } finally {
            pose.popMatrix();
        }
    }
}
