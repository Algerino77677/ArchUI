package dev.hudinfo.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface DestroyTargetAccess {
    @Invoker("sameDestroyTarget") boolean hudinfo$sameDestroyTarget(BlockPos position);
}
