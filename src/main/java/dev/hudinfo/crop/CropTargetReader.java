package dev.hudinfo.crop;

import dev.hudinfo.config.CropOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class CropTargetReader {
    private CropTargetReader() {}
    public record Target(BlockPos position,BlockState state,CropGrowthAdapter adapter) {}
    public static boolean loaded(ClientLevel level,BlockPos pos) {
        // ClientLevel.hasChunk() always returns true in 26.3. Explicitly suppress the empty-chunk fallback.
        return !level.isOutsideBuildHeight(pos) && level.getChunkSource().getChunk(pos.getX()>>4,pos.getZ()>>4,ChunkStatus.FULL,false)!=null;
    }
    public static Target target(Minecraft client,CropOptions options) {
        if(client.level==null || client.player==null || client.getCameraEntity()==null
                || !(client.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) return null;
        double distance=client.getCameraEntity().getEyePosition().distanceTo(hit.getLocation());
        if(!Double.isFinite(distance) || distance>Math.min(options.maximumDistance(),client.player.blockInteractionRange())+1e-6
                || !loaded(client.level,hit.getBlockPos())) return null;
        var state=client.level.getBlockState(hit.getBlockPos());
        var adapter=CropGrowthAdapter.forState(state);
        return adapter==null ? null : new Target(hit.getBlockPos().immutable(),state,adapter);
    }
    public static CropSnapshot read(Minecraft client,Target target) {
        return read(client,target,CropOptions.defaults());
    }
    public static CropSnapshot read(Minecraft client,Target target,CropOptions options) {
        var adapter=target.adapter();var state=target.state();
        var observed=adapter.observe(client.level,target.position(),state);
        // Remote rules are not available from ClientLevel. Do not request or reuse a rules-screen cache.
        // An integrated world can supply its actual rules asynchronously without modifying the world.
        CropTickContext.observe(client,target.position());
        var context=CropTickContext.current(client,target.position());
        var estimate=GrowthEstimator.predict(observed.forecast(),options,context==null?null:context.randomTicks(),
            context==null?null:context.ticking(),client.level.tickRateManager().isFrozen()||context!=null&&context.frozen());
        return new CropSnapshot(target.position().asLong(),BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
            state.getBlock().getName().getString(),observed.development(),observed.conditions(),estimate,
            observed.forecast()==null?null:observed.forecast().goal());
    }
}
