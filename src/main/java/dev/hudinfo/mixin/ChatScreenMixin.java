package dev.hudinfo.mixin;
import dev.hudinfo.chat.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.components.EditBox;import net.minecraft.client.input.*;import net.minecraft.network.chat.Component;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(ChatScreen.class)public abstract class ChatScreenMixin extends Screen implements ChatScreenAccess {
 protected ChatScreenMixin(Component title){super(title);}
 @Shadow protected EditBox input;@Unique private ChatControls hudinfo$controls;
 public ChatControls hudinfo$controls(){return hudinfo$controls;}public EditBox hudinfo$composer(){return input;}
 @Inject(method="init",at=@At("TAIL"))private void hudinfo$init(CallbackInfo ci){ChatPresentation.tick(net.minecraft.client.Minecraft.getInstance());hudinfo$controls=new ChatControls(this,input);ChatPresentation.controlsChanged();}
 @Inject(method="removed",at=@At("TAIL"))
 private void hudinfo$closeLocalFilter(CallbackInfo ci){
     if(hudinfo$controls!=null&&((Object)this).getClass()==ChatScreen.class)ChatPresentation.screenClosed();
 }
 @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true)private void hudinfo$key(KeyEvent e,CallbackInfoReturnable<Boolean> c){if(hudinfo$controls!=null&&hudinfo$controls.ownsKey())c.setReturnValue(e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_TAB?super.keyPressed(e):hudinfo$controls.key(e));}
 @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)private void hudinfo$mouse(MouseButtonEvent e,boolean twice,CallbackInfoReturnable<Boolean> c){if(hudinfo$controls!=null&&hudinfo$controls.mouse(e,twice))c.setReturnValue(true);}
 @Inject(method="extractRenderState",at=@At("TAIL"))private void hudinfo$paint(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){if(hudinfo$controls!=null)hudinfo$controls.paint(g);}
 @ModifyArg(method="extractRenderState",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"),index=4)private int hudinfo$inputColor(int original){var o=ChatPresentation.options();return ChatPresentation.custom()?dev.hudinfo.theme.ThemeStyle.argb(o.text("chatInputColor"),o.number("chatInputOpacity")):original;}
}
