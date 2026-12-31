package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.PointerOptions;
import dev.hudinfo.hud.CrosshairStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Hud.class)
abstract class CrosshairLayerMixin {
    @WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void hudinfo$crosshair(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, Operation<Void> original) {
        var app = HudInfoClient.instance();
        if (app == null || !app.configs().current().enabled || !CrosshairStyle.drawLive(graphics,
                x + width / 2, y + height / 2, app.pointer(PointerOptions.CROSSHAIR))) {
            original.call(graphics, pipeline, sprite, x, y, width, height);
        }
    }
}
