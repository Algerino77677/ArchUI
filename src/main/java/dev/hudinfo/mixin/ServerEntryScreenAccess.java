package dev.hudinfo.mixin;
import net.minecraft.client.gui.screens.multiplayer.*;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ServerSelectionList.OnlineServerEntry.class)public interface ServerEntryScreenAccess {@Accessor("screen")JoinMultiplayerScreen hudinfo$screen();}
