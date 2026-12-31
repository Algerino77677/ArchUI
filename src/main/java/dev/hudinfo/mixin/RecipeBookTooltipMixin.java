package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.recipe.RecipeBookAdapter;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;
import java.util.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Native widget tooltips position against widget bounds, outside the render pose. */
@Mixin(WidgetTooltipHolder.class)
public abstract class RecipeBookTooltipMixin {
    @WrapOperation(method="refreshTooltipForNextRenderPass",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/WidgetTooltipHolder;createTooltipPositioner(Lnet/minecraft/client/gui/navigation/ScreenRectangle;ZZ)Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;"))
    private ClientTooltipPositioner positioner(WidgetTooltipHolder holder,ScreenRectangle rectangle,boolean hovered,boolean focused,Operation<ClientTooltipPositioner> original){
        var a=RecipeBookAdapter.get(Minecraft.getInstance().gui.screen());
        if(a==null||!a.rendering())return original.call(holder,rectangle,hovered,focused);
        var r=a.plan().project(new Rect(rectangle.left(),rectangle.top(),rectangle.width(),rectangle.height()));
        return original.call(holder,new ScreenRectangle(r.x(),r.y(),r.width(),r.height()),hovered,focused);
    }
    @WrapOperation(method="refreshTooltipForNextRenderPass",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;IIZLnet/minecraft/resources/Identifier;)V"))
    private void cursor(GuiGraphicsExtractor g,Font font,List<?> lines,Optional<?> component,ClientTooltipPositioner positioner,int x,int y,boolean focused,Identifier style,Operation<Void> original){
        var a=RecipeBookAdapter.get(Minecraft.getInstance().gui.screen());
        original.call(g,font,lines,component,positioner,a!=null&&a.rendering()?a.mouseX():x,a!=null&&a.rendering()?a.mouseY():y,focused,style);
    }
}
