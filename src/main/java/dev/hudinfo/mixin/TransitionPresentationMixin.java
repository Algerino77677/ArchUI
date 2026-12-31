package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.screens.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Native status widget and focus remain untouched; only a translucent background layer. */
@Mixin(GenericMessageScreen.class)public abstract class TransitionPresentationMixin {
 @Inject(method="extractBackground",at=@At("TAIL"))private void hudinfo$background(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){var s=(GenericMessageScreen)(Object)this;if(s.getClass()!=GenericMessageScreen.class||s.children().size()!=1||s.children().getFirst().getClass()!=net.minecraft.client.gui.components.FocusableTextWidget.class)return;var o=LoadingPresentation.options(s);if(o!=null)LoadingPresentation.background(g,o);}
}
