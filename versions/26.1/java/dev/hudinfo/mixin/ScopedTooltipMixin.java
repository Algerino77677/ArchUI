package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hudinfo.compat.ScopedTooltip;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractWidget.class)
abstract class ScopedTooltipMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/WidgetTooltipHolder;refreshTooltipForNextRenderPass(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIZZLnet/minecraft/client/gui/navigation/ScreenRectangle;)V"))
    private void hudinfo$tooltip(WidgetTooltipHolder holder, GuiGraphicsExtractor graphics, int x, int y,
                                 boolean hovered, boolean focused, ScreenRectangle rect, Operation<Void> original) {
        if ((Object) this instanceof ScopedTooltip owner)
            owner.hudinfo$withObstacles(() -> original.call(holder, graphics, x, y, hovered, focused, rect));
        else original.call(holder, graphics, x, y, hovered, focused, rect);
    }
}
