package dev.hudinfo.protection;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.equipment.Durability;
import dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry;
import dev.hudinfo.inventory.container.PresentationLease;
import dev.hudinfo.menu.MenuOptions;
import dev.hudinfo.mixin.*;
import java.util.*;
import java.lang.ref.WeakReference;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Client-side veto of precise native API operations, before prediction/packet. Never rolls back server data. */
public final class InventoryProtection {
    public static final String ID="inventory_guard";
    private static KeyMapping slotKey;
    private static WeakReference<Object> world=new WeakReference<>(null),player=new WeakReference<>(null);
    private static AbstractContainerMenu observedMenu;
    private record Lock(boolean player,int index) {}
    private static final Set<Lock> locks=new HashSet<>();
    private static boolean locksWereEnabled;
    private static long denied,invalidated;
    public static long denied(){return denied;} public static long invalidated(){return invalidated;}
    public static int sessionCount(){return locks.size();}
    private static ConfigStore optionStore;private static long optionRevision=-1,optionResources=-1;private static MenuOptions cachedOptions;
    public static MenuOptions options(){var a=HudInfoClient.instance();var store=a.configs();long revision=store.revision(),resources=a.themes().resourceRevision();if(store!=optionStore||revision!=optionRevision||resources!=optionResources){cachedOptions=a.themes().menu(store.current(),ID);optionStore=store;optionRevision=revision;optionResources=resources;}return cachedOptions;}
    public static boolean enabled(){var a=HudInfoClient.instance();return a!=null&&a.configs().current().enabled;}
    public static void keys(KeyMapping.Category category){slotKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hudinfo.lock",InputConstants.UNKNOWN.getValue(),category));}
    public static void lifecycle(Minecraft mc){if(world.get()!=mc.level||player.get()!=mc.player){clear();world=new WeakReference<>(mc.level);player=new WeakReference<>(mc.player);}if(observedMenu!=(mc.player==null?null:mc.player.containerMenu)){observedMenu=mc.player==null?null:mc.player.containerMenu;locks.removeIf(k->!k.player());}if(enabled()){boolean active=options().flag("locksEnabled");if(!active&&locksWereEnabled)clear();locksWereEnabled=active;}else if(locksWereEnabled){clear();locksWereEnabled=false;}
    ProtectionControls.lifecycle(mc);while(slotKey!=null&&slotKey.consumeClick()){} }
    public static void clear(){locks.clear();observedMenu=null;}
    // KeyboardHandler receives PRESS, REPEAT and RELEASE separately. A Screen's
    // keyPressed callback alone cannot distinguish the first two, even after tab changes.
    private static KeyEvent repeated;
    public static void keyAction(int action,KeyEvent event){
        repeated=action==InputConstants.REPEAT?event:null;
    }
    public static boolean key(KeyEvent e){
        if(slotKey==null||slotKey.isUnbound()||!slotKey.matches(e)||!enabled()||!options().flag("locksEnabled"))return false;
        var mc=Minecraft.getInstance();
        if(!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)||!known(screen)||
                !PresentationLease.focusAllowed(screen))return false;
        var owner=HudInfoClient.instance().inventoryInfo();
        if(!PresentationLease.keyboard(owner).isEmpty()||owner.preview().browser().ownsKnownInput(screen))return false;
        if(screen instanceof CreativeModeInventoryScreen){
            var field=((dev.hudinfo.inventory.creative.CreativeBridge)screen).hudinfo$search();
            if(field!=null&&field.canConsumeInput())return false;
        }
        var window=mc.getWindow();
        double x=mc.mouseHandler.xpos()*screen.width/Math.max(1,window.getWidth());
        double y=mc.mouseHandler.ypos()*screen.height/Math.max(1,window.getHeight());
        if(ProtectionControls.holding(screen))return true;
        if(ProtectionControls.foreign(screen,x,y))return false;
        var slot=ProtectionControls.slotAt(screen,x,y);
        if(!eligible(screen,slot))return false;
        if(e!=repeated&&PresentationLease.idle(owner,screen,false,false,false))toggleSlot(screen,slot);
        return true;
    }
    /** Only the player's current native menu can own protection or station controls. */
    public static boolean known(AbstractContainerScreen<?> s){
        var mc=Minecraft.getInstance();
        if(s==null||mc.player==null||mc.player.containerMenu!=s.getMenu())return false;
        if(s.getClass()==InventoryScreen.class)
            return s.getMenu()==mc.player.inventoryMenu && s.getMenu().slots.size()==46;
        if(s.getClass()==CreativeModeInventoryScreen.class){
            if(!mc.player.hasInfiniteMaterials() || mc.player.inventoryMenu.slots.size()!=46
                    || s.getMenu().getClass()!=CreativeModeInventoryScreen.ItemPickerMenu.class)return false;
            var slots=s.getMenu().slots;
            if(slots.size()==47)
                return slots.get(5) instanceof CreativeArmorSlotAccess && unwrapped(slots.get(5))==mc.player.inventoryMenu.getSlot(5)
                    && unwrapped(slots.get(45))==mc.player.inventoryMenu.getSlot(45);
            return slots.size()==54 && address(slots.get(45))==0 && address(slots.get(53))==8;
        }
        return ContainerScreenAdapterRegistry.find(s).isPresent();
    }
    /** The catalog is a generator, and the trash control is a command. Neither owns a stack. */
    public static boolean eligible(AbstractContainerScreen<?> s,Slot slot){
        if(slot==null||!known(s)||!slot.isActive())return false;
        var slots=s.getMenu().slots;
        if(s.getClass()!=CreativeModeInventoryScreen.class)
            return slot.index>=0 && slot.index<slots.size() && slots.get(slot.index)==slot;
        int address=address(slot);
        if(address<0)return false;
        if(slots.size()==54)return address<9 && slots.get(45+address)==slot;
        var real=unwrapped(slot);
        return slot instanceof CreativeArmorSlotAccess && real.index>=5 && real.index<=45
            && slots.get(real.index)==slot && Minecraft.getInstance().player.inventoryMenu.getSlot(real.index)==real;
    }
    public static Slot unwrapped(Slot slot){return slot instanceof CreativeArmorSlotAccess wrapper?wrapper.hudinfo$target():slot;}
    public static int address(Slot slot){var mc=Minecraft.getInstance();if(slot==null||mc.player==null)return -1;slot=unwrapped(slot);int index=slot.getContainerSlot();return slot.container==mc.player.getInventory()&&index>=0&&index<=40?index:-1;}
    public static Map<Integer,Integer> parseLocks(String text){var map=new LinkedHashMap<Integer,Integer>();if(text.length()>256)return Map.of();for(String token:text.split(";")){if(token.isBlank())continue;try{String[] p=token.split(":");if(p.length!=2)continue;int i=Integer.parseInt(p[0]),mode=Integer.parseInt(p[1]);if(i>=0&&i<=40&&(mode==1||mode==2))map.put(i,mode);}catch(NumberFormatException ignored){}}return Map.copyOf(map);}
    public static String encode(Map<Integer,Integer> values){return values.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(e->e.getKey()+":"+e.getValue()).collect(java.util.stream.Collectors.joining(";"));}
    private static Lock key(Slot slot){int i=address(slot);return i>=0?new Lock(true,i):new Lock(false,slot.index);}
    public static boolean locked(Slot slot){return slot!=null&&locks.contains(key(slot));}
    public static int slotMode(Slot slot){return locked(slot)?2:0;}
    /** ABI aliases for earlier test fixtures; both operate the same single lock set. No item identity state exists. */
    public static boolean itemLocked(Slot slot){return locked(slot);}
    public static void toggleItem(AbstractContainerScreen<?> screen,Slot slot){toggleSlot(screen,slot);}
    public static void toggleSlot(AbstractContainerScreen<?> screen,Slot slot){if(Minecraft.getInstance().gui.screen()!=screen||!eligible(screen,slot)||!enabled()||!options().flag("locksEnabled")||!screen.getMenu().getCarried().isEmpty())return;if(observedMenu!=screen.getMenu()){locks.removeIf(k->!k.player());observedMenu=screen.getMenu();}var key=key(slot);if(!locks.remove(key))locks.add(key);feedback("lock_changed");}
    private static boolean protectsAddress(int address){
        var mc=Minecraft.getInstance();
        if(mc.player==null||address<0||address>40)return false;
        for(var other:mc.player.inventoryMenu.slots)if(address(other)==address)return protects(other,false,false);
        return false;
    }
    public static boolean hasPlayerLocks(){
        var mc=Minecraft.getInstance();
        if(!enabled()||mc.player==null)return false;
        for(var other:mc.player.inventoryMenu.slots)
            if(address(other)>=0&&protects(other,false,false))return true;
        return false;
    }
    /** Creative sends stack updates directly, outside the Survival click path. Guard the
     * real player slots before catalog SWAP, wrapper clicks, trash-all and quick craft. */
    public static boolean vetoCreative(CreativeModeInventoryScreen s,Slot target,int id,int button,ContainerInput action){
        var mc=Minecraft.getInstance();
        if(!enabled()||mc.gui.screen()!=s||!known(s))return false;
        boolean inventory=s.getMenu().slots.size()==47;
        boolean real=eligible(s,target);
        boolean blocked=real && protects(target,false,action==ContainerInput.THROW);
        if(action==ContainerInput.SWAP && (button==40 || button>=0&&button<9))
            blocked|=protectsAddress(button);
        if(action==ContainerInput.QUICK_CRAFT || action==ContainerInput.QUICK_MOVE && (inventory||real))
            blocked|=hasPlayerLocks();
        var cursor=s.getMenu().getCarried();
        if(action==ContainerInput.PICKUP_ALL && !cursor.isEmpty())
            for(var slot:s.getMenu().slots)
                if(address(slot)>=0 && ItemStack.isSameItemSameComponents(slot.getItem(),cursor))
                    blocked|=protects(slot,false,false);
        if(!cursor.isEmpty() && (target==null && id==AbstractContainerMenu.SLOT_CLICKED_OUTSIDE
                || inventory && target==s.getMenu().getSlot(46)))
            blocked|=options().flag("guardDrop") && severity(cursor,options())==2;
        if(blocked){denied++;cancelGesture(s);feedback("creative_blocked");}
        return blocked;
    }
    public static boolean vetoHotbarLoad(Minecraft mc){
        if(!enabled()||mc.player==null||!mc.player.hasInfiniteMaterials())return false;
        for(int i=0;i<9;i++)if(protectsAddress(i)){denied++;feedback("creative_blocked");return true;}
        return false;
    }
    public static boolean vetoSwapHands(){var mc=Minecraft.getInstance();if(!enabled()||mc.player==null||mc.gui.screen()!=null)return false;int selected=mc.player.getInventory().getSelectedSlot();for(var slot:mc.player.inventoryMenu.slots)if((address(slot)==selected||address(slot)==40)&&protects(slot,false,false)){denied++;feedback("blocked");return true;}return false;}
    public static boolean commit(String key,com.google.gson.JsonElement value){
        var app=HudInfoClient.instance();
        if(app.tryingSettings()){feedback("trial");return false;}
        var store=app.configs();
        try{
            var opened=store.openEditor();
            opened.config().module(ID).settings.add(key,value);
            store.saveEditor(opened.config(),opened.revision(),c->c);
            return true;
        }catch(Exception error){feedback("save_failed");return false;}
    }
    public static int severity(ItemStack stack,MenuOptions o){
        if(!o.flag("guardEnabled"))return 0;
        var d=Durability.of(stack);
        if(d==null)return 0;
        double warning=o.number("guardWarning"),critical=Math.min(warning,o.number("guardCritical"));
        boolean absolute=o.text("guardUnit").equals("ABSOLUTE");
        // Compare in native units. For example 7 / 100 * 100 rounds above a threshold of 7.
        double value=absolute?d.remaining():d.remaining()*100.0;
        int base=absolute?1:d.maximum();
        return value<=critical*base?2:value<=warning*base?1:0;
    }
    private static boolean protects(Slot slot,boolean placing,boolean drop){if(slot==null)return false;var o=options();if(o.flag("locksEnabled")&&(locked(slot)))return true;return severity(slot.getItem(),o)==2&&(drop?o.flag("guardDrop"):o.flag("guardMove"));}
    /** Test the same policy as a native pickup without touching its gesture or reporting a denial. */
    public static boolean protectsPickup(Slot slot) {
        return enabled() && protects(slot, false, false);
    }
    /** Conservative native bulk veto: no attempt to predict an undocumented destination route. */
    public static boolean veto(int menuId,int slotId,int button,ContainerInput action){var mc=Minecraft.getInstance();lifecycle(mc);if(!enabled()||!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)||!known(screen)||screen.getMenu().containerId!=menuId)return false;var menu=screen.getMenu();Slot slot=slotId>=0&&slotId<menu.slots.size()?menu.getSlot(slotId):null;boolean placing=!menu.getCarried().isEmpty();boolean blocked=protects(slot,placing,action==ContainerInput.THROW);
        // SWAP uses a player inventory address, even when this menu omits the offhand.
        if(action==ContainerInput.SWAP && slot!=null && (button==40 || button>=0 && button<9)){
            for(var other:mc.player.inventoryMenu.slots){
                if(address(other)==button){
                    blocked|=protects(other,slot.hasItem(),false);
                    break;
                }
            }
        }
        // A native click outside the menu drops the carried item, with no backing Slot.
        if(action==ContainerInput.PICKUP && slotId==AbstractContainerMenu.SLOT_CLICKED_OUTSIDE
                && (button==0 || button==1) && placing){
            var o=options();
            blocked|=o.flag("guardDrop") && severity(menu.getCarried(),o)==2;
        }
        if(action==ContainerInput.QUICK_MOVE||action==ContainerInput.QUICK_CRAFT){for(var other:menu.slots)blocked|=protects(other,false,false);}
        if(action==ContainerInput.PICKUP_ALL&&!menu.getCarried().isEmpty())for(var other:menu.slots)if(ItemStack.isSameItemSameComponents(other.getItem(),menu.getCarried()))blocked|=protects(other,false,false);
        if(blocked){denied++;cancelGesture(screen);feedback("blocked");}return blocked;}
    public static boolean vetoSort(AbstractContainerScreen<?> screen){
        return vetoBatch(screen,false,"sort_blocked");
    }
    // These operations can choose the destination on the server or produce several
    // native clicks. Decide once before the first one, never halfway through a batch.
    public static boolean vetoBatch(AbstractContainerScreen<?> screen,boolean drop,String message){
        if(!enabled()||Minecraft.getInstance().gui.screen()!=screen||!known(screen))return false;
        var menu=screen.getMenu();
        var slots=screen instanceof CreativeModeInventoryScreen
                ? Minecraft.getInstance().player.inventoryMenu.slots : menu.slots;
        boolean blocked=drop&&options().flag("guardDrop")&&severity(menu.getCarried(),options())==2;
        for(var slot:slots)if(protects(slot,false,drop)){blocked=true;break;}
        if(blocked){denied++;feedback(message);}
        return blocked;
    }
    public static boolean supportsEssentials(){
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("inventoryessentials")
            .map(mod -> switch(mod.getMetadata().getVersion().getFriendlyString()){
                case "26.3.0.5","26.3.0.6" -> true;
                default -> false;
            }).orElse(false);
    }
    public static boolean vetoDrop(){var mc=Minecraft.getInstance();if(!enabled()||mc.player==null||mc.gui.screen()!=null)return false;var selected=mc.player.getInventory().getSelectedSlot();for(var slot:mc.player.inventoryMenu.slots)if(address(slot)==selected&&protects(slot,false,true)){denied++;feedback("blocked");return true;}return false;}
    public static void cancelGesture(AbstractContainerScreen<?> s){var a=(InventoryScreenAccess)s;a.hudinfo$quickCrafting(false);a.hudinfo$quickCraftSlots().clear();a.hudinfo$doubleclick(false);a.hudinfo$lastClickSlot(null);a.hudinfo$skipRelease(true);}
    public static void feedback(String key){var mc=Minecraft.getInstance();if(mc.player!=null)mc.gui.hud.setOverlayMessage(Component.translatable("hudinfo.guard."+key),false);}
    public static void sample(dev.hudinfo.theme.HudPainter p,MenuOptions o,boolean demo){ProtectionControls.sample(p,o,demo);}
    private InventoryProtection(){}
}
