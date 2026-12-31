package dev.hudinfo.mixin;

import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ItemTabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemTabButton.class)
abstract class CreativeTabPaintMixin {
    @Inject(method="extractWidgetRenderState", at=@At("HEAD"))
    private void archui$tabWell(GuiGraphicsExtractor g, CallbackInfo info) {
        var button = (ItemTabButton)(Object)this;
        if (!(button.tab() instanceof TabIdentity)) return;
        var view = CreativeNativeAdapter.get(Minecraft.getInstance().gui.screen());
        if (view != null && view.truePresentation())
            view.paintTab(g,button.getX(),button.getY(),button.getWidth(),button.getHeight(),button.isSelected());
    }
}
