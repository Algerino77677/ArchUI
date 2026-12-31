package dev.hudinfo.inventory;

import dev.hudinfo.inventory.preview.*;
import java.util.*;
import net.minecraft.core.component.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;

/** Tick-owned, bounded, detached one-level projection. Contains no Slot/Menu or item-action capability. */
public final class PortableResources {
    public static final int MAX_SOURCES=45,MAX_PER_SOURCE=128,MAX_ENTRIES=2048,MAX_TOOLTIP_SOURCES=6;
    public enum Origin { DIRECT, CONTAINED, UNAVAILABLE }
    /** Slot plus exact item/component/count identity. Hash text is never used as the equality key. */
    public record ContainerIdentity(int inventorySlot,Item item,DataComponentPatch components,int count){}
    public record Source(ContainerIdentity identity,String itemId,String type,ItemStack icon,Component title,
                         PreviewSnapshot.Status status,int occupied,int capacity){public Origin origin(){return status==PreviewSnapshot.Status.AVAILABLE?Origin.CONTAINED:Origin.UNAVAILABLE;}}
    public record Part(Origin origin,Source source,int inventorySlot,int innerIndex,int count){}
    private record Key(Item item,DataComponentPatch components){}
    private record UniqueSource(int slot){}
    public record Entry(SlotViewModel row,long direct,long contained,List<Part> parts,List<Component> tooltip,List<Source> markers){
        public Entry {parts=List.copyOf(parts);tooltip=List.copyOf(tooltip);markers=List.copyOf(markers);}
        public boolean hasContained(){return contained>0;}
        public long from(Source source) {
            long amount=0;
            for(var part:parts) if(part.origin()==Origin.CONTAINED && part.source()==source) amount+=part.count();
            return amount;
        }
    }
    private static final class Group {
        final ItemStack stack;final ItemDescription description;final int slot;long direct,contained;final List<Part> parts=new ArrayList<>();
        Group(ItemStack s,ItemDescription d,int slot){stack=s.copy();description=d;this.slot=slot;}
    }
    private List<SlotViewModel> all=List.of(),directOnly=List.of();
    private Map<SlotViewModel,Entry> entries=new IdentityHashMap<>();
    private List<Source> sources=List.of();
    private long inputRevision=-1,resourceRevision=-1,revision,rebuilds,scans,lastNanos,totalNanos;
    private long directUnits,containedUnits;private int available,unavailable;private Component summary=Component.empty();
    public long revision(){return revision;}public long rebuilds(){return rebuilds;}public long scans(){return scans;}public long lastNanos(){return lastNanos;}public long totalNanos(){return totalNanos;}
    public long directUnits(){return directUnits;}public long containedUnits(){return containedUnits;}
    public int available(){return available;}public int unavailable(){return unavailable;}
    public List<Source> sources(){return sources;}public List<SlotViewModel> rows(boolean include){return include?all:directOnly;}
    public Entry entry(SlotViewModel row){return entries.get(row);}
    public void clear(){all=directOnly=List.of();sources=List.of();entries=new IdentityHashMap<>();inputRevision=resourceRevision=-1;directUnits=containedUnits=0;available=unavailable=0;revision++;}
    private static ItemDescription description(ItemStack stack,InventoryCategory.Catalog categories){
        if(stack.getComponentsPatch().size()>64)throw new IllegalArgumentException("component limit");
        for(var type:List.of(DataComponents.ENCHANTMENTS,DataComponents.STORED_ENCHANTMENTS))if(stack.has(type)&&stack.get(type).entrySet().size()>64)throw new IllegalArgumentException("enchantment limit");
        var value=ItemDescription.read(stack,categories);
        if(value.name().length()>PreviewReader.MAX_NAME || value.searchText().length()>PreviewReader.MAX_TEXT)throw new IllegalArgumentException("text limit");
        return value;
    }
    private static void add(Map<Object,Group> groups,Object key,ItemStack stack,ItemDescription description,int slot,Part part){
        var group=groups.computeIfAbsent(key,k->new Group(stack,description,slot));
        if(part.origin()==Origin.DIRECT)group.direct=Math.addExact(group.direct,part.count());else group.contained=Math.addExact(group.contained,part.count());
        group.parts.add(part);
    }
    public boolean update(InventoryData data,InventoryCategory.Catalog categories,PreviewReader reader,long resources){
        if(inputRevision==data.revision()&&resourceRevision==resources)return false;
        long started=System.nanoTime();var groups=new LinkedHashMap<Object,Group>();var nextSources=new ArrayList<Source>();long physical=0,nested=0;int readable=0,blocked=0,used=0;
        for(var row:data.rows()){
            var stack=row.stack();physical=Math.addExact(physical,row.count());
            ContainerPreviewAdapter.Content content=null;PreviewSnapshot.Status state=null;boolean safe=true;
            try{content=reader.content(stack);if(content!=null){state=content.status();safe=state!=PreviewSnapshot.Status.AVAILABLE||reader.safeStructure(stack);if(!safe)state=PreviewSnapshot.Status.INVALID;}}catch(RuntimeException ex){state=PreviewSnapshot.Status.INVALID;safe=false;}
            Source source=null;List<ContainerPreviewAdapter.SlotData> children=List.of();
            if(content!=null||state!=null){
                scans++;int capacity=-1;String kind="UNSUPPORTED";try{if(content!=null){capacity=content.capacity();kind=content.kind().name();if(capacity < -1)state=PreviewSnapshot.Status.INVALID;}}catch(RuntimeException ex){state=PreviewSnapshot.Status.INVALID;}
                try{
                    if(nextSources.size()>=MAX_SOURCES)state=PreviewSnapshot.Status.LIMIT;
                    if(state==PreviewSnapshot.Status.AVAILABLE){
                        int size=content.size();if(size<0||size>MAX_PER_SOURCE||capacity==27&&size>27)state=PreviewSnapshot.Status.LIMIT;
                        else{children=content.slots();if(children.size()>MAX_PER_SOURCE||used+children.size()>MAX_ENTRIES)state=PreviewSnapshot.Status.LIMIT;}
                    }
                    if(state==PreviewSnapshot.Status.AVAILABLE){var positions=new HashSet<Integer>();int checked=0;for(var child:children){if(++checked>MAX_PER_SOURCE||child==null||child.position()<0||capacity>=0&&child.position()>=capacity||!positions.add(child.position())||child.stack()==null)throw new IllegalArgumentException("invalid child index");var s=child.stack();if(s.isEmpty())continue;if(s.getCount()<=0||s.getCount()>s.getMaxStackSize())throw new IllegalArgumentException("invalid child count");description(s,categories);}}
                }catch(RuntimeException ex){state=PreviewSnapshot.Status.INVALID;}
                if(state!=PreviewSnapshot.Status.AVAILABLE)children=List.of();
                int occupied=state==PreviewSnapshot.Status.AVAILABLE?(int)children.stream().filter(c->!c.stack().isEmpty()).count():-1;used+=children.size();
                source=new Source(new ContainerIdentity(row.menuSlotId(),stack.getItem(),stack.getComponentsPatch(),stack.getCount()),row.registryId(),kind,PreviewReader.icon(stack),PreviewReader.title(stack),state,occupied,capacity);nextSources.add(source);
                if(state==PreviewSnapshot.Status.AVAILABLE)readable++;else blocked++;
            }
            // Rejected container payloads remain separate physical rows without hashing an unsafe component graph.
            Object directKey=source!=null&&source.status()!=PreviewSnapshot.Status.AVAILABLE?new UniqueSource(row.menuSlotId()):new Key(stack.getItem(),stack.getComponentsPatch());
            var desc=new ItemDescription(row.name(),row.registryId(),row.searchText(),row.categories(),row.typePriority(),row.count(),row.durability());
            add(groups,directKey,stack,desc,row.menuSlotId(),new Part(Origin.DIRECT,source,row.menuSlotId(),-1,row.count()));
            if(source!=null&&source.status()==PreviewSnapshot.Status.AVAILABLE)for(var child:children){var s=child.stack();if(s.isEmpty())continue;var d=description(s,categories);nested=Math.addExact(nested,s.getCount());add(groups,new Key(s.getItem(),s.getComponentsPatch()),s,d,row.menuSlotId(),new Part(Origin.CONTAINED,source,row.menuSlotId(),child.position(),s.getCount()));}
        }
        var next=new ArrayList<SlotViewModel>();var nextDirect=new ArrayList<SlotViewModel>();var index=new IdentityHashMap<SlotViewModel,Entry>();
        for(var group:groups.values()){
            var markers=new LinkedHashMap<Integer,Source>();for(var part:group.parts)if(part.origin()==Origin.CONTAINED)markers.putIfAbsent(part.inventorySlot(),part.source());
            var full=display(group,Math.addExact(group.direct,group.contained));var tooltip=tooltip(group,true);var entry=new Entry(full,group.direct,group.contained,group.parts,tooltip,List.copyOf(markers.values()));next.add(full);index.put(full,entry);
            if(group.direct>0){var direct=display(group,group.direct);nextDirect.add(direct);index.put(direct,new Entry(direct,group.direct,0,group.parts.stream().filter(p->p.origin()==Origin.DIRECT).toList(),tooltip(group,false),List.of()));}
        }
        all=List.copyOf(next);directOnly=List.copyOf(nextDirect);entries=index;sources=List.copyOf(nextSources);directUnits=physical;containedUnits=nested;available=readable;unavailable=blocked;inputRevision=data.revision();resourceRevision=resources;revision++;rebuilds++;lastNanos=System.nanoTime()-started;totalNanos+=lastNanos;return true;
    }
    private static SlotViewModel display(Group group,long count){int n=Math.toIntExact(count);var d=group.description;return new SlotViewModel(group.slot,group.stack.copyWithCount(n),d.name(),d.registryId(),d.searchText(),d.categories(),d.typePriority(),n,d.durability());}
    private static List<Component> tooltip(Group group,boolean include){
        var lines=new ArrayList<Component>();
        // Keep the original public native/mod tooltip pipeline, evaluated once on dirty rebuild, never in draw.
        boolean unsafe=group.parts.stream().anyMatch(p->p.source()!=null&&p.source().status()!=PreviewSnapshot.Status.AVAILABLE);
        if(!unsafe)try{for(var line:net.minecraft.client.gui.screens.Screen.getTooltipFromItem(net.minecraft.client.Minecraft.getInstance(),group.stack)){if(lines.size()>=8)break;if(line.getString().length()<=512)lines.add(line.copy());}}catch(RuntimeException ignored){}
        long visibleTotal=include?group.direct+group.contained:group.direct;
        if(lines.isEmpty())lines.add(Component.translatable("hudinfo.inventory.portable.item",group.description.name(),visibleTotal));
        else lines.set(0,lines.getFirst().copy().append(" ×"+visibleTotal));
        lines.add(Component.translatable("hudinfo.inventory.portable.direct",group.direct));
        if(include){lines.add(Component.translatable("hudinfo.inventory.portable.contained",group.contained));lines.add(Component.translatable("hudinfo.inventory.portable.total",group.direct+group.contained));}
        var shown=new LinkedHashMap<Integer,Source>();for(var p:group.parts)if(p.source()!=null&&(include||p.origin()==Origin.DIRECT))shown.putIfAbsent(p.inventorySlot(),p.source());
        int count=0;for(var source:shown.values()){if(count++>=MAX_TOOLTIP_SOURCES){lines.add(Component.translatable("hudinfo.inventory.portable.more",shown.size()-MAX_TOOLTIP_SOURCES));break;}
            long amount=0;
            for(var part:group.parts) if(part.origin()==Origin.CONTAINED && part.source()==source) amount+=part.count();
            var label=Component.translatable("hudinfo.inventory.portable.source",source.title(),slotLabel(source.identity().inventorySlot()));
            if(include && amount>0)label.append(" ×"+amount);
            lines.add(label);
            if(source.status()!=PreviewSnapshot.Status.AVAILABLE)lines.add(Component.translatable("hudinfo.inventory.portable.unavailable"));else if(source.occupied()==0)lines.add(Component.translatable("hudinfo.inventory.portable.empty"));}
        lines.add(Component.translatable("hudinfo.inventory.portable.readonly"));return List.copyOf(lines);
    }
    public static Component slotLabel(int id){return id>=9&&id<=35?Component.translatable("hudinfo.inventory.portable.slot",id-8):id>=36&&id<=44?Component.translatable("hudinfo.inventory.portable.hotbar",id-35):id==45?Component.translatable("hudinfo.slot.offhand"):Component.translatable("hudinfo.inventory.portable.other_slot",id);}
    /** The filtered projection owns totals, never the clickable inventory slots. */
    public record View(InventoryFilter.Results results,Component summary,List<Component> details,
                       Set<Integer> matchingSlots,Map<Integer,Entry> origins) {}
    public View filter(boolean include,String category,String query,dev.hudinfo.config.InventoryOptions options,
                       dev.hudinfo.config.InventoryOptions.Sort sort) {
        var results=InventoryFilter.apply(rows(include),category,query,options,sort);
        long direct=0,inside=0;
        var slots=new HashSet<Integer>();
        var origins=new HashMap<Integer,Entry>();
        boolean filtering=InventoryFilter.active(category,query,options.categories(),options.search());
        for(var row:results.rows()){
            var entry=entries.get(row);
            direct+=entry.direct();inside+=entry.contained();
            for(var part:entry.parts()){
                slots.add(part.inventorySlot());
                if(part.origin()==Origin.DIRECT || filtering)origins.putIfAbsent(part.inventorySlot(),entry);
            }
        }
        var summary=Component.translatable("hudinfo.inventory.resource_summary_compact",results.rows().size(),results.itemCount());
        var details=List.<Component>of(Component.translatable("hudinfo.inventory.portable.direct",direct),
            Component.translatable("hudinfo.inventory.portable.contained",inside),
            Component.translatable("hudinfo.inventory.portable.total",results.itemCount()),
            Component.translatable("hudinfo.inventory.portable.sources",available,unavailable),
            Component.translatable("hudinfo.inventory.portable.matches",results.rows().size(),rows(include).size()),
            Component.translatable("hudinfo.inventory.portable.readonly"));
        return new View(results,summary,details,Set.copyOf(slots),Map.copyOf(origins));
    }
}
