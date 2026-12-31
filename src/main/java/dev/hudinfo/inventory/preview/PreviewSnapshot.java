package dev.hudinfo.inventory.preview;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Bounded detached presentation data. No menu, screen, packet or item-operation capability. */
public record PreviewSnapshot(Kind kind,Status status,Component title,int color,int capacity,int occupied,long total,
        Double weight,List<Entry> entries,boolean complete) {
    public enum Kind { SHULKER, BUNDLE, STANDARD, CUSTOM }
    public enum Status { AVAILABLE, UNAVAILABLE, HIDDEN, LIMIT, INVALID, DEPTH_LIMIT }
    public record Entry(int position,ItemStack icon,Component name,int count,PreviewSnapshot nested,dev.hudinfo.inventory.ItemDescription description,List<Component> details) {
        public Entry {details=List.copyOf(details);}
        public Entry(int position,ItemStack icon,Component name,int count,PreviewSnapshot nested){this(position,icon,name,count,nested,null,List.of());}
    }
    public PreviewSnapshot {entries=List.copyOf(entries);}
    public boolean known(){return status==Status.AVAILABLE;}
    public PreviewSnapshot at(List<Integer> path){var node=this;for(int id:path){var entry=node.entries.stream().filter(e->e.position==id).findFirst().orElse(null);if(entry==null || entry.nested==null)return null;node=entry.nested;}return node;}
}
