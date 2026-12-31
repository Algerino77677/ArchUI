package dev.hudinfo.mixin;
import java.util.*;
import net.minecraft.client.gui.components.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
/** Read-only native event identity/order; music, fog and darkening stay owned by Minecraft. */
@Mixin(BossHealthOverlay.class)
public interface BossEventsAccess { @Accessor("events") Map<UUID,LerpingBossEvent> hudinfo$events(); }
