package dev.hudinfo.mixin;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;import net.minecraft.network.protocol.Packet;import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Observes only the packet already sent by the active native block-use call. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ContainerOpenPacketObserver {
 @Inject(method="send",at=@At("HEAD")) private void hudinfo$containerUse(Packet<?> p,CallbackInfo ci){if(p instanceof ServerboundUseItemOnPacket use)dev.hudinfo.interaction.ContainerKnowledge.sent(use);}
}
