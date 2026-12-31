package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;

/** The three selectors consume events before their container superclass. */
@Mixin({StonecutterScreen.class,LoomScreen.class,EnchantmentScreen.class})
public abstract class NativeWidgetSelectorClickMixin {
    @WrapMethod(method="mouseClicked")
    private boolean click(MouseButtonEvent e,boolean twice,Operation<Boolean> original){var a=ContainerScreenAdapter.get(this);if(a!=null)a.prepareInput();if(a==null||!a.widgets().active())return original.call(e,twice);return a.widgets().click(e,twice,(mapped,doubled)->original.call(mapped,doubled));}
}
