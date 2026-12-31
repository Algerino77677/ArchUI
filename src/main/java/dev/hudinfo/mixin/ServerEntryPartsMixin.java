package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import dev.hudinfo.theme.ThemeStyle;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.components.AbstractSelectionList;import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;import net.minecraft.resources.Identifier;import com.mojang.renderpearl.api.pipeline.RenderPipeline;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;import com.llamalad7.mixinextras.injector.wrapoperation.*;
/** Cosmetics stay inside native icon/tooltip regions. Warning sprites and native controls are always rendered. */
@Mixin(ServerSelectionList.OnlineServerEntry.class)public abstract class ServerEntryPartsMixin {
 @Shadow private Identifier statusIcon;
@WrapOperation(method="extractContent",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;"))
private java.util.List<net.minecraft.util.FormattedCharSequence> hudinfo$lineWidth(net.minecraft.client.gui.Font font,
        net.minecraft.network.chat.FormattedText value,int width,Operation<java.util.List<net.minecraft.util.FormattedCharSequence>> original){
    var options=ListScreens.rowOptions((AbstractSelectionList.Entry)(Object)this);
    return original.call(font,value,options==null?width:ListScreens.serverWrap(options,width));
}
 @Inject(method="extractIcon",at=@At("HEAD"))private void hudinfo$icon(GuiGraphicsExtractor g,int x,int y,Identifier texture,CallbackInfo ci){var o=ListScreens.rowOptions((AbstractSelectionList.Entry)(Object)this);g.pose().pushMatrix();if(o!=null){float scale=(float)o.number("iconScale");g.outline(x,y,32,32,ThemeStyle.argb(o.text("iconBorder"),o.opacity));g.pose().translate(x+16,y+16).scale(scale).translate(-x-16,-y-16);}}
 @Inject(method="extractIcon",at=@At("RETURN"))private void hudinfo$end(GuiGraphicsExtractor g,int x,int y,Identifier texture,CallbackInfo ci){g.pose().popMatrix();}
 @WrapOperation(method="extractContent",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))private void hudinfo$ping(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier sprite,int x,int y,int w,int h,Operation<Void> original){var o=ListScreens.rowOptions((AbstractSelectionList.Entry)(Object)this);if(o!=null&&sprite==statusIcon)g.fill(x-1,y-1,x+w+1,y+h+1,ThemeStyle.argb(o.text("pingBackground"),o.opacity));original.call(g,pipeline,sprite,x,y,w,h);}
}
