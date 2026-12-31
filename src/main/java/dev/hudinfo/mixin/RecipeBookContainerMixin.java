package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.inventory.recipe.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(AbstractContainerScreen.class)
public abstract class RecipeBookContainerMixin {
    @WrapMethod(method="mouseReleased")
    private boolean release(MouseButtonEvent e,Operation<Boolean> original){var a=RecipeBookAdapter.get(this);if(a!=null){a.beforeInput();if(a.release())return true;}else if(this instanceof RecipeBookScreenAccess s&&s.hudinfo$bookConsumeRelease())return true;return original.call(e);}
    @WrapMethod(method="mouseScrolled")
    private boolean scroll(double x,double y,double h,double v,Operation<Boolean> original){var a=RecipeBookAdapter.get(this);if(a!=null){a.beforeInput();if(a.scroll(x,y))return true;}return original.call(x,y,h,v);}
}
