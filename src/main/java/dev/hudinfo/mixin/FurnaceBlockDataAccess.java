package dev.hudinfo.mixin;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;import net.minecraft.world.inventory.ContainerData;import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
/** Same-process singleplayer only; used on the server thread, for counters, never inventory contents. */
@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceBlockDataAccess {@Accessor("dataAccess") ContainerData hudinfo$furnaceCounters();}
