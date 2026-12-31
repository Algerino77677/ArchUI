package dev.hudinfo.inventory.container;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.*;

/** Exact coverage contract. A future screen must provide its own audited descriptor. */
public record ContainerPresentationDescriptor(String id,Class<? extends AbstractContainerScreen<?>> screen,
        Class<? extends AbstractContainerMenu> menu,Supplier<MenuType<?>> type,int slots,
        Identifier nativeArtwork,int artworkDraws,List<String> nativeLabels,List<String> owners) {
    public static final ContainerPresentationDescriptor CHEST_27=new ContainerPresentationDescriptor("storage_27",ContainerScreen.class,ChestMenu.class,()->MenuType.GENERIC_9x3,63,
        Identifier.withDefaultNamespace("textures/gui/container/generic_54.png"),2,List.of("container_title","player_inventory_title"),List.of("minecraft:menu-slots-cursor-tooltip","hudinfo:chrome-layout-controls","clientsort:original-buttons"));
    private static ContainerPresentationDescriptor station(String id,Class<? extends AbstractContainerScreen<?>> screen,Class<? extends AbstractContainerMenu> menu,Supplier<MenuType<?>> type,String artwork){
        return new ContainerPresentationDescriptor(id,screen,menu,type,ContainerScreenAdapterRegistry.byId(id).orElseThrow().workSlots()+36,Identifier.withDefaultNamespace("textures/gui/container/"+artwork+".png"),1,List.of("container_title","player_inventory_title"),List.of("minecraft:menu-slots-widgets-cursor-tooltip","hudinfo:chrome-layout-controls"));
    }
    private static final List<ContainerPresentationDescriptor> ALL=List.of(CHEST_27,
        new ContainerPresentationDescriptor("storage_54",ContainerScreen.class,ChestMenu.class,()->MenuType.GENERIC_9x6,90,CHEST_27.nativeArtwork(),2,CHEST_27.nativeLabels(),CHEST_27.owners()),
        station("furnace",FurnaceScreen.class,FurnaceMenu.class,()->MenuType.FURNACE,"furnace"),
        station("blast_furnace",BlastFurnaceScreen.class,BlastFurnaceMenu.class,()->MenuType.BLAST_FURNACE,"blast_furnace"),
        station("smoker",SmokerScreen.class,SmokerMenu.class,()->MenuType.SMOKER,"smoker"),
        station("anvil",AnvilScreen.class,AnvilMenu.class,()->MenuType.ANVIL,"anvil"),
        station("brewing",BrewingStandScreen.class,BrewingStandMenu.class,()->MenuType.BREWING_STAND,"brewing_stand"),
        station("crafting",CraftingScreen.class,CraftingMenu.class,()->MenuType.CRAFTING,"crafting_table"),
        station("smithing",SmithingScreen.class,SmithingMenu.class,()->MenuType.SMITHING,"smithing"),
        station("stonecutter",StonecutterScreen.class,StonecutterMenu.class,()->MenuType.STONECUTTER,"stonecutter"),
        station("grindstone",GrindstoneScreen.class,GrindstoneMenu.class,()->MenuType.GRINDSTONE,"grindstone"),
        station("hopper",HopperScreen.class,HopperMenu.class,()->MenuType.HOPPER,"hopper"),
        station("shulker",ShulkerBoxScreen.class,ShulkerBoxMenu.class,()->MenuType.SHULKER_BOX,"shulker_box"),
        station("dispenser",DispenserScreen.class,DispenserMenu.class,()->MenuType.GENERIC_3x3,"dispenser"),
        station("loom",LoomScreen.class,LoomMenu.class,()->MenuType.LOOM,"loom"),
        station("cartography",CartographyTableScreen.class,CartographyTableMenu.class,()->MenuType.CARTOGRAPHY_TABLE,"cartography_table"),
        station("enchanting",EnchantmentScreen.class,EnchantmentMenu.class,()->MenuType.ENCHANTMENT,"enchanting_table"));
    public static List<ContainerPresentationDescriptor> all(){return ALL;}
    public static Optional<ContainerPresentationDescriptor> find(String id){return ALL.stream().filter(d->d.id().equals(id)).findFirst();}
    public boolean station(){return !ContainerScreenAdapterRegistry.byId(id).orElseThrow().storage();}
    public boolean matches(AbstractContainerScreen<?> value){if(value==null||value.getClass()!=screen||value.getMenu().getClass()!=menu||value.getMenu().getType()!=type.get()||value.getMenu().slots.size()!=slots)return false;var nativeContract=ContainerScreenAdapterRegistry.byId(id).orElseThrow();for(int i=0;i<slots;i++){var slot=value.getMenu().getSlot(i);boolean nativeClass=slot.getClass()==Slot.class||id.equals("shulker")&&i<27&&slot.getClass()==ShulkerBoxSlot.class||station()&&i<nativeContract.workSlots()&&(
            slot.getClass().getName().equals("net.minecraft.world.inventory.FurnaceFuelSlot")
            ||slot.getClass().getName().equals("net.minecraft.world.inventory.FurnaceResultSlot")
            ||(id.equals("anvil")||id.equals("smithing"))&&slot.getClass().getName().startsWith("net.minecraft.world.inventory.ItemCombinerMenu$")
            ||id.equals("crafting")&&i==0&&slot.getClass()==ResultSlot.class
            ||id.equals("brewing")&&Set.of("PotionSlot","IngredientsSlot","FuelSlot").stream().anyMatch(n->slot.getClass().getName().equals("net.minecraft.world.inventory.BrewingStandMenu$"+n))
            ||id.equals("stonecutter")&&Set.of("net.minecraft.world.inventory.StonecutterMenu$1","net.minecraft.world.inventory.StonecutterMenu$2").contains(slot.getClass().getName())
            ||id.equals("loom")&&Set.of("net.minecraft.world.inventory.LoomMenu$3","net.minecraft.world.inventory.LoomMenu$4","net.minecraft.world.inventory.LoomMenu$5","net.minecraft.world.inventory.LoomMenu$6").contains(slot.getClass().getName())
            ||id.equals("cartography")&&Set.of("net.minecraft.world.inventory.CartographyTableMenu$3","net.minecraft.world.inventory.CartographyTableMenu$4","net.minecraft.world.inventory.CartographyTableMenu$5").contains(slot.getClass().getName())
            ||id.equals("enchanting")&&Set.of("net.minecraft.world.inventory.EnchantmentMenu$2","net.minecraft.world.inventory.EnchantmentMenu$3").contains(slot.getClass().getName())
            ||id.equals("grindstone")&&Set.of("net.minecraft.world.inventory.GrindstoneMenu$2","net.minecraft.world.inventory.GrindstoneMenu$3","net.minecraft.world.inventory.GrindstoneMenu$4").contains(slot.getClass().getName()));
            if(!nativeClass||slot.index!=i||!nativeContract.standardPosition(i,slot.x,slot.y))return false;}return true;}
    public String layoutFailure(InventoryStudioOptions studio,InventoryStudioLayout layout,InventoryOptions options){
        if(!layout.valid())return layout.error();
        for(var role:List.of(InventoryPart.GRID,InventoryPart.PREVIEW,InventoryPart.PINNED,InventoryPart.COUNTER))if(!studio.panel(role).visible())return "required_panel";
        if(!ContainerLayout.fitsPlayer(studio,layout,InventoryPart.PREVIEW)||!ContainerLayout.fitsPlayer(studio,layout,InventoryPart.PINNED))return "player_slot_coverage";
        var r=layout.get(InventoryPart.GRID);var p=studio.panel(InventoryPart.GRID);int cell=Math.max(18,(int)Math.round(options.grid().cellSize()*p.scale())),gap=(int)Math.round(options.grid().spacing()*p.scale());
        int columns=Math.max(1,Math.min(options.grid().columns(),(r.width()-2*p.padding()+gap)/(cell+gap))),rows=(r.height()-2*p.padding()-ContainerLayout.heading(studio)+gap)/(cell+gap);
        return station()?r.width()<184||r.height()<100?"size":"":columns*rows<(slots-36)?"container_slot_coverage":"";
    }
    public static Rect noReservedArtwork(){return new Rect(0,0,0,0);}
}
