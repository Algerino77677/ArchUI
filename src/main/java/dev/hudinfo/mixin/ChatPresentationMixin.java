package dev.hudinfo.mixin;
import dev.hudinfo.chat.*;import net.minecraft.client.gui.components.ChatComponent;import net.minecraft.client.multiplayer.chat.GuiMessage;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(ChatComponent.class)public abstract class ChatPresentationMixin {
 @Inject(method="addMessageToQueue",at=@At("TAIL"))private void hudinfo$received(GuiMessage m,CallbackInfo ci){ChatPresentation.received(m);}
 @Inject(method="refreshTrimmedMessages",at=@At("TAIL"))private void hudinfo$refresh(CallbackInfo ci){ChatPresentation.linesChanged();}
 @Inject(method="addMessageToDisplayQueue",at=@At("TAIL"))private void hudinfo$line(GuiMessage m,CallbackInfo ci){ChatPresentation.linesChanged();}
 @Inject(method="clearMessages",at=@At("TAIL"))private void hudinfo$clear(boolean history,CallbackInfo ci){ChatPresentation.clearIndex();}
 @ModifyVariable(method="extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",at=@At("HEAD"),argsOnly=true)private ChatComponent.ChatGraphicsAccess hudinfo$graphics(ChatComponent.ChatGraphicsAccess g){return ChatPresentation.wrap((ChatComponent)(Object)this,g);}
 @Inject(method="getWidth()I",at=@At("RETURN"),cancellable=true)private void hudinfo$width(CallbackInfoReturnable<Integer> c){c.setReturnValue(ChatPresentation.width(c.getReturnValue()));}
 @Inject(method="getHeight",at=@At("RETURN"),cancellable=true)private void hudinfo$height(CallbackInfoReturnable<Integer> c){c.setReturnValue(ChatPresentation.height(c.getReturnValue()));}
 @Inject(method="getScale",at=@At("RETURN"),cancellable=true)private void hudinfo$scale(CallbackInfoReturnable<Double> c){c.setReturnValue(ChatPresentation.scale(c.getReturnValue()));}
 @Inject(method="getLinesPerPage",at=@At("RETURN"),cancellable=true)private void hudinfo$rows(CallbackInfoReturnable<Integer> c){c.setReturnValue(ChatPresentation.rows(c.getReturnValue()));}
 @ModifyArg(method="extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;timeBased(I)Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;"),index=0)private int hudinfo$fade(int tick){return ChatPresentation.custom()&&!ChatPresentation.options().flag("chatFade")?0:tick;}
}
