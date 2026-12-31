package dev.hudinfo.mixin;
import net.minecraft.client.gui.Hud;import net.minecraft.world.entity.LivingEntity;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Hud.class) public interface ContextHudAccess {@Invoker("getPlayerVehicleWithHealth") LivingEntity hudinfo$vehicle();@Invoker("getVehicleMaxHearts") int hudinfo$hearts(LivingEntity entity);}
