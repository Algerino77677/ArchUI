package dev.hudinfo.inventory;

import dev.hudinfo.config.InventoryOptions;
import java.util.Comparator;
import java.util.function.Function;

public final class InventorySort {
    private InventorySort(){}
    public static <T> Comparator<T> described(InventoryOptions.Sort mode,Function<T,ItemDescription> description){
        Comparator<ItemDescription> order=switch(mode){
            case NAME -> Comparator.comparing(s->InventorySearch.normalize(s.name()));
            case COUNT -> Comparator.comparingInt(ItemDescription::count).reversed();
            case TYPE -> Comparator.comparingInt(ItemDescription::typePriority).thenComparing(ItemDescription::registryId);
            case DURABILITY -> Comparator.comparingDouble(s->s.durability()<0?Double.POSITIVE_INFINITY:s.durability());
        };return Comparator.comparing(description,order);
    }
    public static Comparator<SlotViewModel> comparator(InventoryOptions.Sort mode){
        Comparator<SlotViewModel> order=switch(mode){
            case NAME -> Comparator.comparing(s->InventorySearch.normalize(s.name()));
            case COUNT -> Comparator.comparingInt(SlotViewModel::count).reversed();
            case TYPE -> Comparator.comparingInt(SlotViewModel::typePriority).thenComparing(SlotViewModel::registryId);
            case DURABILITY -> Comparator.comparingDouble(s->s.durability()<0?Double.POSITIVE_INFINITY:s.durability());
        };
        return order.thenComparingInt(SlotViewModel::menuSlotId);
    }
}
