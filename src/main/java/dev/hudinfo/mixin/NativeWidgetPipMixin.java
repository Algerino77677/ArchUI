package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.inventory.container.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.model.object.banner.BannerFlagModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.joml.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** These PIP viewports and deferred tooltip anchors explicitly do not consume the pose. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class NativeWidgetPipMixin {
    private static ContainerScreenAdapter active(){var a=ContainerScreenAdapter.get(Minecraft.getInstance().gui.screen());return a!=null&&a.widgets().rendering()?a:null;}
    @WrapMethod(method="entity")
    private void entity(EntityRenderState state,float size,Vector3fc translation,Quaternionfc rotation,Quaternionfc override,int x1,int y1,int x2,int y2,Operation<Void> original){var creative=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(Minecraft.getInstance().gui.screen());if(creative!=null&&creative.background()){var l=creative.plan();original.call(state,(float)(size*l.scale()),translation,rotation,override,l.x(x1,creative.left()),l.y(y1,creative.top()),l.x(x2,creative.left()),l.y(y2,creative.top()));return;}var a=active();if(a!=null&&a.widgets().background()){var l=a.nativeWidgets();original.call(state,(float)(size*l.scale()),translation,rotation,override,l.x(x1,a.left()),l.y(y1,a.top()),l.x(x2,a.left()),l.y(y2,a.top()));}else original.call(state,size,translation,rotation,override,x1,y1,x2,y2);}
    @WrapMethod(method="book")
    private void book(BookModel model,Identifier texture,float scale,float flip,float open,int x1,int y1,int x2,int y2,Operation<Void> original){var a=active();if(a!=null&&a.widgets().background()){var l=a.nativeWidgets();original.call(model,texture,(float)(scale*l.scale()),flip,open,l.x(x1,a.left()),l.y(y1,a.top()),l.x(x2,a.left()),l.y(y2,a.top()));}else original.call(model,texture,scale,flip,open,x1,y1,x2,y2);}
    @WrapMethod(method="bannerPattern")
    private void banner(BannerFlagModel model,DyeColor color,BannerPatternLayers layers,int x1,int y1,int x2,int y2,Operation<Void> original){var a=active();if(a!=null&&a.widgets().background()){var l=a.nativeWidgets();original.call(model,color,layers,l.x(x1,a.left()),l.y(y1,a.top()),l.x(x2,a.left()),l.y(y2,a.top()));}else original.call(model,color,layers,x1,y1,x2,y2);}
    @ModifyVariable(method="setTooltipForNextFrame",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private int tooltipX(int x){var recipe=dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(Minecraft.getInstance().gui.screen());if(recipe!=null&&(recipe.rendering()||recipe.tooltip()))return recipe.mouseX();var creative=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(Minecraft.getInstance().gui.screen());if(creative!=null&&creative.rendering())return creative.mouseX();var a=active();return a==null?x:a.widgets().mouseX();}
    @ModifyVariable(method="setTooltipForNextFrame",at=@At("HEAD"),argsOnly=true,ordinal=1)
    private int tooltipY(int y){var recipe=dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(Minecraft.getInstance().gui.screen());if(recipe!=null&&(recipe.rendering()||recipe.tooltip()))return recipe.mouseY();var creative=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(Minecraft.getInstance().gui.screen());if(creative!=null&&creative.rendering())return creative.mouseY();var a=active();return a==null?y:a.widgets().mouseY();}
}


