package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.mixin.InventoryScreenAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Polytone 6.8.6 replaces menu 0 on reload. Keep received state; never send an item action. */
@Pseudo
@Mixin(targets="net.mehvahdjukaar.polytone.common.reloader.PolytoneReloadManager",remap=false)
public abstract class PolytoneReloadMixin {
    @WrapMethod(method="applyWithLevel",require=0)
    private void preserveInventory(HolderLookup.Provider lookup,boolean firstLoad,Operation<Void> original){
        var mc=Minecraft.getInstance();var player=mc.player;
        var before=player==null?null:player.inventoryMenu;
        boolean supported=mc.isSameThread()&&before!=null&&before.getClass()==InventoryMenu.class&&before.containerId==0;
        var items=supported?before.getItems().stream().map(net.minecraft.world.item.ItemStack::copy).toList():null;
        var carried=supported?before.getCarried().copy():net.minecraft.world.item.ItemStack.EMPTY;
        int state=supported?before.getStateId():0;
        var screen=mc.gui.screen();boolean ownScreen=supported&&screen!=null&&screen.getClass()==InventoryScreen.class&&((InventoryScreen)screen).getMenu()==before;
        boolean held=ownScreen&&(mc.mouseHandler.isLeftPressed()||mc.mouseHandler.isMiddlePressed()||mc.mouseHandler.isRightPressed()||screen.isDragging()||((InventoryScreenAccess)screen).hudinfo$quickCrafting());
        original.call(lookup,firstLoad);
        if(!supported||mc.player!=player||player.inventoryMenu==before||player.inventoryMenu.getClass()!=InventoryMenu.class||player.inventoryMenu.containerId!=0||player.inventoryMenu.slots.size()!=items.size())return;
        // Same operation vanilla uses for a full received container update, with the prior received/predicted state.
        player.inventoryMenu.initializeContents(state,items,carried);
        if(ownScreen&&mc.gui.screen()==screen&&player.containerMenu==player.inventoryMenu){
            var replacement=new InventoryScreen(player);mc.gui.setScreen(replacement);
            // The old press belongs to the retired Screen; its release must not become an outside drop.
            if(held&&mc.gui.screen()==replacement)((InventoryScreenAccess)replacement).hudinfo$skipRelease(true);
        }
    }
}
