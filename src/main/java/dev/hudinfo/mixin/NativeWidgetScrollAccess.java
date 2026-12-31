package dev.hudinfo.mixin;

import net.minecraft.client.gui.screens.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The two audited selectors share this exact private gesture flag. */
@Mixin({StonecutterScreen.class,LoomScreen.class})
public interface NativeWidgetScrollAccess {
    @Accessor("scrolling") void hudinfo$scrolling(boolean value);
}
