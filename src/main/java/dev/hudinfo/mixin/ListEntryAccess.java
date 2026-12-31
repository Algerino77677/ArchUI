package dev.hudinfo.mixin;
import net.minecraft.client.gui.components.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(AbstractSelectionList.Entry.class)public interface ListEntryAccess {@Accessor("list")AbstractSelectionList<?> hudinfo$list();}
