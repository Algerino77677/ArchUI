package dev.hudinfo.mixin;

import dev.hudinfo.interaction.MenuInteraction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observes the vanilla interaction path without consuming input or sending additional packets. */
@Mixin(MultiPlayerGameMode.class)
public abstract class VillagerTradeInputObserver {
    @Inject(method = "interact", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void hudinfo$onNativeInteract(Player player, Entity entity, EntityHitResult hit, InteractionHand hand,
                                            CallbackInfoReturnable<InteractionResult> callback) {
        var client = Minecraft.getInstance();
        if (client.player == player) MenuInteraction.nativeInteraction(client, entity);
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void hudinfo$onBlockUse(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                   CallbackInfoReturnable<InteractionResult> callback) {
        var client = Minecraft.getInstance();
        if (client.player == player) {MenuInteraction.nativeInteraction(client, null);dev.hudinfo.interaction.ContainerKnowledge.begin(hit);}
    }
    @Inject(method="useItemOn",at=@At("RETURN"))
    private void hudinfo$containerResult(LocalPlayer player,InteractionHand hand,BlockHitResult hit,CallbackInfoReturnable<InteractionResult> callback){if(Minecraft.getInstance().player==player)dev.hudinfo.interaction.ContainerKnowledge.returned(callback.getReturnValue());}
}
