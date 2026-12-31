package dev.hudinfo.mixin;
import dev.hudinfo.protection.ArmorVisibility;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Only the known native armor piece submission; Elytra and other cosmetic layers are untouched. */
@Mixin(HumanoidArmorLayer.class)
public class ArmorVisibilityMixin {
 @Inject(method="renderArmorPiece",at=@At("HEAD"),cancellable=true)
 private void piece(PoseStack pose,SubmitNodeCollector nodes,ItemStack stack,EquipmentSlot slot,int light,HumanoidRenderState state,CallbackInfo ci){if(getClass()!=(Class<?>)HumanoidArmorLayer.class)return;if(ArmorVisibility.hide(state,slot,stack))ci.cancel();}
}
