package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The native thumb is coupled to native display rows and scrollbar input. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeNativeCatalogMixin {
    @WrapOperation(method="extractLabels",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
    private void label(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,net.minecraft.network.chat.Component text,int x,int y,int color,boolean shadow,Operation<Void> original){var a=CreativeNativeAdapter.get(this);original.call(g,font,text,x,y,a!=null&&a.truePresentation()?a.labelColor():color,shadow);}
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
    private void base(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier texture,int x,int y,float u,float v,int w,int h,int tw,int th,Operation<Void> original){
        var a=CreativeNativeAdapter.get(this);
        if(a!=null&&a.truePresentation()&&u==0&&v==0&&w==195&&h==136){a.paintBase(g,x,y,w,h);return;}
        original.call(g,pipeline,texture,x,y,u,v,w,h,tw,th);
    }
    @WrapOperation(method="extractTabButton",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void tab(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier sprite,int x,int y,int w,int h,Operation<Void> original){
        var a=CreativeNativeAdapter.get(this);if(a!=null&&a.truePresentation()){a.paintTab(g,x,y+(y<a.top()?-4:4),w,h,sprite.getPath().contains("selected")&&!sprite.getPath().contains("unselected"));return;}original.call(g,pipeline,sprite,x,y,w,h);
    }
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void thumb(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier sprite,int x,int y,int w,int h,Operation<Void> original){var a=CreativeNativeAdapter.get(this);if(a!=null&&a.truePresentation()&&!a.catalogMoved()){a.paintWell(g,x,y,w,h,false);return;}if(a==null||!a.catalogMoved()){original.call(g,pipeline,sprite,x,y,w,h);return;}g.pose().pushMatrix();try{a.paneTransform(g,"catalog");if(!a.truePresentation())g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)this).getSelectedTab().getBackgroundTexture(),a.left()+175,a.top()+18,175f,18f,14,112,256,256);if(a.truePresentation())a.paintWell(g,x,y,w,h,false);else original.call(g,pipeline,sprite,x,y,w,h);}finally{g.pose().popMatrix();}}
    @WrapMethod(method="insideScrollbar") private boolean hover(double x,double y,Operation<Boolean> original){var a=CreativeNativeAdapter.get(this);if(a==null||!a.catalogMoved()||!a.rendering())return original.call(x,y);return a.catalogContains(a.mouseX(),a.mouseY())&&original.call((double)a.catalogX(a.mouseX()),(double)a.catalogY(a.mouseY()));}
}
