package dev.hudinfo.mixin;
import dev.hudinfo.protection.ProtectionControls;
import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=CreativeModeInventoryScreen.class,priority=2000)
public class CreativeProtectionControlsMixin {
 @Inject(method="handleHotbarLoadOrSave",at=@At("HEAD"),cancellable=true)
 private static void guardLoad(net.minecraft.client.Minecraft mc,int row,boolean load,boolean save,CallbackInfo ci){
     if(load&&InventoryProtection.vetoHotbarLoad(mc))ci.cancel();
 }
 @Inject(method="slotClicked",at=@At("HEAD"),cancellable=true)
 private void guardedCreative(Slot slot,int id,int button,ContainerInput action,CallbackInfo ci){if(InventoryProtection.vetoCreative((CreativeModeInventoryScreen)(Object)this,slot,id,button,action))ci.cancel();}
 @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)private void press(MouseButtonEvent e,boolean twice,CallbackInfoReturnable<Boolean> ci){if(ProtectionControls.press((AbstractContainerScreen<?>)(Object)this,e))ci.setReturnValue(true);}
 @Inject(method="mouseReleased",at=@At("HEAD"),cancellable=true)private void release(MouseButtonEvent e,CallbackInfoReturnable<Boolean> ci){if(ProtectionControls.release((AbstractContainerScreen<?>)(Object)this,e))ci.setReturnValue(true);}
 @Inject(method="mouseDragged",at=@At("HEAD"),cancellable=true)private void drag(MouseButtonEvent e,double x,double y,CallbackInfoReturnable<Boolean> ci){if(ProtectionControls.holding(this))ci.setReturnValue(true);}
}
