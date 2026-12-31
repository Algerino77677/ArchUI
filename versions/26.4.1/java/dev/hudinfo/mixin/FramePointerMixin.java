package dev.hudinfo.mixin;

import dev.hudinfo.platform.Frame;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiGraphicsExtractor.class)
abstract class FramePointerMixin implements Frame.Pointer {
    @Shadow private boolean mouseSuppressed;
    @Unique private long archui$pointer = Long.MIN_VALUE;

    @Override public long archui$exchange(long value) {
        long previous = archui$pointer;
        archui$pointer = value;
        return previous;
    }

    @Inject(method = "mouseX", at = @At("HEAD"), cancellable = true)
    private void archui$x(CallbackInfoReturnable<Integer> out) {
        if (!mouseSuppressed && archui$pointer != Long.MIN_VALUE)
            out.setReturnValue((int)(archui$pointer >> 32));
    }

    @Inject(method = "mouseY", at = @At("HEAD"), cancellable = true)
    private void archui$y(CallbackInfoReturnable<Integer> out) {
        if (!mouseSuppressed && archui$pointer != Long.MIN_VALUE)
            out.setReturnValue((int)archui$pointer);
    }
}
