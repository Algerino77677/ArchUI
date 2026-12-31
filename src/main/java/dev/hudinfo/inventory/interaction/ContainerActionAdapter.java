package dev.hudinfo.inventory.interaction;

import java.util.Set;
import net.minecraft.world.item.ItemStack;

/** Capability contract for a live root container; nested previews remain read-only. */
public interface ContainerActionAdapter {
    enum Action { READ, SELECT, INSERT, EXTRACT, OPEN, MOVE, REARRANGE }
    Set<Action> capabilities(ItemStack source, ItemStack cursor);
    boolean execute(Action action, int selection, int slot, ItemStack source);
}
