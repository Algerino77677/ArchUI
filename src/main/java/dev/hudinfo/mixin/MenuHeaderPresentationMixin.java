package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.Minecraft;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.components.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(AbstractStringWidget.class) public abstract class MenuHeaderPresentationMixin {
 @Inject(method="extractWidgetRenderState",at=@At("HEAD"),cancellable=true)private void hudinfo$header(GuiGraphicsExtractor g,int x,int y,float d,CallbackInfo ci){var b=NativeMenus.binding(Minecraft.getInstance().gui.screen());if(b!=null&&b.drawHeader((AbstractWidget)(Object)this,g))ci.cancel();}
}
