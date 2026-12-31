package dev.hudinfo.mixin;
import dev.hudinfo.menu.NativeMenus;import net.minecraft.client.gui.screens.PauseScreen;import net.minecraft.client.gui.GuiGraphicsExtractor;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.At;import com.llamalad7.mixinextras.injector.wrapoperation.*;
/** Suppress only native background passes; native deferred subtitles and pause bookkeeping still run. */
@Mixin(PauseScreen.class)public abstract class PauseResourceBackgroundMixin {
 @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/PauseScreen;extractBlurredBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))private void hudinfo$blur(PauseScreen screen,GuiGraphicsExtractor g,Operation<Void> original){var b=NativeMenus.binding(screen);if(b==null||!b.replacesBackground())original.call(screen,g);}
 @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/PauseScreen;extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))private void hudinfo$menu(PauseScreen screen,GuiGraphicsExtractor g,Operation<Void> original){var b=NativeMenus.binding(screen);if(b==null||!b.replacesBackground())original.call(screen,g);}
}
