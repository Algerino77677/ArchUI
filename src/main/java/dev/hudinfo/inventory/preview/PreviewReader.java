package dev.hudinfo.inventory.preview;

import dev.hudinfo.equipment.Durability;

import dev.hudinfo.config.ContainerPreviewOptions;
import java.util.*;
import net.minecraft.core.component.*;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.*;

/** Tick-only reader: structural preflight precedes Minecraft's lazy/recursive bundle weight. */
public final class PreviewReader {
    public static final int MAX_NODES=256,MAX_STRUCTURE_DEPTH=8,MAX_TEXT=8192,MAX_NAME=160;
    private final List<ContainerPreviewAdapter> adapters=new ArrayList<>(List.of(new StandardContainerAdapter()));
    private long reads;
    private final dev.hudinfo.inventory.InventoryCategory.Catalog browserCategories=dev.hudinfo.inventory.InventoryCategory.builtins();
    public long reads(){return reads;}
    public boolean safeStructure(ItemStack stack){try{return preflight(stack)==PreviewSnapshot.Status.AVAILABLE;}catch(RuntimeException ex){return false;}}
    public void register(ContainerPreviewAdapter adapter){if(adapters.size()>=32)throw new IllegalStateException("Preview adapter limit");adapters.addFirst(Objects.requireNonNull(adapter));}
    public ContainerPreviewAdapter.Content content(ItemStack stack){if(stack.isEmpty())return null;for(var a:adapters)if(a.supports(stack))return a.open(stack);return null;}
    public boolean supports(ItemStack stack,ContainerPreviewOptions options){try{if(stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY,net.minecraft.world.item.component.TooltipDisplay.DEFAULT).hideTooltip())return false;var c=content(stack);return c!=null && allowed(c.kind(),options);}catch(RuntimeException ex){return false;}}
    private boolean allowed(PreviewSnapshot.Kind kind,ContainerPreviewOptions o){return switch(kind){case SHULKER->o.shulker();case BUNDLE->o.bundle();default->o.other();};}
    private record Walk(ItemStack stack,int depth,List<Object> ancestors) {}
    private PreviewSnapshot.Status preflight(ItemStack root){
        var work=new ArrayDeque<Walk>();work.add(new Walk(root,0,List.of()));int nodes=0;
        while(!work.isEmpty()){
            var w=work.removeLast();if(++nodes>MAX_NODES || w.depth>MAX_STRUCTURE_DEPTH)return PreviewSnapshot.Status.LIMIT;
            var c=content(w.stack);if(c==null || c.identity()==null)continue;
            if(c.size()<0 || c.size()>MAX_NODES)return PreviewSnapshot.Status.LIMIT;
            if(c.kind()==PreviewSnapshot.Kind.SHULKER && c.size()>27)return PreviewSnapshot.Status.INVALID;
            if(w.ancestors.stream().anyMatch(a->a==c.identity()))return PreviewSnapshot.Status.INVALID;
            var path=new ArrayList<>(w.ancestors);path.add(c.identity());int count=0;
            for(var child:c.children()){
                if(++count>MAX_NODES || nodes+work.size()>=MAX_NODES)return PreviewSnapshot.Status.LIMIT;
                if(child==null || child.count()<=0 || child.getMaxStackSize()<=0 || child.count()>child.getMaxStackSize())return PreviewSnapshot.Status.INVALID;
                // Constructor is a detached view of immutable template data; create() would validate recursively.
                work.add(new Walk(new ItemStack(child.item(),child.count(),child.components()),w.depth+1,List.copyOf(path)));
            }
        }
        return PreviewSnapshot.Status.AVAILABLE;
    }
    private static final class Budget {int nodes=MAX_NODES,text=MAX_TEXT;}
    public PreviewSnapshot read(ItemStack stack,ContainerPreviewOptions options){
        return read(stack,options,false);
    }
    public PreviewSnapshot read(ItemStack stack,ContainerPreviewOptions options,boolean browser){
        reads++;
        var contents=content(stack);
        if(contents==null || !allowed(contents.kind(),options))return null;
        try {
            // A hidden or unresolved root has no visible payload to validate.
            var availability=contents.status();
            if(availability!=PreviewSnapshot.Status.AVAILABLE)return empty(contents,stack,availability);
            var status=preflight(stack);
            if(status!=PreviewSnapshot.Status.AVAILABLE)return empty(contents,stack,status);
            return read(stack,contents,options,0,new Budget(),browser);
        } catch(RuntimeException ex) {
            return empty(contents,stack,PreviewSnapshot.Status.INVALID);
        }
    }
    /** Detached native menu receipt uses the same bounded reader as item previews. */
    public PreviewSnapshot readMenu(Component title,int capacity,List<ContainerPreviewAdapter.SlotData> input,ContainerPreviewOptions options){
        if(capacity<0||capacity>MAX_NODES||input.size()>MAX_NODES)return null;
        var slots=List.copyOf(input);
        if(slots.stream().anyMatch(e->e.position()<0||e.position()>=capacity||!safeStructure(e.stack())))return null;
        var c=new ContainerPreviewAdapter.Content(){
            public PreviewSnapshot.Kind kind(){return PreviewSnapshot.Kind.STANDARD;}
            public Object identity(){return slots;}
            public int size(){return slots.size();}
            public int capacity(){return capacity;}
            public Iterable<ItemStackTemplate> children(){return slots.stream().filter(e->!e.stack().isEmpty()).map(e->ItemStackTemplate.fromNonEmptyStack(e.stack())).toList();}
            public List<ContainerPreviewAdapter.SlotData> slots(){return slots;}
        };
        reads++;return read(title,c,options,0,new Budget(),false);
    }
    private PreviewSnapshot empty(ContainerPreviewAdapter.Content c,ItemStack s,PreviewSnapshot.Status status){return empty(c,title(s),status);}
    private PreviewSnapshot empty(ContainerPreviewAdapter.Content c,Component title,PreviewSnapshot.Status status){return new PreviewSnapshot(c.kind(),status,title,c.color(),c.capacity(),0,0,null,List.of(),false);}
    private PreviewSnapshot read(ItemStack s,ContainerPreviewAdapter.Content c,ContainerPreviewOptions o,int depth,Budget budget,boolean browser){
        return read(title(s),c,o,depth,budget,browser);
    }
    private PreviewSnapshot read(Component s,ContainerPreviewAdapter.Content c,ContainerPreviewOptions o,int depth,Budget budget,boolean browser){
        if(c.status()!=PreviewSnapshot.Status.AVAILABLE)return empty(c,s,c.status());
        if(depth>o.nestedDepth())return empty(c,s,PreviewSnapshot.Status.DEPTH_LIMIT);
        if(--budget.nodes<0)return empty(c,s,PreviewSnapshot.Status.LIMIT);
        var title=s;budget.text-=title.getString().length();if(budget.text<0)return empty(c,s,PreviewSnapshot.Status.LIMIT);
        var raw=c.slots();if(raw.size()>MAX_NODES)return empty(c,s,PreviewSnapshot.Status.LIMIT);
        int expected=0;for(var ignored:c.children())expected++;
        if(raw.stream().filter(e->!e.stack().isEmpty()).count()!=expected)return empty(c,s,PreviewSnapshot.Status.INVALID);
        var entries=new ArrayList<PreviewSnapshot.Entry>();var positions=new HashSet<Integer>();long total=0;int occupied=0;boolean complete=true;
        for(var entry:raw){
            if(entry.position()<0 || !positions.add(entry.position()))return empty(c,s,PreviewSnapshot.Status.INVALID);
            var item=entry.stack();if(item.isEmpty())continue;
            occupied++;total+=item.getCount();
            if(--budget.nodes<0){complete=false;continue;}
            var name=title(item);budget.text-=name.getString().length();if(budget.text<0){complete=false;continue;}
            var child=content(item);var nested=child!=null && allowed(child.kind(),o)?read(item,child,o,depth+1,budget,browser):null;
            var visual=icon(item);var details=new ArrayList<Component>();dev.hudinfo.inventory.ItemDescription description=null;
            if(browser){
                visual.set(DataComponents.CUSTOM_NAME,name);visual.remove(DataComponents.ATTRIBUTE_MODIFIERS);visual.remove(DataComponents.ENCHANTMENTS);visual.remove(DataComponents.STORED_ENCHANTMENTS);
                var durability = Durability.read(visual);
                if (durability != null) details.add(Component.literal((int) durability.remaining() + " / " + durability.maximum()));
                var words=new StringBuilder(name.getString());int enchantments=0;
                var display=item.getOrDefault(DataComponents.TOOLTIP_DISPLAY,net.minecraft.world.item.component.TooltipDisplay.DEFAULT);
                for(var type:List.of(DataComponents.ENCHANTMENTS,DataComponents.STORED_ENCHANTMENTS))if(display.shows(type))for(var enchant:item.getOrDefault(type,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).entrySet()){
                    if(++enchantments>16)break;
                    var full=net.minecraft.world.item.enchantment.Enchantment.getFullname(enchant.getKey(),enchant.getIntValue()).getString();full=full.substring(0,Math.min(MAX_NAME,full.length()));
                    if(budget.text<full.length())break;budget.text-=full.length();details.add(Component.literal(full));words.append(' ').append(full);
                }
                var base=dev.hudinfo.inventory.ItemDescription.read(visual,browserCategories,durability);
                var categories=new HashSet<>(base.categories());if(child!=null)categories.add("containers");
                description=new dev.hudinfo.inventory.ItemDescription(name.getString(),base.registryId(),dev.hudinfo.inventory.InventorySearch.normalize(base.searchText()+" "+words),categories,base.typePriority(),item.getCount(),base.durability());
            }
            entries.add(new PreviewSnapshot.Entry(entry.position(),visual,name,item.getCount(),nested,description,details));
        }
        Double weight=c.weight();if(weight!=null && (!Double.isFinite(weight) || weight<0))weight=null;
        return new PreviewSnapshot(c.kind(),PreviewSnapshot.Status.AVAILABLE,title,c.color(),c.capacity(),occupied,total,weight,entries,complete);
    }
    public static Component title(ItemStack stack){
        var out=new StringBuilder();stack.getHoverName().visit(text->{int room=MAX_NAME-out.length();if(room>0)out.append(text,0,Math.min(room,text.length()));return out.length()>=MAX_NAME?Optional.of(Boolean.TRUE):Optional.empty();});return Component.literal(out.toString());
    }
    private static <T> void copy(ItemStack from,ItemStack to,DataComponentType<T> key){T value=from.get(key);if(value!=null)to.set(key,value);}
    /** Keep native visual components, never retain nested contents, arbitrary NBT, lore or tooltip data. */
    public static ItemStack icon(ItemStack from){
        var to=new ItemStack(from.getItem(),from.getCount());to.remove(DataComponents.CONTAINER);to.remove(DataComponents.BUNDLE_CONTENTS);to.remove(DataComponents.CONTAINER_LOOT);
        copy(from,to,DataComponents.DAMAGE);copy(from,to,DataComponents.MAX_DAMAGE);copy(from,to,DataComponents.DYED_COLOR);copy(from,to,DataComponents.TRIM);copy(from,to,DataComponents.BASE_COLOR);
        var model=from.get(DataComponents.ITEM_MODEL);if(model!=null && model.toString().length()<=256)to.set(DataComponents.ITEM_MODEL,model);
        var custom=from.get(DataComponents.CUSTOM_MODEL_DATA);if(custom!=null && custom.floats().size()<=32 && custom.flags().size()<=32 && custom.colors().size()<=32 && custom.strings().size()<=32 && custom.strings().stream().allMatch(s->s.length()<=64))to.set(DataComponents.CUSTOM_MODEL_DATA,custom);
        var potion=from.get(DataComponents.POTION_CONTENTS);if(potion!=null && potion.customEffects().size()<=32)copy(from,to,DataComponents.POTION_CONTENTS);
        var banner=from.get(DataComponents.BANNER_PATTERNS);if(banner!=null && banner.layers().size()<=32)to.set(DataComponents.BANNER_PATTERNS,banner);
        var rarity = dev.hudinfo.inventory.ItemDescription.visibleRarity(from);
        if (rarity != null) to.set(DataComponents.RARITY, rarity);
        else to.set(DataComponents.TOOLTIP_DISPLAY,
            net.minecraft.world.item.component.TooltipDisplay.DEFAULT.withHidden(DataComponents.RARITY, true));
        to.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,from.hasFoil());return to;
    }
}
