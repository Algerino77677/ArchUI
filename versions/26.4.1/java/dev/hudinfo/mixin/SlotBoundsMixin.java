package dev.hudinfo.mixin;

import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The same rectangle drives native focus, hover and pointer hit testing. */
@Mixin(AbstractWidget.class)
abstract class SlotBoundsMixin {
    @Inject(method="areCoordinatesInRectangle", at=@At("HEAD"), cancellable=true)
    private void archui$bounds(double x, double y, CallbackInfoReturnable<Boolean> result) {
        if (!((Object)this instanceof SlotWidget widget)) return;
        var screen = Minecraft.getInstance().gui.screen();
        var slot = widget.slot();
        var survival = NativeSlotAdapter.get(screen);
        if (survival != null && survival.box(slot) != null) {
            var box = survival.bounds(slot);
            result.setReturnValue(box != null && box.contains(x, y));
            return;
        }
        var container = ContainerScreenAdapter.get(screen);
        if (container != null && container.moved(slot)) {
            var box = container.cell(slot);
            result.setReturnValue(box != null && box.contains(x, y));
            return;
        }
        var creative = CreativeNativeAdapter.get(screen);
        if (creative != null && creative.active()) {
            if (creative.rendering()) {
                if (creative.moved(slot)) result.setReturnValue(creative.hover(slot));
            } else {
                var mouse = Minecraft.getInstance().mouseHandler;
                var window = Minecraft.getInstance().getWindow();
                if (x == mouse.getScaledXPos(window) && y == mouse.getScaledYPos(window))
                    result.setReturnValue(creative.slotAt(x, y) == slot);
            }
        }
    }
}
