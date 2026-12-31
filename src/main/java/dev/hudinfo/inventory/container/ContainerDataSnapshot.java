package dev.hudinfo.inventory.container;

import dev.hudinfo.inventory.*;
import java.util.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** Tick-owned copies of this menu only, including empty slots. No world/menu retention. */
public final class ContainerDataSnapshot {
    private List<SlotViewModel> rows=List.of();private boolean invalid=true;private int catalog=-1;private long builds;
    public List<SlotViewModel> rows(){return rows;}public long builds(){return builds;}
    public void invalidate(){invalid=true;}public void clear(){rows=List.of();invalid=true;}
    public boolean update(AbstractContainerMenu menu,InventoryCategory.Catalog categories){
        boolean changed=invalid||catalog!=categories.revision()||rows.size()!=menu.slots.size();
        if(!changed)for(int i=0;i<rows.size();i++)if(!ItemStack.matches(rows.get(i).stack(),menu.getSlot(i).getItem())){changed=true;break;}
        if(!changed)return false;var next=new ArrayList<SlotViewModel>();
        for(int i=0;i<menu.slots.size();i++){var stack=menu.getSlot(i).getItem().copy();if(stack.isEmpty()){next.add(SlotViewModel.empty(i));continue;}var d=ItemDescription.read(stack,categories);next.add(new SlotViewModel(i,stack,d.name(),d.registryId(),d.searchText(),d.categories(),d.typePriority(),d.count(),d.durability()));}
        rows=List.copyOf(next);invalid=false;catalog=categories.revision();builds++;return true;
    }
}
