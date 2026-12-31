package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.screens.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LevelLoadingScreen.class)public abstract class TerrainPresentationMixin {
 @Inject(method="drawProgressBar",at=@At("HEAD"),cancellable=true)private void hudinfo$bar(GuiGraphicsExtractor g,int x,int y,int w,int h,float progress,CallbackInfo ci){var s=(LevelLoadingScreen)(Object)this;if(s.getClass()!=LevelLoadingScreen.class||!s.children().isEmpty()||!Float.isFinite(progress)||progress<0||progress>1)return;var o=LoadingPresentation.options(s);if(o!=null){LoadingPresentation.bar(g,o,x,y,w,h,progress*100);ci.cancel();}}
}
