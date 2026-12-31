package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
/** Carried item belongs to actual screen coordinates, outside the native surface pose. */
@Mixin(AbstractContainerScreen.class)
public abstract class CreativeNativeCursorMixin {
    @WrapMethod(method="extractCarriedItem") private void carried(GuiGraphicsExtractor g,int x,int y,Operation<Void> original){var a=CreativeNativeAdapter.get(this);if(a==null||!a.rendering()){original.call(g,x,y);return;}g.pose().pushMatrix();try{a.inverse(g);original.call(g,a.mouseX(),a.mouseY());}finally{g.pose().popMatrix();}}
}
