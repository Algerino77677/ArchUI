package dev.hudinfo.mixin;
import dev.hudinfo.advancement.AdvancementData;import net.minecraft.client.multiplayer.ClientAdvancements;import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ClientAdvancements.class) public abstract class AdvancementReceiptMixin{
 @Inject(method="update",at=@At("HEAD")) private void before(ClientboundUpdateAdvancementsPacket p,CallbackInfo ci){AdvancementData.incoming(!p.shouldReset()&&p.added().isEmpty()&&p.removed().isEmpty());}
 @Inject(method="update",at=@At("TAIL")) private void after(ClientboundUpdateAdvancementsPacket p,CallbackInfo ci){AdvancementData.received();}
}
