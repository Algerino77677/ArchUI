package dev.hudinfo.mixin;

import dev.hudinfo.inventory.interaction.PinnedContainerSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read-only observation: Fabric exposes no event for vanilla container synchronization packets. */
@Mixin(ClientPacketListener.class)
public abstract class ContainerSyncObserver {
    @Inject(method="handleMerchantOffers",at=@At("TAIL"))
    private void hudinfo$merchant(ClientboundMerchantOffersPacket p,CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.getConnection() == (Object) this)
            dev.hudinfo.interaction.MenuInteraction.receivedOffers(client, p.getContainerId(), p.getOffers());
    }

    @Inject(method="handleOpenScreen",at=@At("TAIL"))
    private void hudinfo$menuOpened(ClientboundOpenScreenPacket p, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.getConnection() == (Object) this)
            {dev.hudinfo.interaction.MenuInteraction.opened(client, p.getContainerId());dev.hudinfo.nearby.NearbyStations.receivedOpen(p.getContainerId());}
    }
    @Inject(method="handleContainerSetData",at=@At("TAIL"))
    private void hudinfo$property(ClientboundContainerSetDataPacket p,CallbackInfo ci) {
        dev.hudinfo.interaction.MenuInteraction.receivedState(net.minecraft.client.Minecraft.getInstance(),
            p.getContainerId(), p.getId());
        dev.hudinfo.interaction.ContainerKnowledge.received(p.getContainerId(),false);
    }
    @Inject(method="handleContainerSetSlot",at=@At("TAIL"))
    private void hudinfo$slot(ClientboundContainerSetSlotPacket p,CallbackInfo ci){PinnedContainerSession.received(p.getContainerId(),p.getSlot(),false,false);dev.hudinfo.interaction.ContainerKnowledge.receivedSlot(p.getContainerId(),p.getSlot(),p.getItem());}
    @Inject(method="handleContainerContent",at=@At("TAIL"))
    private void hudinfo$contents(ClientboundContainerSetContentPacket p,CallbackInfo ci) {
        PinnedContainerSession.received(p.containerId(), -1, true, false);
        dev.hudinfo.nearby.NearbyStations.receivedContents(p.containerId());
        dev.hudinfo.interaction.MenuInteraction.receivedState(net.minecraft.client.Minecraft.getInstance(),
            p.containerId(), -1);
        dev.hudinfo.interaction.ContainerKnowledge.receivedContents(p.containerId(),p.items());
    }
    @Inject(method="handleSetCursorItem",at=@At("TAIL"))
    private void hudinfo$cursor(ClientboundSetCursorItemPacket p,CallbackInfo ci){PinnedContainerSession.received(-1,-1,false,true);}
    @Inject(method="handleSetPlayerInventory",at=@At("TAIL"))
    private void hudinfo$inventory(ClientboundSetPlayerInventoryPacket p,CallbackInfo ci){int id=p.slot();int menuSlot=id<9?36+id:id<36?id:id==40?45:id<40?44-id:-1;PinnedContainerSession.received(0,menuSlot,false,false);}
    @Inject(method="handleBlockChangedAck",at=@At("TAIL"))
    private void hudinfo$ack(ClientboundBlockChangedAckPacket p,CallbackInfo ci){dev.hudinfo.interaction.ContainerKnowledge.ack(p.sequence());}
    @Inject(method="handleBlockUpdate",at=@At("TAIL")) private void hudinfo$block(ClientboundBlockUpdatePacket p,CallbackInfo ci){dev.hudinfo.interaction.ContainerKnowledge.blockChanged(p.getPos());}
    @Inject(method="handleChunkBlocksUpdate",at=@At("TAIL")) private void hudinfo$blocks(ClientboundSectionBlocksUpdatePacket p,CallbackInfo ci){
        if(dev.hudinfo.interaction.ContainerKnowledge.observing())
            p.runUpdates((pos,state)->dev.hudinfo.interaction.ContainerKnowledge.blockChanged(pos));
    }
    @Inject(method="handleForgetLevelChunk",at=@At("TAIL")) private void hudinfo$unload(ClientboundForgetLevelChunkPacket p,CallbackInfo ci){dev.hudinfo.interaction.ContainerKnowledge.forgetChunk(p.pos().x(),p.pos().z());}
}
