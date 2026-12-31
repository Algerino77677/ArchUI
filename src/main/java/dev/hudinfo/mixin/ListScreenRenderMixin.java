package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.screens.Screen;import net.minecraft.client.gui.GuiGraphicsExtractor;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Screen.class)public abstract class ListScreenRenderMixin {
 @Inject(method="extractRenderState",at=@At("HEAD"))private void hudinfo$prepare(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){ListScreens.before((Screen)(Object)this);}
 @Inject(method="extractRenderState",at=@At("TAIL"))private void hudinfo$empty(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){
  var state=ListScreens.state((Screen)(Object)this);
  if(state!=null)state.emptyResult(g);
 }
 @Inject(method="extractBackground",at=@At("TAIL"))private void hudinfo$background(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){var s=ListScreens.state((Screen)(Object)this);if(s!=null)s.background(g);}
}
