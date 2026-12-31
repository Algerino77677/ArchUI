package dev.hudinfo.inventory.preview;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** Standard components, not an item-ID database; size() is never treated as generic capacity. */
public final class StandardContainerAdapter implements ContainerPreviewAdapter {
    private static boolean shulker(ItemStack stack){return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock;}
    @Override public boolean supports(ItemStack s){return shulker(s) || s.getItem() instanceof BundleItem || s.has(DataComponents.CONTAINER) || s.has(DataComponents.BUNDLE_CONTENTS) || s.has(DataComponents.CONTAINER_LOOT);}
    @Override public Content open(ItemStack s){
        boolean box=shulker(s),bag=s.getItem() instanceof BundleItem || !box && s.has(DataComponents.BUNDLE_CONTENTS);
        var kind=box?PreviewSnapshot.Kind.SHULKER:bag?PreviewSnapshot.Kind.BUNDLE:PreviewSnapshot.Kind.STANDARD;
        var component=bag?DataComponents.BUNDLE_CONTENTS:DataComponents.CONTAINER;
        var display=s.getOrDefault(DataComponents.TOOLTIP_DISPLAY,TooltipDisplay.DEFAULT);
        PreviewSnapshot.Status status=display.hideTooltip() || !display.shows(component)?PreviewSnapshot.Status.HIDDEN:s.has(DataComponents.CONTAINER_LOOT) || !s.has(component)?PreviewSnapshot.Status.UNAVAILABLE:PreviewSnapshot.Status.AVAILABLE;
        var container=s.get(DataComponents.CONTAINER);var bundle=s.get(DataComponents.BUNDLE_CONTENTS);
        int color=box?((ShulkerBoxBlock)((BlockItem)s.getItem()).getBlock()).getColor()==null?0x986DAB:((ShulkerBoxBlock)((BlockItem)s.getItem()).getBlock()).getColor().getTextureDiffuseColor()&0xFFFFFF:-1;
        return new Content(){
            public PreviewSnapshot.Kind kind(){return kind;}
            public Object identity(){return bag?bundle:container;}
            public int size(){return identity()==null?0:bag?bundle.size():container.size();}
            public Iterable<ItemStackTemplate> children(){return identity()==null?List.of():bag?bundle.items():container.nonEmptyItems();}
            public PreviewSnapshot.Status status(){return status;}
            public int capacity(){return box?ShulkerBoxBlockEntity.CONTAINER_SIZE:-1;}
            public int color(){return color;}
            public Double weight(){return bag?bundle.weight().result().map(f->f.doubleValue()).orElse(null):null;}
            public List<SlotData> slots(){
                var result=new ArrayList<SlotData>();
                if(bag){for(int i=0;i<bundle.size();i++){var t=bundle.items().get(i);result.add(new SlotData(i,new ItemStack(t.item(),t.count(),t.components())));}}
                else {int i=0;var it=container.itemCopies().iterator();while(it.hasNext())result.add(new SlotData(i++,it.next()));}
                return result;
            }
        };
    }
}
