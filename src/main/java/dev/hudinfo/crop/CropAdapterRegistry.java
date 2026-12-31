package dev.hudinfo.crop;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Explicit block ownership. Higher priority wins; equal-priority overlap is rejected atomically. */
public final class CropAdapterRegistry {
    private record Entry(int priority,CropGrowthAdapter adapter) {}
    private final Set<Identifier> ids=new HashSet<>();
    private final Map<Block,List<Entry>> entries=new IdentityHashMap<>();
    private final Map<Block,CropGrowthAdapter> resolved=new IdentityHashMap<>();
    public synchronized void register(Identifier id,int priority,Collection<Block> blocks,CropGrowthAdapter adapter){
        Objects.requireNonNull(id);Objects.requireNonNull(adapter);
        var selected=Set.copyOf(blocks);
        if(selected.isEmpty() || ids.contains(id))throw new IllegalArgumentException("Empty or duplicate crop adapter: "+id);
        for(var block:selected)if(entries.getOrDefault(block,List.of()).stream().anyMatch(e->e.priority()==priority))
            throw new IllegalArgumentException("Equal-priority crop adapter conflict: "+id);
        ids.add(id);
        for(var block:selected){var list=entries.computeIfAbsent(block,key->new ArrayList<>());list.add(new Entry(priority,adapter));
            resolved.put(block,list.stream().max(Comparator.comparingInt(Entry::priority)).orElseThrow().adapter());}
    }
    public synchronized CropGrowthAdapter resolve(Block block){return resolved.get(block);}
    public synchronized int size(){return ids.size();}
    public static CropAdapterRegistry global(){return Builtins.INSTANCE;}
    private static final class Builtins {
        private static final CropAdapterRegistry INSTANCE=create();
        private static CropAdapterRegistry create(){
            var r=new CropAdapterRegistry();
            r.register(Identifier.fromNamespaceAndPath("hudinfo","farmland"),0,List.of(Blocks.WHEAT,Blocks.CARROTS,Blocks.POTATOES),CropGrowthAdapter.Native.FARMLAND);
            r.register(Identifier.fromNamespaceAndPath("hudinfo","beetroot"),0,List.of(Blocks.BEETROOTS),CropGrowthAdapter.Native.BEETROOT);
            r.register(Identifier.fromNamespaceAndPath("hudinfo","wart"),0,List.of(Blocks.NETHER_WART),CropGrowthAdapter.Native.WART);
            r.register(Identifier.fromNamespaceAndPath("hudinfo","cocoa"),0,List.of(Blocks.COCOA),CropGrowthAdapter.Native.COCOA);
            r.register(Identifier.fromNamespaceAndPath("hudinfo","berry"),0,List.of(Blocks.SWEET_BERRY_BUSH),CropGrowthAdapter.Native.BERRY);
            ExpandedCropAdapters.register(r);return r;
        }
    }
}
