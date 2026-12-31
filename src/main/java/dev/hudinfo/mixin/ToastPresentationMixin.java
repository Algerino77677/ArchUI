package dev.hudinfo.mixin;
import dev.hudinfo.notification.NativeNotifications;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.Font;import net.minecraft.client.gui.components.toasts.Toast;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;
@Mixin(targets="net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")public abstract class ToastPresentationMixin {
 @Redirect(method="extractRenderState",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/toasts/Toast;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;J)V"))private void hudinfo$toast(Toast toast,GuiGraphicsExtractor g,Font f,long time,GuiGraphicsExtractor original,int width){NativeNotifications.render((ToastNativeAccess.Instance)(Object)this,toast,g,f,time,width);}
}
