package dev.hudinfo.inventory.interaction;

import java.lang.ref.WeakReference;
import java.util.*;
import dev.hudinfo.config.ContainerInteractionOptions;
import dev.hudinfo.protection.InventoryProtection;
import dev.hudinfo.mixin.InventoryScreenAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;

/** A bounded lease on one original menu slot. Stack identity is a weak token, never a data source. */
public final class PinnedContainerSession {
    private static WeakReference<PinnedContainerSession> observer=new WeakReference<>(null);
    private final ContainerActionAdapter adapter=new BundleActionAdapter();
    private WeakReference<InventoryScreen> screen=new WeakReference<>(null);
    private WeakReference<ItemStack> identity=new WeakReference<>(null);
    private WeakReference<net.minecraft.world.inventory.InventoryMenu> menu=new WeakReference<>(null);
    private WeakReference<net.minecraft.world.inventory.Slot> sourceSlot=new WeakReference<>(null);
    private int slot=-1,menuId,state,ticks;
    private ItemStack baseline=ItemStack.EMPTY,pressedSource=ItemStack.EMPTY,pressedCursor=ItemStack.EMPTY,expectedSource=ItemStack.EMPTY,expectedCursor=ItemStack.EMPTY;
    private ContainerActionAdapter.Action armed;
    private int selection;
    private int selected=-1;
    public int selected(){return selected;}
    private boolean pending,rootConfirmed,cursorConfirmed,changed;
    private Object capabilityContents;private ItemStack capabilityCursor=ItemStack.EMPTY;private Set<ContainerActionAdapter.Action> cached=Set.of(ContainerActionAdapter.Action.READ);
    private long evaluations;
    private String reason="closed";
    public String reason(){return reason;}
    private boolean stop(String value){clear();reason=value;return false;}
    public long evaluations(){return evaluations;}
    public boolean active(){return slot>=0;}
    public boolean pending(){return pending;}
    public int slot(){return slot;}
    public boolean takeChanged(){boolean result=changed;changed=false;return result;}
    public void pin(InventoryScreen s,int id){clear();screen=new WeakReference<>(s);menu=new WeakReference<>(s.getMenu());sourceSlot=new WeakReference<>(s.getMenu().getSlot(id));slot=id;menuId=s.getMenu().containerId;var live=s.getMenu().getSlot(id).getItem();identity=new WeakReference<>(live);baseline=live.copy();observer=new WeakReference<>(this);}
    public void clear(){if(observer.get()==this)observer.clear();screen.clear();identity.clear();menu.clear();sourceSlot.clear();slot=-1;selected=-1;baseline=pressedSource=pressedCursor=expectedSource=expectedCursor=capabilityCursor=ItemStack.EMPTY;capabilityContents=null;cached=Set.of(ContainerActionAdapter.Action.READ);armed=null;pending=rootConfirmed=cursorConfirmed=changed=false;ticks=0;}
    private boolean valid(){var c=Minecraft.getInstance();var s=screen.get();return active() && s!=null && c.gui.screen()==s && c.level!=null && c.player!=null && s.getMenu()==menu.get() && c.player.containerMenu==s.getMenu() && s.getMenu().containerId==menuId && slot<s.getMenu().slots.size() && s.getMenu().getSlot(slot)==sourceSlot.get() && sourceSlot.get().index==slot && !c.player.isSpectator();}
    private ItemStack live(){return screen.get().getMenu().getSlot(slot).getItem();}
    public boolean tick(ContainerInteractionOptions o){
        if(!active())return false;
        if(!valid() || !o.pinned())return stop("context");
        if(pending){
            // Accepted native clicks may have no acknowledgement when prediction matches. Never infer success from time.
            if(++ticks>100)return stop("timeout");
            if(live()!=identity.get())return stop("pending identity");
            if(!ItemStack.matches(live(),expectedSource))return stop("pending source");
            if(!ItemStack.matches(screen.get().getMenu().getCarried(),expectedCursor))return stop("pending cursor");
        }else if(live()!=identity.get() || live().isEmpty())return stop("source identity");
        else if(!ItemStack.matches(live(),baseline)){
            if(o.closeOnChange())return stop("source content");baseline=live().copy();changed=true;armed=null;
        }
        return true;
    }
    public Set<ContainerActionAdapter.Action> capabilities(boolean interactive){
        if(!interactive || pending || !valid() || slot<9 || slot>45 || live()!=identity.get() || live().getCount()!=1 || !sourceSlot.get().isActive() || !sourceSlot.get().allowModification(Minecraft.getInstance().player)
                || InventoryProtection.protectsPickup(sourceSlot.get()))return Set.of(ContainerActionAdapter.Action.READ);
        var cursor=screen.get().getMenu().getCarried();var contents=live().get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        if(capabilityContents!=contents || !ItemStack.matches(capabilityCursor,cursor)){cached=Set.copyOf(adapter.capabilities(live(),cursor));capabilityContents=contents;capabilityCursor=cursor.copy();evaluations++;}
        return cached;
    }
    // A fast pointer move and click can both arrive before the next draw. Let
    // vanilla finish the old hover first, or its later clear overwrites SELECT.
    private void finishPreviousHover() {
        var s=screen.get();
        var access=(InventoryScreenAccess)s;
        var source=sourceSlot.get();
        if(access.hudinfo$hoveredSlot()!=source)return;
        var mc=Minecraft.getInstance();
        double x=mc.mouseHandler.xpos()*s.width/Math.max(1,mc.getWindow().getWidth());
        double y=mc.mouseHandler.ypos()*s.height/Math.max(1,mc.getWindow().getHeight());
        if(access.hudinfo$slotAt(x,y)==source)return;
        access.hudinfo$hoveredSlot(null);
        access.hudinfo$endHover(source);
    }
    public void arm(ContainerActionAdapter.Action action,int index,boolean interactive){
        armed=null;if(!capabilities(interactive).contains(action) || action==ContainerActionAdapter.Action.READ)return;
        if(action==ContainerActionAdapter.Action.SELECT) {
            finishPreviousHover();
            if(!capabilities(interactive).contains(action))return;
        }
        state=screen.get().getMenu().getStateId();pressedSource=live().copy();pressedCursor=screen.get().getMenu().getCarried().copy();armed=action;selection=index;
    }
    public void cancelGesture(){armed=null;pressedSource=pressedCursor=ItemStack.EMPTY;}
    public boolean release(ContainerActionAdapter.Action action,int index,boolean interactive){
        var next=armed;armed=null;
        if(next==null || next!=action || index!=selection || !valid() || state!=screen.get().getMenu().getStateId() || !capabilities(interactive).contains(next) || !ItemStack.matches(live(),pressedSource) || !ItemStack.matches(screen.get().getMenu().getCarried(),pressedCursor)){cancelGesture();return false;}
        if(!adapter.execute(next,next==ContainerActionAdapter.Action.EXTRACT?selected:index,slot,live())){cancelGesture();return false;}
        selected=next==ContainerActionAdapter.Action.SELECT?index:-1;
        expectedSource=live().copy();expectedCursor=screen.get().getMenu().getCarried().copy();pending=true;ticks=0;rootConfirmed=false;cursorConfirmed=ItemStack.matches(pressedCursor,expectedCursor);cancelGesture();return true;
    }
    /** Called only after vanilla applies an actual server packet on the client thread. No packet or live stack retained. */
    public static void received(int containerId,int updatedSlot,boolean full,boolean cursor){var active=observer.get();if(active!=null)active.confirm(containerId,updatedSlot,full,cursor);}
    private void confirm(int containerId,int updatedSlot,boolean full,boolean cursor){
        if(!pending || !valid())return;
        boolean root=(full || updatedSlot==slot)&&containerId==menuId;
        if(root){if(!ItemStack.matches(live(),expectedSource)){stop("server source mismatch");return;}rootConfirmed=true;identity=new WeakReference<>(live());}
        if(cursor || full&&containerId==menuId){if(!ItemStack.matches(screen.get().getMenu().getCarried(),expectedCursor)){stop("server cursor mismatch");return;}cursorConfirmed=true;}
        if(rootConfirmed&&cursorConfirmed){pending=false;baseline=live().copy();expectedSource=expectedCursor=ItemStack.EMPTY;changed=true;}
    }
}
