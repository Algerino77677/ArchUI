package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.screens.ProgressScreen;import net.minecraft.network.chat.Component;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ProgressScreen.class)public abstract class ProgressPresentationMixin implements LoadingStateAccess {
 @Shadow private Component header;@Shadow private Component stage;@Shadow private int progress;@Shadow private boolean stop;@Unique private boolean hudinfo$percent;
 public Component hudinfo$header(){return header;}public Component hudinfo$stage(){return stage;}public int hudinfo$progress(){return progress;}public boolean hudinfo$stopped(){return stop;}public boolean hudinfo$hasPercent(){return hudinfo$percent;}
 @Inject(method="progressStagePercentage",at=@At("HEAD"))private void hudinfo$received(int value,CallbackInfo ci){hudinfo$percent=true;}
 @Inject(method="progressStage",at=@At("TAIL"))private void hudinfo$stage(Component value,CallbackInfo ci){hudinfo$percent=false;}
 @Inject(method="extractRenderState",at=@At("HEAD"),cancellable=true)private void hudinfo$render(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){if(LoadingPresentation.progress((ProgressScreen)(Object)this,g))ci.cancel();}
}
