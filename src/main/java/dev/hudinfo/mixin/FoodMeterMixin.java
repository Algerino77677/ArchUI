package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.HudInfoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shares the actual vanilla cell geometry, including hunger shake and HUD transforms. */
@Mixin(Hud.class)
abstract class FoodMeterMixin {
    @Inject(method = "extractFood", at = @At("HEAD"))
    private void hudinfo$prepare(GuiGraphicsExtractor graphics, Player player, int y, int right, CallbackInfo ci) {
        var app = HudInfoClient.instance();
        if (app != null) app.foodMeter().prepare(Minecraft.getInstance(), player);
    }

    @WrapOperation(method = "extractFood", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void hudinfo$cell(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, Operation<Void> original, @Local(index = 7) int cell) {
        original.call(graphics, pipeline, sprite, x, y, width, height);
        var app = HudInfoClient.instance();
        if (app != null) app.foodMeter().cell(graphics, sprite, x, y, cell);
    }
}
