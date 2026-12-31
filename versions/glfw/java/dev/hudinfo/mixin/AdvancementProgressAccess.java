package dev.hudinfo.mixin;

import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.multiplayer.ClientAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientAdvancements.class)
public interface AdvancementProgressAccess {
    @Accessor("progress") Map<AdvancementHolder, AdvancementProgress> hudinfo$progress();
}
