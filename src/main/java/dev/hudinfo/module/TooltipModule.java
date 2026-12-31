package dev.hudinfo.module;

import java.util.List;
import dev.hudinfo.theme.ThemeStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public interface TooltipModule extends InfoModule {
    void appendTooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flags, ThemeStyle style, List<Component> existing, List<Component> additions);
}
