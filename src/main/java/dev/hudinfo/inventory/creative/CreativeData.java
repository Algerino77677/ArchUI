package dev.hudinfo.inventory.creative;

import dev.hudinfo.inventory.*;
import java.util.*;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

/** Tick-owned immutable catalog. Never retains a mutable ItemStack, Screen or Menu. */
public final class CreativeData {
    public static final int MAX_ENTRIES=16384;
    public record Entry(CreativeIdentity identity,ItemStackTemplate item,ItemDescription description) {
        public ItemStack stack(){return new ItemStack(item.item(),item.count(),item.components());}
    }
    private List<Entry> entries=List.of();
    private String tab="";
    private long nativeRevision=-1,generation,rebuilds;
    private int size=-1,ticks,categoryRevision=-1;
    private boolean invalid=true,available;
    public List<Entry> entries(){return entries;}
    public long generation(){return generation;}
    public long rebuilds(){return rebuilds;}
    public boolean available(){return available;}
    public void invalidate(){invalid=true;}
    public void clear(){entries=List.of();tab="";size=-1;invalid=true;available=false;generation++;}
    public static String tabId(CreativeModeInventoryScreen s){var key=BuiltInRegistries.CREATIVE_MODE_TAB.getKey(((FabricCreativeModeInventoryScreen)s).getSelectedTab());return key==null?"":key.toString();}
    public static boolean matches(ItemStackTemplate value,ItemStack live){return !live.isEmpty()&&value.item().value()==live.getItem()&&value.count()==live.getCount()&&value.components().equals(live.getComponentsPatch());}
    public boolean update(CreativeModeInventoryScreen screen,InventoryCategory.Catalog categories){
        var menu=screen.getMenu();var type=((FabricCreativeModeInventoryScreen)screen).getSelectedTab().getType();
        boolean real=type==CreativeModeTab.Type.INVENTORY;
        int length=real?menu.slots.size():menu.items.size();String nextTab=tabId(screen);long revision=((CreativeBridge)screen).hudinfo$catalogRevision();
        if(length>MAX_ENTRIES||nextTab.isEmpty()){boolean changed=available;clear();return changed;}
        boolean changed=invalid||!tab.equals(nextTab)||nativeRevision!=revision||size!=length||categoryRevision!=categories.revision();
        // Detect mods that update a prepared list without going through the native refresh methods.
        if(!changed&&(real||++ticks%10==0)){
            int n=0;for(int i=0;i<length;i++){var stack=real?menu.slots.get(i).getItem():menu.items.get(i);if(stack.isEmpty())continue;
                if(n>=entries.size()||((entries.get(n).identity() instanceof CreativeIdentity.Catalog id)?id.sourceIndex():((CreativeIdentity.RealSlot)entries.get(n).identity()).menuSlotId())!=i||!matches(entries.get(n).item(),stack)){changed=true;break;}n++;
            }if(n!=entries.size())changed=true;
        }
        if(!changed)return false;
        generation++;var next=new ArrayList<Entry>();
        for(int i=0;i<length;i++){
            var stack=real?menu.slots.get(i).getItem():menu.items.get(i);if(stack.isEmpty())continue;
            CreativeIdentity identity=real?new CreativeIdentity.RealSlot(menu.containerId,i,menu.slots.get(i).getContainerSlot()):new CreativeIdentity.Catalog(nextTab,generation,i);
            next.add(new Entry(identity,ItemStackTemplate.fromNonEmptyStack(stack),ItemDescription.read(stack,categories)));
        }
        entries=List.copyOf(next);tab=nextTab;nativeRevision=revision;size=length;categoryRevision=categories.revision();invalid=false;available=true;rebuilds++;return true;
    }
}
