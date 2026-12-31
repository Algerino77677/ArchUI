package dev.hudinfo.mixin;
import dev.hudinfo.protection.ArmorVisibility;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.*;
@Mixin(AvatarRenderState.class)
public class AvatarArmorStateMixin implements ArmorVisibility.State {
 @Unique private int hudinfo$armorMask;
 public int hudinfo$armorMask(){return hudinfo$armorMask;}
 public void hudinfo$armorMask(int value){hudinfo$armorMask=value;}
}
