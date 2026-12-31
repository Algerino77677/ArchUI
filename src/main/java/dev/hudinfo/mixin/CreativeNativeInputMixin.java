package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Before Creative's own tab-release/scroll/click dispatch, not Survival routing. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeNativeInputMixin {
    @WrapOperation(method="keyPressed",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;checkHotbarKeyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean textPriority(CreativeModeInventoryScreen s,net.minecraft.client.input.KeyEvent e,Operation<Boolean> original){var a=CreativeNativeAdapter.get(s);var search=((dev.hudinfo.inventory.creative.CreativeBridge)s).hudinfo$search();return a!=null&&a.active()&&search!=null&&search.isFocused()&&search.canConsumeInput()?false:original.call(s,e);}
    @WrapMethod(method="mouseClicked") private boolean click(MouseButtonEvent e,boolean twice,Operation<Boolean> original){var a=CreativeNativeAdapter.get(this);return a==null?original.call(e,twice):a.click(e,twice,(p,d)->original.call(p,d));}
    @WrapMethod(method="mouseDragged") private boolean drag(MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=CreativeNativeAdapter.get(this);return a==null?original.call(e,dx,dy):a.drag(e,dx,dy,(p,x,y)->original.call(p,x,y));}
    @WrapMethod(method="mouseReleased") private boolean release(MouseButtonEvent e,Operation<Boolean> original){var a=CreativeNativeAdapter.get(this);return a==null?original.call(e):a.release(e,p->original.call(p));}
    @WrapMethod(method="mouseScrolled") private boolean scroll(double x,double y,double h,double v,Operation<Boolean> original){var a=CreativeNativeAdapter.get(this);return a==null?original.call(x,y,h,v):a.scroll(x,y,h,v,(nx,ny,nh,nv)->original.call(nx,ny,nh,nv));}
}
