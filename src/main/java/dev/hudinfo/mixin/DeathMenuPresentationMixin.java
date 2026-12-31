package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.ActiveTextCollector;import net.minecraft.client.gui.components.Button;import net.minecraft.client.gui.screens.DeathScreen;import net.minecraft.network.chat.Component;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;import com.llamalad7.mixinextras.injector.wrapoperation.*;
@Mixin(DeathScreen.class)public abstract class DeathMenuPresentationMixin implements DeathTextAccess {
 @Shadow @Final private Component causeOfDeath;@Shadow @Final private Component deathScore;
 public Component hudinfo$cause(){return causeOfDeath;}public Component hudinfo$score(){return deathScore;}
 @WrapOperation(method="init",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/Button$Builder;build()Lnet/minecraft/client/gui/components/Button;"))private Button hudinfo$origin(Button.Builder builder,Operation<Button> original){var b=original.call(builder);((MenuScreenAccess)this).hudinfo$nativeMenuWidgets().add(b);return b;}
 @Inject(method="extractBackground",at=@At("HEAD"),cancellable=true)private void hudinfo$background(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){var b=NativeMenus.binding((DeathScreen)(Object)this);if(b!=null){b.refresh();if(b.active()){b.background(g);ci.cancel();}}}
 @Inject(method="visitText",at=@At("HEAD"),cancellable=true)private void hudinfo$text(ActiveTextCollector collector,CallbackInfo ci){if(DeathPresentation.visit((DeathScreen)(Object)this,collector))ci.cancel();}
}
