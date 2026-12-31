package dev.hudinfo.inventory.preview;

import java.util.*;
import net.minecraft.world.item.*;

/** Explicit opt-in extension point. Adapters must be client-only, bounded and read-only. */
public interface ContainerPreviewAdapter {
    boolean supports(ItemStack stack);
    Content open(ItemStack stack);
    record SlotData(int position,ItemStack stack) {}
    interface Content {
        PreviewSnapshot.Kind kind();
        /** Identity of immutable component data, used for cycle detection, never a Screen/Menu. */
        Object identity();
        int size();
        Iterable<ItemStackTemplate> children();
        List<SlotData> slots();
        default int capacity(){return -1;}
        default int color(){return -1;}
        default PreviewSnapshot.Status status(){return PreviewSnapshot.Status.AVAILABLE;}
        default Double weight(){return null;}
    }
}
