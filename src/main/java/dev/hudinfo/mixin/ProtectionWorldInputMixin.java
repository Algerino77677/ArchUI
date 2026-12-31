package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** Veto before Minecraft predicts the hand swap or sends its original packet. Other keys are untouched. */
@Mixin(Minecraft.class)
public class ProtectionWorldInputMixin {
 @WrapOperation(method="handleKeybinds",at=@At(value="INVOKE",target="Lnet/minecraft/client/KeyMapping;consumeClick()Z"))
 private boolean swap(KeyMapping key,Operation<Boolean> original){boolean clicked=original.call(key);return clicked&&!(key==Minecraft.getInstance().options.keySwapOffhand&&InventoryProtection.vetoSwapHands());}
}
