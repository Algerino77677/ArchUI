package dev.hudinfo.inventory.interaction;

import java.util.*;
import net.minecraft.client.Minecraft;
import dev.hudinfo.mixin.BundleSelectionAccess;
import net.minecraft.client.gui.BundleMouseActions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;

/** Uses the vanilla indexed selection and menu click paths; never writes live components. */
public final class BundleActionAdapter implements ContainerActionAdapter {
    private final dev.hudinfo.inventory.preview.PreviewReader reader=new dev.hudinfo.inventory.preview.PreviewReader();
    public Set<Action> capabilities(ItemStack source,ItemStack cursor){
        var result=EnumSet.of(Action.READ);
        if(source.isEmpty() || source.getCount()!=1 || source.getItem().getClass()!=BundleItem.class || !source.is(ItemTags.BUNDLES))return result;
        var contents=source.get(DataComponents.BUNDLE_CONTENTS);if(contents==null || !reader.safeStructure(source) || !reader.safeStructure(cursor))return result;
        var weight=contents.weight().result();if(weight.isEmpty()||weight.get().doubleValue()<0||weight.get().doubleValue()>1)return result;
        if(cursor.isEmpty()){
            if(BundleItem.getNumberOfItemsToShow(source)>0){result.add(Action.SELECT);result.add(Action.EXTRACT);}
        }else if(contents.asMutable().tryInsert(cursor.copy())>0)result.add(Action.INSERT);
        return result;
    }
    public boolean execute(Action action,int selection,int slot,ItemStack source){
        var mc=Minecraft.getInstance();if(mc.player==null || mc.gameMode==null || mc.getConnection()==null || !capabilities(source,mc.player.containerMenu.getCarried()).contains(action))return false;
        if(action==Action.SELECT)return select(selection,slot,source);
        if(action!=Action.INSERT && action!=Action.EXTRACT)return false;
        if(action==Action.EXTRACT && selection>=BundleItem.getNumberOfItemsToShow(source))return false;
        // Bundle selection is not serialized in its item component. A full contents packet can reset
        // the client's selection while the server retains it. Reconcile through native controls in
        // ordered packets before the single menu click, without writing live components ourselves.
        new BundleMouseActions(mc).unselectedBundleItem(source,slot);
        if(action==Action.EXTRACT&&selection>=0&&!select(selection,slot,source))return false;
        mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId,slot,action==Action.INSERT?0:1,ContainerInput.PICKUP,mc.player);
        return true;
    }
    private boolean select(int selection,int slot,ItemStack source){
        int n=BundleItem.getNumberOfItemsToShow(source),current=BundleItem.getSelectedItemIndex(source);
        if(selection<0||selection>=n||selection==current)return false;
        // 26.3 reduces wheel deltas to their sign. Simulating a large delta cannot
        // reach an interior cell. Dispatch one native selection by original position.
        var nativeAction = (BundleSelectionAccess)new BundleMouseActions(Minecraft.getInstance());
        nativeAction.hudinfo$selectBundleEntry(source,slot,selection);
        return BundleItem.getSelectedItemIndex(source)==selection;
    }
}
