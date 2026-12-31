package dev.hudinfo.mixin;
import net.minecraft.client.gui.screens.advancements.*;import net.minecraft.advancements.*;import java.util.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(AdvancementTab.class) public interface AdvancementTabAccess{
 @Accessor("widgets") Map<AdvancementHolder,AdvancementWidget> hudinfo$widgets();
 @Accessor("scrollX") double hudinfo$x(); @Accessor("scrollY") double hudinfo$y();
 @Accessor("scrollX") void hudinfo$x(double v); @Accessor("scrollY") void hudinfo$y(double v);
 @Accessor("centered") void hudinfo$centered(boolean v);
 @Accessor("hovered") AdvancementWidget hudinfo$hovered();
}
