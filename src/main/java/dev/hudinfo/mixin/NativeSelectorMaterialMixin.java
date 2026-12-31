package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import dev.hudinfo.theme.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(GuiGraphicsExtractor.class)
public abstract class NativeSelectorMaterialMixin {
 @WrapMethod(method="blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V")
 private void selector(RenderPipeline pipeline,Identifier sprite,int x,int y,int w,int h,Operation<Void> original){var a=ContainerScreenAdapter.get(Minecraft.getInstance().gui.screen());if(a!=null&&a.presentation().active()&&a.widgets().background()&&sprite.getNamespace().equals("minecraft")){String key=sprite.getPath();if(key.startsWith("container/stonecutter/")||key.startsWith("container/loom/")||key.startsWith("container/enchanting_table/enchantment_slot")){if(key.contains("recipe")||key.contains("pattern")||key.contains("enchantment_slot")||key.contains("scroller")){var g=(GuiGraphicsExtractor)(Object)this;var st=a.presentationStyle();NativeSurface.button(g,x,y,w,h,st,a.presentationOpacity(),key.endsWith("highlighted"),key.endsWith("selected"),!key.endsWith("disabled"));if(key.contains("scroller"))g.fill(x+w/2-1,y+3,x+w/2+1,y+h-3,ThemeStyle.argb(st.accent,.8));return;}}}var survival=dev.hudinfo.inventory.studio.SurvivalPresentation.get(Minecraft.getInstance().gui.screen());var book=dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(Minecraft.getInstance().gui.screen());if(sprite.getNamespace().equals("minecraft")&&sprite.getPath().startsWith("recipe_book/")&&((book!=null&&book.rendering())||(survival!=null&&survival.active()))){String key=sprite.getPath();if(key.contains("slot_")||key.equals("recipe_book/tab")||key.equals("recipe_book/tab_selected")){var st=survival!=null&&survival.active()?dev.hudinfo.HudInfoClient.instance().inventoryInfo().style(dev.hudinfo.inventory.studio.InventoryPart.GRID):a.presentationStyle();NativeSurface.button((GuiGraphicsExtractor)(Object)this,x,y,w,h,st,1,key.endsWith("highlighted"),key.endsWith("selected")||key.contains("craftable")&&!key.contains("uncraftable"),!key.contains("uncraftable"));return;}}original.call(pipeline,sprite,x,y,w,h);}
}
