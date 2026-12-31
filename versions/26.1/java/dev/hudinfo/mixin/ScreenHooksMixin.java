package dev.hudinfo.mixin;

import dev.hudinfo.compat.ScreenHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenHooksMixin implements ScreenHooks {
    @Unique private final Callbacks<Paint> hudinfo$paint = new Callbacks<>();
    @Unique private final Callbacks<Typing> hudinfo$chars = new Callbacks<>();

    public Callbacks<Paint> hudinfo$foreground() { return hudinfo$paint; }
    public Callbacks<Typing> hudinfo$typing() { return hudinfo$chars; }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
    private void hudinfo$beforeTooltips(GuiGraphicsExtractor graphics, int x, int y, float delta, CallbackInfo info) {
        ScreenHooks.draw((Screen) (Object) this, graphics, x, y, delta);
    }
}
