package dev.hudinfo.platform;

import net.minecraft.world.inventory.Slot;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;

public interface SlotLookup {
    java.util.List<SlotGroup> hudinfo$groups();
    SlotWidget hudinfo$currentWidget();
    boolean hudinfo$mayCraft(SlotWidget button, net.minecraft.world.item.ItemStack carried, boolean handled);
    void hudinfo$lastClickWidget(SlotWidget value);
    default SlotWidget hudinfo$widget(Slot slot) {
        if (slot != null) for (var group : hudinfo$groups())
            for (var button : group.children()) if (button.slot() == slot) return button;
        return null;
    }

    default void hudinfo$endHover(Slot slot) {
        var widget = hudinfo$widget(slot);
        if (widget != null) widget.onStopHovering();
    }
    default Slot hudinfo$slotAt(double x, double y) {
        for (var group : hudinfo$groups())
            for (var widget : group.children())
                if (widget.slot().isActive() && widget.isMouseOver(x,y)) return widget.slot();
        return null;
    }
    default Slot hudinfo$hoveredSlot() {
        var current = hudinfo$currentWidget();
        return current == null ? null : current.slot();
    }
    default void hudinfo$hoveredSlot(Slot slot) {
        if (slot == null) {
            var current = hudinfo$currentWidget();
            if (current != null) current.onStopHovering();
        }
    }
    default boolean hudinfo$canAddQuickCraftSlot(Slot slot, net.minecraft.world.item.ItemStack carried) {
        var button = hudinfo$widget(slot);
        return button != null && hudinfo$mayCraft(button, carried, false);
    }
    default void hudinfo$lastClickSlot(Slot value) { hudinfo$lastClickWidget(hudinfo$widget(value)); }
}
