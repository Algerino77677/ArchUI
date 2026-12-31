package dev.hudinfo.mixin;
import dev.hudinfo.ui.StudioCoordinates;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(GuiGraphicsExtractor.class)
public abstract class StudioGraphicsCoordinatesMixin {
 @Inject(method="guiWidth",at=@At("HEAD"),cancellable=true)private void width(CallbackInfoReturnable<Integer> c){if(StudioCoordinates.shell())c.setReturnValue(StudioCoordinates.metrics().width());}
 @Inject(method="guiHeight",at=@At("HEAD"),cancellable=true)private void height(CallbackInfoReturnable<Integer> c){if(StudioCoordinates.shell())c.setReturnValue(StudioCoordinates.metrics().height());}
}
