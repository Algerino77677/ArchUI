package dev.hudinfo.inventory;

import java.lang.ref.WeakReference;
import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Single owner of grid gestures. Only the native game-mode API may mutate a container. */
public final class InventoryInputAdapter {
    private final WeakReference<InventoryScreen> screen;
    private int pressedSlot=-1,button=-1,stateId,containerId;
    private net.minecraft.client.input.MouseButtonInfo ownedPress;private boolean holding,handled,cancelled;
    private ItemStack carried=ItemStack.EMPTY;
    private List<ItemStack> slots=List.of();
    private long actions;
    private final Set<Integer> dragSlots=new LinkedHashSet<>();
    private int lastPickup=-1;
    private long lastPickupTime;
    private ItemStack lastPickupItem=ItemStack.EMPTY;
    private long lastShiftTime;
    private double lastShiftX,lastShiftY;
    public InventoryInputAdapter(InventoryScreen screen){this.screen=new WeakReference<>(screen);}
    public boolean holding(){return holding;}
    public long actions(){return actions;}
    public boolean selected(int id){return !cancelled && !handled && dragSlots.contains(id);}
    private void forgetDouble(){lastPickup=-1;lastPickupTime=0;lastPickupItem=ItemStack.EMPTY;}
    public void cancel(){cancelled=true;carried=ItemStack.EMPTY;slots=List.of();dragSlots.clear();forgetDouble();}
    private void resetGesture(){ownedPress=null;holding=false;handled=false;cancelled=false;pressedSlot=-1;button=-1;carried=ItemStack.EMPTY;slots=List.of();dragSlots.clear();}
    public void clear(){resetGesture();forgetDouble();lastShiftTime=0;}
    public void close(){clear();screen.clear();}
    private InventoryMenu menu(){var c=Minecraft.getInstance();var s=screen.get();return s!=null && c.gui.screen()==s && c.player!=null && c.gameMode!=null && c.player.containerMenu==s.getMenu() && c.player.inventoryMenu==s.getMenu()?s.getMenu():null;}
    private static boolean storage(int id){return id>=9 && id<45;}
    private Slot slot(InventoryMenu menu,int id){return menu!=null && storage(id) && id<menu.slots.size() && menu.getSlot(id).index==id?menu.getSlot(id):null;}
    private boolean canClick(InventoryMenu menu,Slot slot){
        if(slot==null || !slot.isActive())return false;
        var cursor=menu.getCarried();var target=slot.getItem();
        if(!target.isEmpty() && !slot.mayPickup(Minecraft.getInstance().player))return false;
        if(!cursor.isEmpty() && !slot.mayPlace(cursor))return false;
        // Moving a bundle as an item is supported; operating on its contents is outside this stage.
        return cursor.isEmpty() || target.isEmpty() || !(cursor.has(DataComponents.BUNDLE_CONTENTS) || target.has(DataComponents.BUNDLE_CONTENTS));
    }
    private void snapshot(InventoryMenu menu){stateId=menu.getStateId();containerId=menu.containerId;carried=menu.getCarried().copy();slots=menu.slots.stream().map(s->s.getItem().copy()).toList();}
    private boolean unchanged(InventoryMenu menu){
        if(menu==null || menu.containerId!=containerId || menu.getStateId()!=stateId || menu.slots.size()!=slots.size() || !ItemStack.matches(carried,menu.getCarried()))return false;
        for(int i=0;i<slots.size();i++)if(!ItemStack.matches(slots.get(i),menu.getSlot(i).getItem()))return false;return true;
    }
    public void tick(){if(holding&&dev.hudinfo.inventory.container.PresentationLease.completed(ownedPress,screen.get()))clear();if(lastPickup!=-1 && System.nanoTime()-lastPickupTime>=250_000_000L)forgetDouble();if(holding && !handled && !cancelled && !unchanged(menu()))cancel();}
    public void press(SlotViewModel.Cell cell,MouseButtonEvent event){
        resetGesture();ownedPress=dev.hudinfo.inventory.container.PresentationLease.press();holding=true;button=event.button();pressedSlot=cell==null?-1:cell.menuSlotId();
        var menu=menu();var slot=slot(menu,pressedSlot);
        if(cell==null || !cell.available() || !canClick(menu,slot) || (button!=InputConstants.MOUSE_BUTTON_LEFT && button!=InputConstants.MOUSE_BUTTON_RIGHT)){cancel();return;}
        if(!ItemStack.matches(cell.item().stack(),slot.getItem())){cancel();return;}
        snapshot(menu);
        if(event.hasShiftDown()){
            forgetDouble();
            // Bulk shift-double-click remains native-only. A quick second press must not hit
            // a different stack that visual sorting moved under the same pointer.
            if(System.nanoTime()-lastShiftTime<250_000_000L && Math.abs(event.x()-lastShiftX)<=4 && Math.abs(event.y()-lastShiftY)<=4){cancel();return;}
            if(carried.isEmpty() && slot.hasItem()){lastShiftTime=System.nanoTime();lastShiftX=event.x();lastShiftY=event.y();dispatch(menu,pressedSlot,0,ContainerInput.QUICK_MOVE);handled=true;}else cancel();return;
        }
        if(button==InputConstants.MOUSE_BUTTON_LEFT && pressedSlot==lastPickup && System.nanoTime()-lastPickupTime<250_000_000L && !carried.isEmpty() && ItemStack.isSameItemSameComponents(carried,lastPickupItem) && !slot.hasItem() && menu.canTakeItemForPickAll(carried,slot)){
            dispatch(menu,pressedSlot,0,ContainerInput.PICKUP_ALL);handled=true;forgetDouble();return;
        }
        forgetDouble();
        if(carried.isEmpty()){
            var picked=slot.getItem().copy();dispatch(menu,pressedSlot,button==InputConstants.MOUSE_BUTTON_LEFT?0:1,ContainerInput.PICKUP);handled=true;
            if(button==InputConstants.MOUSE_BUTTON_LEFT && !picked.isEmpty()){lastPickup=pressedSlot;lastPickupTime=System.nanoTime();lastPickupItem=picked;}
        }else addDrag(menu,pressedSlot);
    }
    private boolean canDrag(InventoryMenu menu,int id){var target=slot(menu,id);return target!=null && target.isActive() && target.mayPlace(carried) && menu.canDragTo(target) && AbstractContainerMenu.canItemQuickReplace(target,carried,true);}
    private void addDrag(InventoryMenu menu,int id){if(canDrag(menu,id) && dragSlots.size()<carried.getCount())dragSlots.add(id);}
    public void drag(SlotViewModel.Cell cell,MouseButtonEvent event){
        if(!holding || handled || cancelled)return;
        var menu=menu();if(event.button()!=button || !unchanged(menu)){cancel();return;}if(cell!=null)addDrag(menu,cell.menuSlotId());
    }
    public void swap(SlotViewModel.Cell cell,int hotbar){
        clear();var menu=menu();var target=slot(menu,cell==null?-1:cell.menuSlotId());var c=Minecraft.getInstance();
        if(cell==null || !cell.available() || !canClick(menu,target) || !menu.getCarried().isEmpty() || !(hotbar>=0 && hotbar<9 || hotbar==40) || !ItemStack.matches(cell.item().stack(),target.getItem()))return;
        var other=menu.getSlot(hotbar==40?45:36+hotbar);if(!other.isActive() || !other.mayPickup(c.player) || !target.mayPlace(other.getItem()) || !other.mayPlace(target.getItem()))return;
        dispatch(menu,cell.menuSlotId(),hotbar,ContainerInput.SWAP);
    }
    public void release(SlotViewModel.Cell cell,MouseButtonEvent event){
        if(!holding)return;
        var menu=menu();
        if(!cancelled && !handled && event.button()==button && cell!=null && unchanged(menu)){
            if(dragSlots.size()>1 && dragSlots.contains(cell.menuSlotId())){
                if(dragSlots.stream().anyMatch(id->!canDrag(menu,id))){clear();return;}
                int type=button==InputConstants.MOUSE_BUTTON_LEFT?0:1;
                // Begin/add/end are emitted together only after validation. No server gesture survives cancellation.
                dispatch(menu,-999,AbstractContainerMenu.getQuickcraftMask(0,type),ContainerInput.QUICK_CRAFT);
                for(int id:dragSlots)dispatch(menu,id,AbstractContainerMenu.getQuickcraftMask(1,type),ContainerInput.QUICK_CRAFT);
                dispatch(menu,-999,AbstractContainerMenu.getQuickcraftMask(2,type),ContainerInput.QUICK_CRAFT);
            }else if(cell.menuSlotId()==pressedSlot && canClick(menu,slot(menu,pressedSlot)))dispatch(menu,pressedSlot,button==InputConstants.MOUSE_BUTTON_LEFT?0:1,ContainerInput.PICKUP);
        }
        resetGesture();
    }
    private void dispatch(InventoryMenu menu,int slot,int button,ContainerInput input){var c=Minecraft.getInstance();c.gameMode.handleContainerInput(menu.containerId,slot,button,input,c.player);actions++;}
}
