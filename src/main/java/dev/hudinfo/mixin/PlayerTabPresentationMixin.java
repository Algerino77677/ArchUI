package dev.hudinfo.mixin;
import dev.hudinfo.HudInfoClient;import net.minecraft.client.gui.components.PlayerTabOverlay;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.world.scores.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Called only after the unmodified Hud Tab gate and native setVisible/narration. */
@Mixin(PlayerTabOverlay.class) abstract class PlayerTabPresentationMixin {
 @Inject(method="extractRenderState",at=@At("HEAD"),cancellable=true) private void hudinfo$present(GuiGraphicsExtractor g,int width,Scoreboard board,Objective objective,CallbackInfo ci){var app=HudInfoClient.instance();if(app!=null&&((Object)this).getClass()==PlayerTabOverlay.class&&app.vanillaHud().panels().tabs().render(g))ci.cancel();}
}
