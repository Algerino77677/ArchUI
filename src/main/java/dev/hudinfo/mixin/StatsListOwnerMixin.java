package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.screens.achievement.StatsScreen;import org.spongepowered.asm.mixin.*;
@Mixin(targets={"net.minecraft.client.gui.screens.achievement.StatsScreen$GeneralStatisticsList","net.minecraft.client.gui.screens.achievement.StatsScreen$ItemStatisticsList","net.minecraft.client.gui.screens.achievement.StatsScreen$MobsStatisticsList"})public abstract class StatsListOwnerMixin implements StatsListOwner {@Shadow(remap=false) @Final private StatsScreen this$0;public StatsScreen hudinfo$statsOwner(){return this$0;}}
