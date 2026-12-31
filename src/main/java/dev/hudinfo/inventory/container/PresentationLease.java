package dev.hudinfo.inventory.container;

import dev.hudinfo.inventory.InventoryInfo;
import dev.hudinfo.mixin.InventoryScreenAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.MenuType;
import dev.hudinfo.protection.InventoryProtection;
import dev.hudinfo.protection.ProtectionControls;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Shared temporary mode lease. It never changes a menu, stack, profile or packet. */
public final class PresentationLease {
    // Gameplay flags on MouseHandler are not updated for releases over a Screen.
    // Observe the client's own edges before any Screen/Fabric consumer can eat them.
    private static int buttons;
    public static void edge(int button,int action){
        if(button<1 || button>3)return;
        if(action==1)buttons|=1<<button;
        else if(action==0)buttons&=~(1<<button);
    }
    public static boolean down(int button){return (buttons & (1<<button))!=0;}
    public static boolean held(){return buttons!=0;}
    public static void reconcileFocus(Minecraft client){
        if(!client.isWindowActive())buttons=0;
    }
    private ContainerPresentationController.Mode temporary;
    public ContainerPresentationController.Mode temporary(){return temporary;}
    public void clear(){temporary=null;} public void select(ContainerPresentationController.Mode mode){temporary=mode;}
    public boolean toggle(boolean active, boolean permitted){
        if(!permitted)return false;
        temporary=active?ContainerPresentationController.Mode.VANILLA:ContainerPresentationController.Mode.TRUE_CUSTOM;
        return true;
    }
    private static final java.util.Set<MenuType<?>> WORK_MENUS=java.util.Set.of(
        MenuType.CRAFTING, MenuType.ANVIL, MenuType.SMITHING, MenuType.STONECUTTER,
        MenuType.GRINDSTONE, MenuType.LOOM, MenuType.CARTOGRAPHY_TABLE, MenuType.ENCHANTMENT);
    /**
     * A screen replacement can hide a server-owned cursor and abandon a live menu.
     * Check actual owners before either Nearby or Studio asks vanilla to close it.
     * Only recognized exact menus have the player slots and work area assumed here.
     */
    public static String transitionRisk(InventoryInfo owner,AbstractContainerScreen<?> screen,boolean panelCapture){
        var player=Minecraft.getInstance().player;
        if(player==null||!InventoryProtection.known(screen))return "unavailable";
        var menu=screen.getMenu();
        if(!menu.getCarried().isEmpty()||!player.inventoryMenu.getCarried().isEmpty())return "carried";
        boolean root=menu==player.inventoryMenu||screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
        if(root||WORK_MENUS.contains(menu.getType())){
            var work=root?player.inventoryMenu:menu;
            int end=root?5:work.slots.size()-36;
            for(int i=0;i<end;i++)if(work.getSlot(i).hasItem())return "work_items";
        }
        var input=(InventoryScreenAccess)screen;
        // In 26.3 a completed split leaves the native selection set populated until
        // the next press. The menu's quick-craft flag is the lifetime of the drag.
        if(input.hudinfo$quickCrafting() || ProtectionControls.holding(screen)
                || owner.presentationPressPending(panelCapture)) return "gesture";
        return null;
    }
    public static boolean idle(InventoryInfo owner,AbstractContainerScreen<?> screen,boolean holding,boolean widgetGesture,boolean buttonPress){
        return reason(owner,screen,holding,widgetGesture,buttonPress).isEmpty();
    }
    public static String reason(InventoryInfo owner,AbstractContainerScreen<?> screen,boolean holding,boolean widgetGesture,boolean buttonPress){
        // Widget integrations can consume a release without retiring Screen.isDragging().
        // Use the active quick-craft flag, owned gestures and observed button edges.
        // Screen focus/drag bookkeeping alone is not an item transaction.
        
        if(screen==null)return "screen_missing";
        if(owner.presentationPressPending(buttonPress))return "mode_release";
        if(holding)return "item_gesture";if(widgetGesture)return "widget_gesture";
        if(((InventoryScreenAccess)screen).hudinfo$quickCrafting())return "quick_craft";
        if(down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT))return "right_button";if(down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE))return "middle_button";
        if(!buttonPress&&down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT))return "left_button";return "";
    }
    public static net.minecraft.client.input.MouseButtonInfo press(){return ((dev.hudinfo.mixin.ContainerGestureMouseAccess)Minecraft.getInstance().mouseHandler).hudinfo$activeButton();}
    /** Retire only an owned snapshot whose observed native press has ended. Never clear native quick-craft. */
    public static boolean completed(net.minecraft.client.input.MouseButtonInfo token,AbstractContainerScreen<?> screen){return token!=null&&screen!=null&&Minecraft.getInstance().gui.screen()==screen&&press()==null&&!((InventoryScreenAccess)screen).hudinfo$quickCrafting();}
    public static String keyboard(InventoryInfo owner){return Minecraft.getInstance().options.keyDebugModifier.isDown()?"debug_modifier":owner.preview().ownsKeyboard()?"preview_keyboard":"";}
    public static boolean focusAllowed(AbstractContainerScreen<?> screen){
        return !(screen.getFocused() instanceof EditBox)&&!Minecraft.getInstance().options.keyDebugModifier.isDown();
    }
}
