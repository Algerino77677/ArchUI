package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.inventory.container.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.BrewingStandMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native synchronized quantities; no inferred speed, ETA or copied brewing logic. */
@Mixin(BrewingStandScreen.class)
public abstract class BrewingPresentationProgressMixin {
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"))
    private void sprite(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier sprite,int tw,int th,int u,int v,int x,int y,int width,int height,Operation<Void> original){
        var a=ContainerScreenAdapter.get(this);
        if(a==null||!a.presentation().active()||a.presentation().progressStyle().equals("NATIVE"))original.call(g,pipeline,sprite,tw,th,u,v,x,y,width,height);
    }
    @Inject(method="extractBackground",at=@At("TAIL"))
    private void progress(GuiGraphicsExtractor g,int mx,int my,float delta,CallbackInfo info){
        var a=ContainerScreenAdapter.get(this);
        if(a==null||!a.presentation().active())return;
        var menu=(BrewingStandMenu)a.screen().getMenu();
        double brew=menu.getBrewingTicks()>0&&menu.getTotalBrewingTicks()>0?1-menu.getBrewingTicks()/(double)menu.getTotalBrewingTicks():0;
        double fuel=menu.getTotalFuel()>0?menu.getFuel()/(double)menu.getTotalFuel():0;
        if(!a.presentation().progressStyle().equals("NATIVE"))ContainerScreenAdapter.drawBrewingProgress(g,a.presentation().progressStyle(),brew,fuel,a.left(),a.top(),a.presentationStyle());
        var style=a.presentationStyle();g.text(net.minecraft.client.Minecraft.getInstance().font,a.brewingStatus(),a.left()+10,a.top()+75,dev.hudinfo.theme.ThemeStyle.argb(style.text,style.textOpacity),false);
    }
}
