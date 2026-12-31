package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hudinfo.inventory.container.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the two audited Chest texture draws. The native backdrop and other callbacks still run. */
@Mixin(ContainerScreen.class)
public abstract class ChestPresentationMixin {
    @WrapOperation(method="extractBackground",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
    private void artwork(GuiGraphicsExtractor g,RenderPipeline pipeline,Identifier texture,int x,int y,float u,float v,int width,int height,int tw,int th,Operation<Void> original){
        var adapter=ContainerScreenAdapter.get(this);if(adapter!=null){adapter.prepare();if(adapter.presentation().active()){
            if(NativeGuiResources.matches((net.minecraft.client.gui.screens.Screen)(Object)this,ContainerPresentationDescriptor.CHEST_27.nativeArtwork(),texture))return;
            adapter.presentation().rejectArtwork();
        }}original.call(g,pipeline,texture,x,y,u,v,width,height,tw,th);
    }
}
