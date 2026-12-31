package dev.hudinfo.mixin;

import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import dev.hudinfo.config.NativeSlotOptions.Part;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Native background/model call sites; all model data and item operations remain vanilla. */
@Mixin(InventoryScreen.class)
public abstract class NativeSlotBackgroundMixin {
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
    private void survivalArtwork(GuiGraphicsExtractor g,com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,net.minecraft.resources.Identifier texture,int x,int y,float u,float v,int w,int h,int tw,int th,Operation<Void> original){
        var p=dev.hudinfo.inventory.studio.SurvivalPresentation.get(this);if(p!=null){p.prepare();var a=NativeSlotAdapter.get(this);if(a!=null)a.prepare();if(p.active()){if(dev.hudinfo.inventory.container.NativeGuiResources.matches((net.minecraft.client.gui.screens.Screen)(Object)this,dev.hudinfo.inventory.studio.SurvivalPresentation.ARTWORK,texture)){p.background(g);return;}p.rejectArtwork();if(a!=null)a.prepare();}}
        original.call(g,pipeline,texture,x,y,u,v,w,h,tw,th);
    }
    @Inject(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V",shift=At.Shift.AFTER))
    private void background(GuiGraphicsExtractor g,int mx,int my,float delta,CallbackInfo ci){var a=NativeSlotAdapter.get(this);if(a!=null){a.prepare();a.eraseOldWells(g);}}
    @WrapOperation(method="extractLabels",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
    private void labels(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,net.minecraft.network.chat.Component text,int x,int y,int color,boolean shadow,Operation<Void> original){var a=NativeSlotAdapter.get(this);if(a!=null&&a.part(Part.CRAFTING)!=null&&text==((InventoryScreen)(Object)this).getTitle()&&x==((InventoryScreenAccess)this).hudinfo$titleLabelX()&&y==((InventoryScreenAccess)this).hudinfo$titleLabelY())return;original.call(g,font,text,x,y,color,shadow);}
    @Inject(method="getRecipeBookButtonPosition",at=@At("RETURN"),cancellable=true)
    private void bookButton(CallbackInfoReturnable<ScreenPosition> cir){var a=NativeSlotAdapter.get(this);if(a!=null){a.prepare();var r=a.part(Part.RECIPE_BUTTON);if(r!=null)cir.setReturnValue(new ScreenPosition(r.x(),r.y()));}}
    @org.spongepowered.asm.mixin.Unique private int ownerModelBackground(){var p=dev.hudinfo.inventory.studio.SurvivalPresentation.get(this);return p!=null&&p.active()?p.modelBackground():0xFF000000;}
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"))
    private void model(GuiGraphicsExtractor g,int x1,int y1,int x2,int y2,int size,float offset,float mx,float my,LivingEntity player,Operation<Void> original){
        var a=NativeSlotAdapter.get(this);var r=a==null?null:a.part(Part.MODEL);if(r==null){original.call(g,x1,y1,x2,y2,size,offset,mx,my,player);return;}if(!a.modelVisible())return;
        g.pose().pushMatrix();try{g.enableScissor(r.x(),r.y(),r.x()+r.width(),r.y()+r.height());try{g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),ownerModelBackground());original.call(g,r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),(int)Math.round(30*a.modelScale()),offset,mx,my,player);}finally{g.disableScissor();}}finally{g.pose().popMatrix();}
    }
}
