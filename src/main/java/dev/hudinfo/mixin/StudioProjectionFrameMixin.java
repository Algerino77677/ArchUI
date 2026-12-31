package dev.hudinfo.mixin;
import net.minecraft.client.gui.Hud;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.At;import org.spongepowered.asm.mixin.injection.Inject;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Natural HUD extraction owns each ephemeral projection frame. No additional render pass. */
@Mixin(Hud.class) public abstract class StudioProjectionFrameMixin {
 @Inject(method="extractRenderState",at=@At("HEAD")) private void hudinfo$projectionFrame(GuiGraphicsExtractor g,DeltaTracker delta,CallbackInfo ci){dev.hudinfo.vanilla.StudioNativeProjection.beginFrame();
  var app=dev.hudinfo.HudInfoClient.instance();
  if(app!=null&&app.vanillaHud()!=null)app.vanillaHud().status().beginFrame();}
}
