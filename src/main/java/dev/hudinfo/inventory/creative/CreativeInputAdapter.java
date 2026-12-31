package dev.hudinfo.inventory.creative;

import dev.hudinfo.mixin.InventoryScreenAccess;
import java.lang.ref.WeakReference;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.CreativeModeTab;

/** Catalog creation only; never routes through Survival's handleContainerInput. */
public final class CreativeInputAdapter {
    private final WeakReference<CreativeModeInventoryScreen> screen;
    private long actions;
    public CreativeInputAdapter(CreativeModeInventoryScreen s){screen=new WeakReference<>(s);}
    public long actions(){return actions;}
    public void close(){screen.clear();}
    public static int baseRow(int size,int source){return Math.min(source/9,Math.max(0,(size+8)/9-5));}
    public static int displaySlot(int size,int source){return source-baseRow(size,source)*9;}
    public static boolean supported(CreativeModeInventoryScreen s){
        var c=Minecraft.getInstance();if(c.player==null||!c.player.hasInfiniteMaterials()||c.player.containerMenu!=s.getMenu()||s.getMenu().getClass()!=CreativeModeInventoryScreen.ItemPickerMenu.class)return false;
        var type=((FabricCreativeModeInventoryScreen)s).getSelectedTab().getType();if(type!=CreativeModeTab.Type.CATEGORY&&type!=CreativeModeTab.Type.SEARCH)return false;
        var slots=s.getMenu().slots;if(slots.size()!=54)return false;
        for(int i=0;i<45;i++){var slot=slots.get(i);if(slot.index!=i||slot.getContainerSlot()!=i||slot.x!=9+i%9*18||slot.y!=18+i/9*18||slot.container!=slots.getFirst().container)return false;}
        for(int i=45;i<54;i++){var slot=slots.get(i);if(slot.index!=i||slot.getContainerSlot()!=i-45||slot.container!=c.player.getInventory()||slot.x!=9+(i-45)*18||slot.y!=112)return false;}
        return true;
    }
    public static void cancelNative(CreativeModeInventoryScreen s){var a=(InventoryScreenAccess)s;a.hudinfo$quickCrafting(false);a.hudinfo$quickCraftSlots().clear();a.hudinfo$doubleclick(false);a.hudinfo$skipRelease(false);a.hudinfo$lastClickSlot(null);}
    public boolean execute(CreativeData.Entry entry,long generation,int button,ContainerInput action){
        var s=screen.get();if(s==null||Minecraft.getInstance().gui.screen()!=s||!supported(s)||entry==null||!(entry.identity() instanceof CreativeIdentity.Catalog id)||id.generation()!=generation||!id.tab().equals(CreativeData.tabId(s)))return false;
        if(action!=ContainerInput.PICKUP&&action!=ContainerInput.QUICK_MOVE&&action!=ContainerInput.SWAP&&action!=ContainerInput.CLONE)return false;
        if(action==ContainerInput.SWAP?(button<0||button>8):action!=ContainerInput.CLONE&&(button<0||button>1))return false;
        var menu=s.getMenu();int source=id.sourceIndex();if(source<0||source>=menu.items.size()||!CreativeData.matches(entry.item(),menu.items.get(source)))return false;
        var bridge=(CreativeBridge)s;float old=bridge.hudinfo$scroll();long revision=bridge.hudinfo$catalogRevision();
        int rows=Math.max(0,(menu.items.size()+8)/9-5),base=baseRow(menu.items.size(),source),slotId=displaySlot(menu.items.size(),source);
        cancelNative(s);
        try{
            menu.scrollTo(rows==0?0:base/(float)rows);var slot=menu.getSlot(slotId);
            if(!CreativeData.matches(entry.item(),slot.getItem())||!slot.mayPickup(Minecraft.getInstance().player))return false;
            bridge.hudinfo$creativeClick(slot,button,action);actions++;return true;
        }finally{if(bridge.hudinfo$catalogRevision()==revision&&Minecraft.getInstance().player!=null&&Minecraft.getInstance().player.containerMenu==menu)menu.scrollTo(old);cancelNative(s);}
    }
}
