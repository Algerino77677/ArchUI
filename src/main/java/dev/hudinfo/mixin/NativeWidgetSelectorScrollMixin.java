package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;

/** Native scroll math is unchanged; the native gesture flag is cancelled explicitly. */
@Mixin({StonecutterScreen.class,LoomScreen.class})
public abstract class NativeWidgetSelectorScrollMixin {
    @WrapMethod(method="mouseDragged") private boolean drag(MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);if(a!=null)a.prepareInput();return a==null||!a.widgets().active()?original.call(e,dx,dy):a.widgets().drag(e,dx,dy,(mapped,x,y)->original.call(mapped,x,y));}
    @WrapMethod(method="mouseReleased") private boolean release(MouseButtonEvent e,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);if(a!=null)a.prepareInput();if(a!=null&&a.widgets().gesture()&&!a.widgets().active()){a.widgets().finish();return true;}return a==null||!a.widgets().active()?original.call(e):a.widgets().release(e,mapped->original.call(mapped));}
    @WrapMethod(method="mouseScrolled") private boolean scroll(double x,double y,double h,double v,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);if(a!=null)a.prepareInput();return a==null||!a.widgets().active()?original.call(x,y,h,v):a.widgets().scroll(x,y,h,v,(nx,ny,nh,nv)->original.call(nx,ny,nh,nv));}
}
