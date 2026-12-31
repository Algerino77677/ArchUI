package dev.hudinfo.equipment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class EnchantmentInfo {
    private EnchantmentInfo() {}
    public static List<Component> read(ItemStack stack) {
        var display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (stack.isEmpty() || display.hideTooltip()) return List.of();
        List<Component> result = new ArrayList<>();
        for (var type : List.of(DataComponents.ENCHANTMENTS, DataComponents.STORED_ENCHANTMENTS)) {
            if (!display.shows(type)) continue;
            var enchantments = stack.getOrDefault(type, ItemEnchantments.EMPTY);
            enchantments.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().getRegisteredName())).forEach(entry -> {
                if (entry.getIntValue() <= 0) return;
                var name = Enchantment.getFullname(entry.getKey(), entry.getIntValue()).copy();
                // Ordinary gray names inherit the theme's text color; curse/custom colors retain their meaning.
                var color = name.getStyle().getColor();
                if (net.minecraft.network.chat.TextColor.GRAY.equals(color))
                    name.setStyle(name.getStyle().withColor((net.minecraft.network.chat.TextColor) null));
                // Vanilla omits I for single-level enchantments. The HUD explicitly includes every level.
                if (entry.getKey().value().getMaxLevel() == 1 && entry.getIntValue() == 1)
                    name.append(" ").append(Component.translatable("enchantment.level.1"));
                if (type == DataComponents.STORED_ENCHANTMENTS)
                    result.add(Component.translatable("hudinfo.enchantments.stored", name));
                else result.add(name);
            });
        }
        return List.copyOf(result);
    }
    public static List<Component> lines(List<Component> enchantments, boolean detailed) {
        if (enchantments.isEmpty()) return List.of();
        int limit = detailed ? 5 : 2;
        List<Component> result = new ArrayList<>();
        if (detailed) result.addAll(enchantments.subList(0, Math.min(limit, enchantments.size())));
        else {
            var joined = Component.empty();
            for (int i = 0; i < Math.min(limit, enchantments.size()); i++) {
                if (i > 0) joined.append(Component.translatable("hudinfo.equipment.separator"));
                joined.append(enchantments.get(i));
            }
            result.add(joined);
        }
        if (enchantments.size() > limit) result.add(Component.translatable("hudinfo.enchantments.more", enchantments.size() - limit));
        return result;
    }
}
