package dev.hudinfo.mixin;
import dev.hudinfo.protection.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(value=AbstractContainerScreen.class,priority=2000)
public class ProtectionScreenMixin {
 @Inject(method="extractContents",at=@At("TAIL")) private void draw(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){ProtectionControls.draw((AbstractContainerScreen<?>)(Object)this,g,x,y);}
 @Inject(method="extractSlot",at=@At("TAIL")) private void slot(GuiGraphicsExtractor g,Slot slot,int x,int y,CallbackInfo ci){ProtectionControls.decorate(g,slot);}
 @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)private void press(MouseButtonEvent e,boolean twice,CallbackInfoReturnable<Boolean> ci){if(ProtectionControls.press((AbstractContainerScreen<?>)(Object)this,e))ci.setReturnValue(true);}
 @Inject(method="mouseReleased",at=@At("HEAD"),cancellable=true)private void release(MouseButtonEvent e,CallbackInfoReturnable<Boolean> ci){if(ProtectionControls.release((AbstractContainerScreen<?>)(Object)this,e))ci.setReturnValue(true);}
 @Inject(method="mouseDragged",at=@At("HEAD"),cancellable=true)private void drag(MouseButtonEvent e,double x,double y,CallbackInfoReturnable<Boolean> ci){if(ProtectionControls.holding(this))ci.setReturnValue(true);}
 @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true)private void key(KeyEvent e,CallbackInfoReturnable<Boolean> ci){if(InventoryProtection.key(e))ci.setReturnValue(true);}
}
