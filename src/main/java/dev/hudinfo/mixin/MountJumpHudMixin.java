package dev.hudinfo.mixin;
import dev.hudinfo.HudInfoClient;import dev.hudinfo.vanilla.VanillaPart;import net.minecraft.client.DeltaTracker;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.contextualbar.JumpableVehicleBar;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(JumpableVehicleBar.class) abstract class MountJumpHudMixin {
 @Inject(method="extractBackground",at=@At("HEAD"),cancellable=true) private void hudinfo$jump(GuiGraphicsExtractor g,DeltaTracker delta,CallbackInfo ci){var app=HudInfoClient.instance();if(((Object)this).getClass()==JumpableVehicleBar.class&&app!=null&&app.vanillaHud().panels().context().render(g,VanillaPart.MOUNT_JUMP))ci.cancel();}
}
