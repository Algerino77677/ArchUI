package dev.hudinfo.mixin;
import dev.hudinfo.vanilla.HudMessageAccess;
import net.minecraft.client.Minecraft;import net.minecraft.client.gui.Hud;import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Source-world metadata only; native components/timing/Clear/Reset remain untouched. */
@Mixin(Hud.class) public abstract class HudMessagesMixin implements HudMessageAccess {
 @Shadow private Component overlayMessageString,title,subtitle;
 @Shadow private int overlayMessageTime,titleTime,titleFadeInTime,titleStayTime,titleFadeOutTime;
 @Shadow private boolean animateOverlayMessageColor;
 @Unique private java.lang.ref.WeakReference<Object> hudinfo$actionSourceWorld,hudinfo$titleSourceWorld;
 @Inject(method="setOverlayMessage",at=@At("HEAD")) private void hudinfo$actionSource(Component text,boolean rainbow,CallbackInfo ci){hudinfo$actionSourceWorld=new java.lang.ref.WeakReference<>(Minecraft.getInstance().level);}
 @Inject(method="setTitle",at=@At("HEAD")) private void hudinfo$titleSource(Component text,CallbackInfo ci){hudinfo$titleSourceWorld=new java.lang.ref.WeakReference<>(Minecraft.getInstance().level);}
 @Inject(method="onDisconnected",at=@At("HEAD")) private void hudinfo$disconnected(CallbackInfo ci){hudinfo$actionSourceWorld=null;hudinfo$titleSourceWorld=null;}
 public Component hudinfo$actionText(){return overlayMessageString;}public int hudinfo$actionTime(){return overlayMessageTime;}public boolean hudinfo$actionRainbow(){return animateOverlayMessageColor;}
 public Component hudinfo$titleText(){return title;}public Component hudinfo$subtitleText(){return subtitle;}public int hudinfo$titleTime(){return titleTime;}
 public int hudinfo$fadeIn(){return titleFadeInTime;}public int hudinfo$stay(){return titleStayTime;}public int hudinfo$fadeOut(){return titleFadeOutTime;}
 public Object hudinfo$actionWorld(){return hudinfo$actionSourceWorld==null?null:hudinfo$actionSourceWorld.get();}public Object hudinfo$titleWorld(){return hudinfo$titleSourceWorld==null?null:hudinfo$titleSourceWorld.get();}
}
