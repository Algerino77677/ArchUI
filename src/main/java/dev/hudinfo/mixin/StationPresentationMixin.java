package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.inventory.container.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Exact station artwork only. Original process, name field, cost and item callbacks remain native. */
@Mixin({AbstractFurnaceScreen.class,ItemCombinerScreen.class,BrewingStandScreen.class,CraftingScreen.class,StonecutterScreen.class,GrindstoneScreen.class,HopperScreen.class,ShulkerBoxScreen.class,DispenserScreen.class,LoomScreen.class,CartographyTableScreen.class,EnchantmentScreen.class})
public abstract class StationPresentationMixin {
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
    private void artwork(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier texture,int x,int y,float u,float v,int width,int height,int tw,int th,Operation<Void> original){
        var a=ContainerScreenAdapter.get(this);
        if(a!=null){a.prepare();if(a.presentation().active()){
            var d=ContainerPresentationDescriptor.find(a.id()).orElseThrow();
            var nativeScreen=(dev.hudinfo.mixin.InventoryScreenAccess)this;
            if(NativeGuiResources.matches((net.minecraft.client.gui.screens.Screen)(Object)this,d.nativeArtwork(),texture)&&u==0&&v==0&&width==nativeScreen.hudinfo$width()&&height==nativeScreen.hudinfo$height())return;
            if(!NativeGuiResources.matches((net.minecraft.client.gui.screens.Screen)(Object)this,d.nativeArtwork(),texture))a.presentation().rejectArtwork();
        }}
        original.call(g,pipeline,texture,x,y,u,v,width,height,tw,th);
    }
}
