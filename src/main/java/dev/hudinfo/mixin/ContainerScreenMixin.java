package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Native extraction/hit geometry only; no slot mutation, packets or replacement input implementation. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Shadow protected Slot hoveredSlot;
    @Shadow protected int titleLabelX,titleLabelY,inventoryLabelX,inventoryLabelY;
    @Shadow @Final protected net.minecraft.network.chat.Component playerInventoryTitle;
    @Shadow private Slot getHoveredSlot(double x,double y){throw new AssertionError();}
    @Inject(method="extractContents",at=@At("HEAD"))
    private void prepare(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){var a=ContainerScreenAdapter.get(this);if(a!=null)a.prepare();}
    @WrapOperation(method="extractLabels",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
    private void labels(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,net.minecraft.network.chat.Component value,int x,int y,int color,boolean shadow,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a!=null&&a.presentation().active()&&(value==((Screen)(Object)this).getTitle()&&x==titleLabelX&&y==titleLabelY||value==playerInventoryTitle&&x==inventoryLabelX&&y==inventoryLabelY))return;original.call(g,font,value,x,y,color,shadow);}
    @WrapMethod(method="extractContents")
    private void contents(GuiGraphicsExtractor g,int x,int y,float delta,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a!=null&&a.widgets().rendering())original.call(g,a.widgets().mouseX(),a.widgets().mouseY(),delta);else original.call(g,x,y,delta);}
    @WrapMethod(method={"extractCarriedItem","extractTooltip"})
    private void actualCursor(GuiGraphicsExtractor g,int x,int y,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a!=null&&a.widgets().rendering())original.call(g,a.widgets().mouseX(),a.widgets().mouseY());else original.call(g,x,y);}
    @WrapOperation(method="extractContents",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void nativeChildren(AbstractContainerScreen<?> screen,GuiGraphicsExtractor g,int x,int y,float delta,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a!=null&&a.presentation().active()&&!a.widgets().active())a.backgroundsRoot(g);if(a==null||!a.widgets().active()){original.call(screen,g,x,y,delta);return;}g.pose().pushMatrix();try{a.widgets().transform(g,false);original.call(screen,g,a.widgets().nativeX(x),a.widgets().nativeY(y),delta);}finally{g.pose().popMatrix();}}
    @WrapOperation(method="extractContents",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void nativeLabels(AbstractContainerScreen<?> screen,GuiGraphicsExtractor g,int x,int y,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a==null||!a.widgets().active()){original.call(screen,g,x,y);return;}g.pose().pushMatrix();try{a.widgets().transform(g,true);original.call(screen,g,a.widgets().nativeX(x),a.widgets().nativeY(y));}finally{g.pose().popMatrix();}}
    @WrapOperation(method="mouseClicked",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean nativeChildClick(AbstractContainerScreen<?> screen,MouseButtonEvent e,boolean twice,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);return a==null||!a.widgets().active()||a.presentation().foreignAt(e.x(),e.y())?original.call(screen,e,twice):a.widgets().childClick(e,twice,(mapped,doubled)->original.call(screen,mapped,doubled));}
    @WrapOperation(method="mouseDragged",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
    private boolean nativeChildDrag(AbstractContainerScreen<?> screen,MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);return a==null||!a.widgets().active()?original.call(screen,e,dx,dy):a.widgets().childDrag(e,dx,dy,(mapped,x,y)->original.call(screen,mapped,x,y));}
    @Inject(method="extractContents",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlotHighlightBack(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void panels(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){var a=ContainerScreenAdapter.get(this);if(a!=null&&!a.presentation().active())a.backgrounds(g);}
    @WrapMethod(method="extractSlot")
    private void slot(GuiGraphicsExtractor g,Slot slot,int x,int y,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a==null||!a.moved(slot)){original.call(g,slot,x,y);return;}if(a.cell(slot)==null)return;g.pose().pushMatrix();try{a.transform(g,slot);a.decorateSlot(g,slot,slot==hoveredSlot);original.call(g,slot,x,y);}finally{g.pose().popMatrix();}}
    @WrapMethod(method={"extractSlotHighlightBack","extractSlotHighlightFront"})
    private void highlight(GuiGraphicsExtractor g,Operation<Void> original){var a=ContainerScreenAdapter.get(this);if(a==null||!a.moved(hoveredSlot)){original.call(g);return;}if(a.cell(hoveredSlot)==null)return;g.pose().pushMatrix();try{a.transform(g,hoveredSlot);original.call(g);}finally{g.pose().popMatrix();}}
    @Inject(method="isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z",at=@At("HEAD"),cancellable=true)
    private void hover(Slot slot,double x,double y,CallbackInfoReturnable<Boolean> cir){var a=ContainerScreenAdapter.get(this);if(a!=null&&a.moved(slot)){var b=a.cell(slot);cir.setReturnValue(b!=null&&b.contains(x,y));}}
    @WrapOperation(method={"mouseClicked","mouseReleased"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DDII)Z"))
    private boolean outside(AbstractContainerScreen<?> s,double x,double y,int left,int top,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);return a!=null&&a.contains(x,y)?false:original.call(s,x,y,left,top);}
    @WrapMethod(method="mouseClicked")
    private boolean press(MouseButtonEvent e,boolean twice,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);if(a!=null&&!a.extended()&&!a.holding())return original.call(e,twice);if(a!=null){a.prepareInput();if(a.presentation().foreignAt(e.x(),e.y()))return original.call(e,twice);e=a.widgets().actual(e);if(a.widgets().active()&&a.widgetAt(e.x(),e.y())&&!a.slotAt(e.x(),e.y())&&!a.widgets().gesture()){a.cancel();a.widgets().beginGesture();}if(a.retired(e.x(),e.y())||a.contains(e.x(),e.y())&&!a.slotAt(e.x(),e.y())&&!a.widgetAt(e.x(),e.y())){a.cancel();return true;}hoveredSlot=getHoveredSlot(e.x(),e.y());a.begin(hoveredSlot);}boolean result=original.call(e,twice);if(a!=null)a.afterPress();return result;}
    @WrapMethod(method="mouseDragged")
    private boolean drag(MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);if(a!=null&&!a.extended()&&!a.holding())return original.call(e,dx,dy);if(a!=null){a.prepareInput();e=a.widgets().actual(e);if(a.widgets().gesture()){if(!a.widgets().safe()){a.cancel();return true;}return original.call(e,dx,dy);}if(!a.safe()||a.retired(e.x(),e.y())||a.contains(e.x(),e.y())&&!a.slotAt(e.x(),e.y())){a.cancel();return true;}}return original.call(e,dx,dy);}
    @WrapMethod(method="mouseReleased")
    private boolean release(MouseButtonEvent e,Operation<Boolean> original){
        var a=ContainerScreenAdapter.get(this);
        try{
            if(a==null)return original.call(e);
            a.prepareInput();
            if(a.presentation().foreignAt(e.x(),e.y()))return original.call(e);
            e=a.widgets().actual(e);
            if(a.widgets().gesture())return true;
            if(!a.safe()||a.retired(e.x(),e.y())||a.contains(e.x(),e.y())&&!a.slotAt(e.x(),e.y())){
                a.cancel();
                return true;
            }
            return original.call(e);
        }finally{
            if(a!=null){a.end();a.widgets().finish();}
        }
    }
    @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true)
    private void key(KeyEvent e,CallbackInfoReturnable<Boolean> ci){var a=ContainerScreenAdapter.get(this);if(a==null||!a.extended()&&!a.holding())return;a.prepare();if(a.holding()||a.widgets().gesture()){a.cancel();if(e.key()!=com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){ci.setReturnValue(true);return;}}var c=Minecraft.getInstance();var s=c.gui.screen();hoveredSlot=getHoveredSlot(c.mouseHandler.xpos()*s.width/c.getWindow().getWidth(),c.mouseHandler.ypos()*s.height/c.getWindow().getHeight());}
}
