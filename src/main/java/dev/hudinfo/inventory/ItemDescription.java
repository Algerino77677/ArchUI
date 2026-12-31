package dev.hudinfo.inventory;

import dev.hudinfo.equipment.Durability;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.*;

/** Shared bounded search allowlist, independent of either menu's identity or operations. */
public record ItemDescription(String name,String registryId,String searchText,Set<String> categories,int typePriority,int count,double durability) {
    public ItemDescription {categories=Set.copyOf(categories);}
    public static Rarity visibleRarity(ItemStack stack) {
        var display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        return display.hideTooltip() || !display.shows(DataComponents.RARITY) ? null : stack.getRarity();
    }

    public static void appendRarity(ItemStack stack, List<Component> lines) {
        showRarity(stack, lines, false);
    }

    /** One received category directly under the item name. Compact previews omit common items. */
    public static void showRarity(ItemStack stack, List<Component> lines, boolean includeCommon) {
        if (stack.isEmpty() || lines.isEmpty()) return;
        var rarity = visibleRarity(stack);
        if (rarity == null || !includeCommon && rarity == Rarity.COMMON) return;
        for (var line : lines) {
            if (line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                    && (text.getKey().equals("hudinfo.item.rarity") || text.getKey().equals("hudinfo.tooltip.rarity"))) return;
        }
        String key = includeCommon ? "hudinfo.tooltip.rarity" : "hudinfo.item.rarity";
        lines.add(1, Component.translatable(key, Component.translatable(key + "." + rarity.getSerializedName()))
            .withStyle(rarity.color()));
    }

    public static ItemDescription read(ItemStack s,InventoryCategory.Catalog catalog){
        return read(s, catalog, Durability.read(s));
    }

    /** Reuses a durability read already made for this stack by the container browser. */
    public static ItemDescription read(ItemStack s, InventoryCategory.Catalog catalog, Durability.Raw raw){
        var ids=catalog.classify(s);String name=s.getHoverName().getString(),id=BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        var text=new StringBuilder(name).append(' ').append(id);var categories=catalog.all();
        for(var c:categories)if(ids.contains(c.id()))text.append(' ').append(c.id()).append(' ').append(c.name().getString());
        var display = s.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        for(var key:List.of(DataComponents.ENCHANTMENTS,DataComponents.STORED_ENCHANTMENTS))if(display.shows(key))for(var entry:s.getOrDefault(key,ItemEnchantments.EMPTY).entrySet()){
            text.append(' ').append(Enchantment.getFullname(entry.getKey(),entry.getIntValue()).getString());entry.getKey().unwrapKey().ifPresent(k->text.append(' ').append(k.identifier()));
        }
        if(display.shows(DataComponents.ATTRIBUTE_MODIFIERS))for(var entry:s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY).modifiers()){
            text.append(' ').append(Component.translatable(entry.attribute().value().getDescriptionId()).getString());entry.attribute().unwrapKey().ifPresent(k->text.append(' ').append(k.identifier()));
        }
        int type=categories.stream().filter(c->!c.id().equals("all")&&ids.contains(c.id())).mapToInt(InventoryCategory::priority).min().orElse(100);
        // Preserve the legacy int difference and sort key, including NaN for zero maximum.
        double durability = raw == null ? -1 : (int) raw.remaining() / (double) raw.maximum();
        return new ItemDescription(name,id,InventorySearch.normalize(text.toString()),ids,type,s.getCount(),durability);
    }
}
