package dev.hudinfo.mixin;
import net.minecraft.world.inventory.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
/** Read the same synchronized ContainerData used by the native progress sprites. */
@Mixin(AbstractFurnaceMenu.class)
public interface FurnaceMenuDataAccess {@Accessor("data") ContainerData hudinfo$furnaceData();}
