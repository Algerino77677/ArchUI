package dev.hudinfo.inventory.container;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.world.inventory.*;

/** Exact vanilla protocols only. Similar slot counts never confer capabilities. */
public final class ContainerScreenAdapterRegistry {
    public enum Role { STORAGE, PLAYER, HOTBAR, INPUT, OUTPUT, FUEL }
    public record Adapter(String id,Class<? extends AbstractContainerScreen<?>> screen,Class<? extends AbstractContainerMenu> menu,
            Supplier<MenuType<?>> type,int workSlots,int imageHeight,boolean storage,boolean moveWork,Map<Integer,Role> roles) {
        public Adapter { roles=Map.copyOf(roles); }
        public Role role(int id){return id>=workSlots? id<workSlots+27?Role.PLAYER:Role.HOTBAR:storage?Role.STORAGE:roles.getOrDefault(id,Role.INPUT);}
        public boolean matches(Screen s){return s!=null&&s.getClass()==screen&&s instanceof AbstractContainerScreen<?> c&&c.getMenu().getClass()==menu&&c.getMenu().getType()==type.get()&&c.getMenu().slots.size()==workSlots+36;}
        public String group(){return storage?"storage":moveWork?"processing":"utility";}
        /** Audited 26.3 builders. Modified coordinates are not implicitly supported. */
        public boolean standardPosition(int slot,int x,int y){
            if(slot<0||slot>=workSlots+36||x<0||y<0||x>160||y>imageHeight-16)return false;
            return position(slot)==xy(x,y);
        }
        public int position(int slot){if(slot<0||slot>=workSlots+36)return -1;int expected;
            if(slot>=workSlots){int n=slot-workSlots;int rowY=id.equals("hopper")?51:id.startsWith("storage_")?imageHeight-83:84;expected=xy(8+(n%9)*18,rowY+(n<27?n/9*18:58));}
            else expected=switch(id){
                case "storage_27","storage_54","shulker"->xy(8+slot%9*18,18+slot/9*18);
                case "hopper"->xy(44+slot*18,20);
                case "dispenser"->xy(62+slot%3*18,17+slot/3*18);
                case "furnace","blast_furnace","smoker"->switch(slot){case 0->xy(56,17);case 1->xy(56,53);default->xy(116,35);};
                case "brewing"->switch(slot){case 0->xy(56,51);case 1->xy(79,58);case 2->xy(102,51);case 3->xy(79,17);default->xy(17,17);};
                case "crafting"->slot==0?xy(124,35):xy(30+(slot-1)%3*18,17+(slot-1)/3*18);
                case "stonecutter"->slot==0?xy(20,33):xy(143,33);
                case "smithing"->slot==3?xy(98,48):xy(8+slot*18,48);
                case "anvil"->xy(slot==0?27:slot==1?76:134,47);
                case "grindstone"->slot==2?xy(129,34):xy(49,slot==0?19:40);
                case "loom"->switch(slot){case 0->xy(13,26);case 1->xy(33,26);case 2->xy(23,45);default->xy(143,57);};
                case "cartography"->switch(slot){case 0->xy(15,15);case 1->xy(15,52);default->xy(145,39);};
                case "enchanting"->xy(slot==0?15:35,47);
                default->-1;
            };return expected;
        }
    }
    private static int xy(int x,int y){return (x<<16)|(y&65535);}
    private static final List<Adapter> ALL=List.of(
        a("storage_27",ContainerScreen.class,ChestMenu.class,()->MenuType.GENERIC_9x3,27,168,true,false,Map.of()),
        a("storage_54",ContainerScreen.class,ChestMenu.class,()->MenuType.GENERIC_9x6,54,222,true,false,Map.of()),
        a("shulker",ShulkerBoxScreen.class,ShulkerBoxMenu.class,()->MenuType.SHULKER_BOX,27,167,true,false,Map.of()),
        a("hopper",HopperScreen.class,HopperMenu.class,()->MenuType.HOPPER,5,133,true,false,Map.of()),
        a("dispenser",DispenserScreen.class,DispenserMenu.class,()->MenuType.GENERIC_3x3,9,166,true,false,Map.of()),
        a("furnace",FurnaceScreen.class,FurnaceMenu.class,()->MenuType.FURNACE,3,166,false,true,Map.of(1,Role.FUEL,2,Role.OUTPUT)),
        a("blast_furnace",BlastFurnaceScreen.class,BlastFurnaceMenu.class,()->MenuType.BLAST_FURNACE,3,166,false,true,Map.of(1,Role.FUEL,2,Role.OUTPUT)),
        a("smoker",SmokerScreen.class,SmokerMenu.class,()->MenuType.SMOKER,3,166,false,true,Map.of(1,Role.FUEL,2,Role.OUTPUT)),
        a("brewing",BrewingStandScreen.class,BrewingStandMenu.class,()->MenuType.BREWING_STAND,5,166,false,true,Map.of(0,Role.INPUT,1,Role.INPUT,2,Role.INPUT,3,Role.INPUT,4,Role.FUEL)),
        a("crafting",CraftingScreen.class,CraftingMenu.class,()->MenuType.CRAFTING,10,166,false,false,Map.of(0,Role.OUTPUT)),
        a("stonecutter",StonecutterScreen.class,StonecutterMenu.class,()->MenuType.STONECUTTER,2,166,false,false,Map.of(1,Role.OUTPUT)),
        a("smithing",SmithingScreen.class,SmithingMenu.class,()->MenuType.SMITHING,4,166,false,false,Map.of(3,Role.OUTPUT)),
        a("anvil",AnvilScreen.class,AnvilMenu.class,()->MenuType.ANVIL,3,166,false,false,Map.of(2,Role.OUTPUT)),
        a("grindstone",GrindstoneScreen.class,GrindstoneMenu.class,()->MenuType.GRINDSTONE,3,166,false,false,Map.of(2,Role.OUTPUT)),
        a("loom",LoomScreen.class,LoomMenu.class,()->MenuType.LOOM,4,166,false,false,Map.of(3,Role.OUTPUT)),
        a("cartography",CartographyTableScreen.class,CartographyTableMenu.class,()->MenuType.CARTOGRAPHY_TABLE,3,166,false,false,Map.of(2,Role.OUTPUT)),
        a("enchanting",EnchantmentScreen.class,EnchantmentMenu.class,()->MenuType.ENCHANTMENT,2,166,false,false,Map.of())
    );
    private static Adapter a(String id,Class<? extends AbstractContainerScreen<?>> s,Class<? extends AbstractContainerMenu> m,Supplier<MenuType<?>> type,int n,int h,boolean storage,boolean work,Map<Integer,Role> roles){return new Adapter(id,s,m,type,n,h,storage,work,roles);}
    public static List<Adapter> all(){return ALL;}
    public static Optional<Adapter> find(Screen s){return ALL.stream().filter(a->a.matches(s)).findFirst();}
    public static Optional<Adapter> byId(String id){return ALL.stream().filter(a->a.id.equals(id)).findFirst();}
    private ContainerScreenAdapterRegistry(){}
}
