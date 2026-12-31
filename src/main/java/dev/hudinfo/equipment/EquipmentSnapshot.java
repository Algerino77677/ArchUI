package dev.hudinfo.equipment;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Owned stack copy, replaced on change; never a reference to a live inventory stack. */
public record EquipmentSnapshot(ItemStack icon, Component name, Durability durability,
        List<Component> attributes, List<Component> armorAttributes, Component mining, List<Component> enchantments) {
    public boolean informative() { return durability != null || !attributes.isEmpty() || mining != null || !enchantments.isEmpty(); }
}
