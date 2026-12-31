package dev.hudinfo.mixin;
import net.minecraft.client.gui.screens.advancements.*;import net.minecraft.client.multiplayer.ClientAdvancements;import net.minecraft.advancements.*;import java.util.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(AdvancementsScreen.class) public interface AdvancementScreenAccess{
 @Accessor("tabs") Map<AdvancementHolder,AdvancementTab> hudinfo$tabs();
 @Accessor("selectedTab") AdvancementTab hudinfo$selected();
 @Accessor("leftPos") int hudinfo$left(); @Accessor("topPos") int hudinfo$top();
 @Accessor("advancements") ClientAdvancements hudinfo$data();
}
