package dev.hudinfo.mixin;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
/** Read-only delegation to Minecraft's resource-reload-aware font provider. */
@Mixin(Font.class)
public interface FontProviderAccess { @Accessor("provider") Font.Provider hudinfo$provider(); }
