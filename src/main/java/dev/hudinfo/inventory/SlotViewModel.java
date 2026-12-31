package dev.hudinfo.inventory;

import java.util.Set;
import net.minecraft.world.item.ItemStack;

/** Owns a detached copy, bounded by the open menu. Identity is always the ORIGINAL menu slot id. */
public record SlotViewModel(int menuSlotId, ItemStack stack, String name, String registryId, String searchText,
        Set<String> categories, int typePriority, int count, double durability) {
    public SlotViewModel {if(menuSlotId<0)throw new IllegalArgumentException("Negative menu slot");categories=Set.copyOf(categories);}
    /** A bounded visual cell and current capabilities; execution rechecks the actual Slot. */
    public record Cell(SlotViewModel item,int x,int y,int size,boolean available,boolean mayPickup,boolean mayPlace) {
        public int menuSlotId(){return item.menuSlotId();}
        public boolean contains(double mx,double my){return mx>=x && my>=y && mx<x+size && my<y+size;}
    }
    public static SlotViewModel empty(int slotId){return new SlotViewModel(slotId,ItemStack.EMPTY,"","","",Set.of(),Integer.MAX_VALUE,0,-1);}
}
