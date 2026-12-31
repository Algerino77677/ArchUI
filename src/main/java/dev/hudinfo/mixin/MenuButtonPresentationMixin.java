package dev.hudinfo.mixin;
import dev.hudinfo.menu.NativeMenus;import net.minecraft.client.Minecraft;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.components.*;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Keeps AbstractWidget's hover, tooltip, narration, focus and callbacks; styles only its native content pass. */
@Mixin(AbstractButton.class) public abstract class MenuButtonPresentationMixin {

 @Inject(method="extractWidgetRenderState",at=@At("HEAD"),cancellable=true)private void hudinfo$menuButton(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){var binding=NativeMenus.binding(Minecraft.getInstance().gui.screen());var list=dev.hudinfo.menu.ListScreens.state(Minecraft.getInstance().gui.screen());if(list!=null&&list.button((AbstractWidget)(Object)this,g,x,y,((MenuWidgetAccess)this).hudinfo$menuAlpha())){ci.cancel();return;}if(binding!=null&&binding.drawButton((AbstractWidget)(Object)this,g,x,y,((MenuWidgetAccess)this).hudinfo$menuAlpha()))ci.cancel();}
 @Inject(method="extractDefaultSprite",at=@At("HEAD"),cancellable=true)private void hudinfo$menuSprite(GuiGraphicsExtractor g,CallbackInfo ci){var binding=NativeMenus.binding(Minecraft.getInstance().gui.screen());if(binding!=null&&binding.drawSpriteBackground((AbstractWidget)(Object)this,g))ci.cancel();}
}
