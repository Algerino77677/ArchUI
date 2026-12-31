package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Presentation only, plus cancellation of stale gestures; original Slot and input API remain intact. */
@Mixin(AbstractContainerScreen.class)
public abstract class NativeSlotScreenMixin {
    @Shadow protected Slot hoveredSlot;
    @Shadow private Slot getHoveredSlot(double x,double y){throw new AssertionError();}
    @WrapMethod(method="extractSlot")
    private void slot(GuiGraphicsExtractor g,Slot slot,int mx,int my,Operation<Void> original){
        var a=NativeSlotAdapter.get(this);if(a==null||a.box(slot)==null){original.call(g,slot,mx,my);return;}if(!a.visible(slot))return;
        g.pose().pushMatrix();try{a.transform(g,slot);a.well(g,slot,slot==hoveredSlot);original.call(g,slot,mx,my);}finally{g.pose().popMatrix();}
    }
    @WrapMethod(method={"extractSlotHighlightBack","extractSlotHighlightFront"})
    private void highlight(GuiGraphicsExtractor g,Operation<Void> original){
        var a=NativeSlotAdapter.get(this);if(a==null||a.box(hoveredSlot)==null){original.call(g);return;}
        g.pose().pushMatrix();try{a.transform(g,hoveredSlot);original.call(g);}finally{g.pose().popMatrix();}
    }
    @Inject(method="isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z",at=@At("HEAD"),cancellable=true)
    private void hover(Slot slot,double x,double y,CallbackInfoReturnable<Boolean> cir){var a=NativeSlotAdapter.get(this);if(a!=null&&a.box(slot)!=null){var r=a.bounds(slot);cir.setReturnValue(r!=null&&r.contains(x,y));}}
    @WrapOperation(method={"mouseClicked","mouseReleased"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DDII)Z"))
    private boolean outside(AbstractContainerScreen<?> screen,double x,double y,int left,int top,Operation<Boolean> original){var a=NativeSlotAdapter.get(this);return a!=null&&a.contains(x,y)?false:original.call(screen,x,y,left,top);}
    @WrapMethod(method="mouseClicked")
    private boolean press(MouseButtonEvent e,boolean twice,Operation<Boolean> original){var a=NativeSlotAdapter.get(this);if(a!=null){a.prepare();a.begin();if(!a.canOperate()||(a.retired(e.x(),e.y())||a.decoration(e.x(),e.y()))){a.cancel();return true;}if(a.active())hoveredSlot=getHoveredSlot(e.x(),e.y());}boolean result=original.call(e,twice);if(a!=null)a.afterPress();return result;}
    @WrapMethod(method="mouseDragged")
    private boolean drag(MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=NativeSlotAdapter.get(this);if(a!=null){a.prepare();if(!a.canOperate()||!a.safe()){a.cancel();return true;}}return original.call(e,dx,dy);}
    @WrapMethod(method="mouseReleased")
    private boolean release(MouseButtonEvent e,Operation<Boolean> original){var a=NativeSlotAdapter.get(this);try{if(a!=null){a.prepare();if(!a.canOperate()||!a.safe()||(a.retired(e.x(),e.y())||a.decoration(e.x(),e.y()))){a.cancel();return true;}}return original.call(e);}finally{if(a!=null)a.clearGesture();}}
    @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true)
    private void key(KeyEvent e,CallbackInfoReturnable<Boolean> cir){var a=NativeSlotAdapter.get(this);if(a==null)return;a.prepare();if(!a.canOperate()&&e.key()!=com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){cir.setReturnValue(true);return;}refreshHover();if(!a.active())return;if(a.holding()){a.cancel();if(e.key()!=com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE)cir.setReturnValue(true);}}
    @Inject(method="mouseScrolled",at=@At("HEAD"),cancellable=true)
    private void scroll(double x,double y,double h,double v,CallbackInfoReturnable<Boolean> cir){var a=NativeSlotAdapter.get(this);if(a==null)return;a.prepare();if(!a.canOperate()||a.holding()){a.cancel();cir.setReturnValue(true);return;}if(a.active())hoveredSlot=getHoveredSlot(x,y);}
    @Unique private void refreshHover(){var c=Minecraft.getInstance();var s=c.gui.screen();hoveredSlot=getHoveredSlot(c.mouseHandler.xpos()*s.width/c.getWindow().getWidth(),c.mouseHandler.ypos()*s.height/c.getWindow().getHeight());}
}
