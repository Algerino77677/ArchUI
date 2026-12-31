package dev.hudinfo.mixin;

import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the native action only. Text fields and the current Screen retain event ownership. */
@Mixin(KeyboardHandler.class)
public abstract class ProtectionShortcutMixin {
    @Inject(method="keyPress",at=@At("HEAD"))
    private void hudinfo$keyAction(long window,int action,KeyEvent event,CallbackInfo ci){
        InventoryProtection.keyAction(action,event);
    }
}
