package dev.hudinfo.inventory;

import dev.hudinfo.config.InventoryOptions;
import java.util.*;
import net.minecraft.network.chat.Component;

public final class InventoryFilter {
    private InventoryFilter(){}
    public record Results(List<SlotViewModel> rows,int totalStacks,long itemCount){public Results{rows=List.copyOf(rows);}}
    public static boolean active(String category, String query, boolean categories, boolean search) {
        return categories && !category.equals("all") || search && !query.isBlank();
    }

    public static Component resultLabel(int displayed, int total) {
        if (total == 0) return Component.translatable("hudinfo.inventory.source_empty");
        if (displayed == 0) return Component.translatable("hudinfo.inventory.empty");
        return Component.literal(displayed + " / " + total);
    }

    /** Native cells are complete and stable, including empty wells. Filtering is decoration only. */
    public static List<SlotViewModel> nativeRows(List<SlotViewModel> source,int first,int count) {
        return source.stream().filter(r->r.menuSlotId()>=first&&r.menuSlotId()<first+count)
            .sorted(Comparator.comparingInt(SlotViewModel::menuSlotId)).toList();
    }
    /** Detached read-only resource projection. Components keep durability/enchantments/custom data separate. */
    private record ResourceKey(net.minecraft.world.item.Item item,net.minecraft.core.component.DataComponentPatch components) {}
    public static List<net.minecraft.world.item.ItemStack> resourceStacks(List<net.minecraft.world.item.ItemStack> source){
        var totals=new LinkedHashMap<ResourceKey,net.minecraft.world.item.ItemStack>();
        for(var stack:source){if(stack.isEmpty())continue;var key=new ResourceKey(stack.getItem(),stack.getComponentsPatch());var previous=totals.get(key);if(previous==null)totals.put(key,stack.copy());else previous.setCount(Math.addExact(previous.getCount(),stack.getCount()));}
        return List.copyOf(totals.values());
    }
    public static Results resources(Results source,InventoryOptions.Sort sort){var result=resources(source);return new Results(result.rows().stream().sorted(InventorySort.comparator(sort)).toList(),result.totalStacks(),result.itemCount());}
    public static Results resources(Results source){
        var grouped=new LinkedHashMap<ResourceKey,SlotViewModel>();
        for(var row:source.rows()){if(row.stack().isEmpty())continue;var key=new ResourceKey(row.stack().getItem(),row.stack().getComponentsPatch());var first=grouped.get(key);if(first==null)grouped.put(key,new SlotViewModel(row.menuSlotId(),row.stack().copy(),row.name(),row.registryId(),row.searchText(),row.categories(),row.typePriority(),row.count(),row.durability()));else{int count=Math.addExact(first.count(),row.count());grouped.put(key,new SlotViewModel(first.menuSlotId(),first.stack().copyWithCount(count),first.name(),first.registryId(),first.searchText(),first.categories(),first.typePriority(),count,first.durability()));}}
        return new Results(List.copyOf(grouped.values()),grouped.size(),source.itemCount());
    }
    public static Results apply(List<SlotViewModel> source,String category,String query,InventoryOptions options){
        return apply(source, category, query, options, options.sort());
    }

    public static Results apply(List<SlotViewModel> source, String category, String query, InventoryOptions options, InventoryOptions.Sort sort){
        var search=InventorySearch.parse(options.search()?query:"");
        var rows=new ArrayList<SlotViewModel>();
        for(var item:source)if((!options.categories() || category.equals("all") || item.categories().contains(category)) && search.matches(item.searchText()))rows.add(item);
        if(options.sorting())rows.sort(InventorySort.comparator(sort));
        return new Results(rows,source.size(),rows.stream().mapToLong(SlotViewModel::count).sum());
    }
}
