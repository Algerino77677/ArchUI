package dev.hudinfo.mixin;
import net.minecraft.client.gui.components.Button;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(Button.class) public interface MenuButtonAccess {@Accessor("onPress") Button.OnPress hudinfo$nativePress();}
