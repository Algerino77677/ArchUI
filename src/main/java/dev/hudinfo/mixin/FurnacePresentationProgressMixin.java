package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.inventory.container.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Received menu fractions, never time-to-completion or a second data provider. */
@Mixin(AbstractFurnaceScreen.class)
public abstract class FurnacePresentationProgressMixin {
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"))
    private void progress(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier sprite,int tw,int th,int u,int v,int x,int y,int width,int height,Operation<Void> original){
        var a=ContainerScreenAdapter.get(this);
        if(a==null||!a.presentation().active()||a.presentation().progressStyle().equals("NATIVE")){
            original.call(g,pipeline,sprite,tw,th,u,v,x,y,width,height);return;
        }
        boolean fuel=tw==14&&th==14;
        var menu=(AbstractFurnaceMenu)a.screen().getMenu();
        double fraction=Math.clamp(fuel?menu.getLitProgress():menu.getBurnProgress(),0,1);
        int px=a.left()+(fuel?55:79),py=a.top()+(fuel?37:34),w=fuel?16:26,h=14;
        ContainerScreenAdapter.drawProgress(g,a.presentation().progressStyle(),fraction,px,py,w,h,fuel,a.presentationStyle());
    }
}
