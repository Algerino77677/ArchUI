package dev.hudinfo.compat;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Immutable profile and cache key over a copy of the original stack. */
public final class StackSnapshot {
    public static final Codec<StackSnapshot> CODEC =
        ItemStack.CODEC.xmap(StackSnapshot::fromNonEmptyStack, StackSnapshot::create);
    private final ItemStack stack;

    private StackSnapshot(ItemStack copy) { this.stack = copy; }

    public static StackSnapshot fromNonEmptyStack(ItemStack item) { return new StackSnapshot(item.copy()); }
    public static StackSnapshot fromNonEmptyStack(ItemStack item, int n) { return new StackSnapshot(item.copyWithCount(n)); }
    public StackSnapshot withCount(int n) { return fromNonEmptyStack(stack, n); }
    public ItemStack create() { return stack.copy(); }
    public ItemStack create(int n) { return stack.copyWithCount(n); }
    public Holder<Item> item() { return stack.getItemHolder(); }
    public DataComponentPatch components() { return stack.getComponentsPatch(); }
    public int getMaxStackSize() { return stack.getMaxStackSize(); }
    public int count() { return stack.getCount(); }
    @Override public int hashCode() { return 31 * ItemStack.hashItemAndComponents(stack) + count(); }
    @Override public boolean equals(Object o) { return o instanceof StackSnapshot other && ItemStack.matches(stack, other.stack); }
}
