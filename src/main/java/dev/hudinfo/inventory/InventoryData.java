package dev.hudinfo.inventory;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.*;

/** Tick-owned, at most 45 occupied-slot copies; never retains a Screen, Menu, Slot or live ItemStack. */
public final class InventoryData {
    private List<SlotViewModel> rows=List.of();
    private boolean invalid=true;
    private int catalogRevision=-1;
    private long revision,rebuilds;
    public List<SlotViewModel> rows(){return rows;}
    public long revision(){return revision;}
    public long rebuilds(){return rebuilds;}
    public void invalidate(){invalid=true;}
    public void clear(){rows=List.of();invalid=true;revision++;}
    public boolean update(InventoryMenu menu,InventoryCategory.Catalog catalog){
        boolean changed=invalid || catalogRevision!=catalog.revision();int found=0;
        for(var slot:menu.slots){
            // Craft output is a virtual result, not an owned stack. Inputs, armor and offhand ARE included.
            if(slot.index==0 || !slot.isActive() || slot.getItem().isEmpty())continue;
            if(found>=rows.size() || rows.get(found).menuSlotId()!=slot.index || !ItemStack.matches(rows.get(found).stack(),slot.getItem()))changed=true;
            found++;
        }
        if(found!=rows.size())changed=true;
        if(!changed)return false;
        var next=new ArrayList<SlotViewModel>();var categories=catalog.all();
        for(var slot:menu.slots){
            if(slot.index==0 || !slot.isActive() || slot.getItem().isEmpty())continue;
            var s=slot.getItem().copy();var d=ItemDescription.read(s,catalog);
            next.add(new SlotViewModel(slot.index,s,d.name(),d.registryId(),d.searchText(),d.categories(),d.typePriority(),d.count(),d.durability()));
        }
        rows=List.copyOf(next);invalid=false;catalogRevision=catalog.revision();revision++;rebuilds++;return true;
    }
}
