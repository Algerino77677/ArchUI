package dev.hudinfo.mixin;
import dev.hudinfo.entity.ReceivedEntityAttributes;import net.minecraft.client.multiplayer.ClientPacketListener;import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ClientPacketListener.class) abstract class EntityAttributeReceiptMixin {
 @Inject(method="handleUpdateAttributes",at=@At("TAIL")) private void hudinfo$received(ClientboundUpdateAttributesPacket packet,CallbackInfo ci){ReceivedEntityAttributes.received(packet);}
}
