package dev.hudinfo.inventory.preview;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.recipe.RecipeViewer;
import dev.hudinfo.config.*;
import dev.hudinfo.interaction.ContainerKnowledge;
import dev.hudinfo.interaction.ContainerKnowledge.*;
import dev.hudinfo.theme.*;
import java.util.*;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import com.mojang.blaze3d.platform.InputConstants;

/** A mode of ContainerBrowser over F2.3 receipts. This class owns no inventory/source cache. */
public final class KnownStorageBrowser extends Screen {
    public enum Filter { ALL,LIVE,LAST_KNOWN,AVAILABLE,UNAVAILABLE }
    public enum Sort { RECENT,TYPE,NAME,CAPACITY,ITEMS }
    public record Key(Identity identity,long serial) {
        static Key of(Snapshot s){return new Key(s.identity(),s.identity()==null?s.serial():0);}
    }
    public record Resource(ItemStack stack,String terms,Set<String> categories,ItemStackTemplate key,int sourceSlot) {}
    public record Indexed(View view,String name,List<PreviewSnapshot.Entry> items,List<String> terms,ItemStack sourceIcon,List<Resource> resources) {}
    private final WeakReference<Screen> parent;
    // Retain the active editor transaction until Back; native menu/world source identities stay weak.
    private Screen editorParent;
    private final HudConfig draft;
    private final boolean demo;
    boolean exampleOnly(){return demo;}
    private final List<View> examples;
    private List<Indexed> index=List.of(),shown=List.of();
    private long indexedRevision=Long.MIN_VALUE,indexedResources=-1,builds;
    private String indexedLanguage="",query="",type="all",itemType="all";
    private Filter filter=Filter.ALL;private Sort sort=Sort.RECENT;
    public enum Scope{ALL,SELECTED,ONE}
    private Scope scope=Scope.ONE;private final Set<Key> checked=new LinkedHashSet<>();private ItemStackTemplate expanded;private int sourceOffset;
    private Map<ItemStackTemplate,KnownStorageResources.Row> aggregates=Map.of();
    public Scope scope(){return scope;}public Set<Key> checked(){return Set.copyOf(checked);}public List<KnownStorageResources.Row> aggregateRows(){return resources.stream().map(r->aggregates.get(r.key())).filter(Objects::nonNull).toList();}
    public void scope(Scope value){scope=value;previewScroll=0;refreshResources();if(width>0)rebuild();}
    private Key selected;private int offset,previewScroll;private boolean detail;
    public record ViewState(String query,String type,String itemType,Filter filter,Sort sort,Key selected,ItemStackTemplate resource,int offset,int resourceOffset,boolean detail,Scope scope,Set<Key> checked,ItemStackTemplate expanded,int sourceOffset,ItemStackTemplate exact) {
        public ViewState(String q,String t,String it,Filter f,Sort s,Key k,ItemStackTemplate r,int o,int ro,boolean d,Scope mode,Set<Key> checked,ItemStackTemplate expanded,int from){
            this(q,t,it,f,s,k,r,o,ro,d,mode,checked,expanded,from,null);
        }
      public ViewState{checked=Set.copyOf(checked);}
      public ViewState(String q,String t,String it,Filter f,Sort s,Key k,ItemStackTemplate r,int o,int ro,boolean d){this(q,t,it,f,s,k,r,o,ro,d,Scope.ONE,Set.of(),null,0);}
    }
    private ViewState closedView;public ViewState viewState(){return closedView!=null?closedView:new ViewState(query,type,itemType,filter,sort,selected,resourceSelection,offset,previewScroll,detail,scope,checked,expanded,sourceOffset,exact);}
    public void restore(ViewState state){if(state==null)return;query=state.query();type=state.type();itemType=state.itemType();filter=state.filter();sort=state.sort();selected=state.selected();resourceSelection=state.resource();offset=state.offset();previewScroll=state.resourceOffset();detail=state.detail();scope=state.scope();checked.clear();checked.addAll(state.checked());retainKnownSources();expanded=state.expanded();sourceOffset=state.sourceOffset();exact=state.exact();apply();if(width>0)rebuild();}
    private int availabilityTicks;private String nearbyReason="unlinked";
    public String nearbyReason(){return nearbyReason;}
    private dev.hudinfo.nearby.NearbyStations.Target nearbyTarget(){if(scope!=Scope.ONE){nearbyReason="unlinked";return null;}var snap=snapshot();var mc=Minecraft.getInstance();if(demo||snap==null||snap.identity()==null){nearbyReason="unlinked";return null;}if(mc.level==null||!mc.level.dimension().identifier().equals(snap.identity().dimension())){nearbyReason="different_world";return null;}var pos=BlockPos.of(snap.identity().position());if(!ContainerKnowledge.chunkReceived(pos)){nearbyReason="unloaded";return null;}
        // A remembered location can now refer to a different block or chest pair.
        if(!snap.identity().equals(ContainerKnowledge.identity(pos))){nearbyReason="unlinked";return null;}
        var host=parent.get();if(!(host instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> nativeHost)||mc.gui.screen()!=host){nearbyReason="native_context";return null;}var unsafe=dev.hudinfo.nearby.NearbyStations.unsafe(nativeHost);if(unsafe!=null){nearbyReason="blocked";return null;}var target=dev.hudinfo.nearby.NearbyStations.resolve(pos);nearbyReason=target==null?"out_of_reach":"available";return target;}
    private void updateNearby(){var control=controls.get("openNearby");if(control==null)return;control.active=nearbyTarget()!=null;control.setTooltip(Tooltip.create(text("access."+nearbyReason)));}
    private long resourceUnits;private List<Resource> resources=List.of();private ItemStackTemplate resourceSelection;private boolean resourceFocus;private int resourceColumns=1,resourceVisibleRows=1;private long resourceBuilds,resourceFilters,gridBuilds;
    public List<Resource> resourceEntries(){return resources;}public int resourceOffset(){return previewScroll;}public ItemStackTemplate resourceSelection(){return resourceSelection;}public long resourceBuilds(){return resourceBuilds;}public long resourceFilters(){return resourceFilters;}public long gridBuilds(){return gridBuilds;}
    private ItemStack recipeTarget=ItemStack.EMPTY,pendingRecipe=ItemStack.EMPTY;private int recipeAction,recipeButtons;private Button recipesButton,usesButton;private ItemStackTemplate exact;private final IdentityHashMap<PreviewSnapshot.Entry,ItemStackTemplate> templates=new IdentityHashMap<>();private final IdentityHashMap<PreviewSnapshot.Entry,ItemStack> receivedViews=new IdentityHashMap<>();private final IdentityHashMap<PreviewSnapshot.Entry,Set<String>> kinds=new IdentityHashMap<>();private final Map<Key,Long> matchCounts=new HashMap<>();
    private EditBox search;private PreviewCard card;private Snapshot cardSource;private KnownStorageOptions cardPolicy;
    private int listX,listY,listW,listH,previewX,previewY,previewW,previewH,rowHeight;
    private final Map<String,AbstractWidget> controls=new LinkedHashMap<>();
    private long layoutResources=-1;private String layoutLanguage="";
    private KnownStorageOptions options,layoutPolicy;private ThemeStyle style,layoutStyle;
    private boolean closed,rowsDirty,focusedPreview,diagnostics;
    private boolean filtersOpen,confirmForget,forgetFailed,dragScroll;private int frameX,frameY,frameW,frameH,bodyY,bodyH,searchWellWidth;private final Map<Integer,PreviewLayout.Rect> gridCells=new LinkedHashMap<>();
    private ContainerPreviewOptions cardPreviewPolicy;private ThemeStyle cardStylePolicy;
    public boolean diagnostics(){return diagnostics;}
    public void focus(boolean value){if(focusedPreview==value)return;focusedPreview=value;detail=value;rebuild();}
    public KnownStorageBrowser(Screen parent,HudConfig draft,boolean demo){super(text("title"));this.parent=new WeakReference<>(parent);this.editorParent=parent instanceof dev.hudinfo.ui.ConfigScreen?parent:null;this.draft=draft;this.demo=demo;this.examples=demo?examples():List.of();}
    public static Component text(String k,Object...args){return Component.translatable("hudinfo.storage."+k,args);}
    private HudConfig config(){return draft!=null?draft:HudInfoClient.instance().hudPreview().effective(HudInfoClient.instance().configs()).config();}
    private void policy(){var cfg=config();var m=cfg.modules.get("inventory_ui");style=HudInfoClient.instance().themes().resolve(cfg,m==null?new HudConfig.Module():m);options=KnownStorageOptions.read(m==null?null:m.settings,style);}
    public boolean allowed(){policy();return config().enabled&&options.enabled();}
    public boolean closed(){return closed;}
    public List<Indexed> entries(){sync();return shown;}
    public long indexBuilds(){return builds;}
    public String query(){return query;}
    public void query(String value){if(query.equals(value))return;query=value;resourceFocus=false;offset=0;apply();if(width>0)rebuild();}
    public void filter(Filter value){filter=value;offset=0;apply();}
    public void sort(Sort value){sort=value;apply();}
    public void type(String value){type=value;offset=0;apply();}
    public void itemType(String value){itemType=value;offset=0;apply();}
    public void exact(ItemStack value){exact=value.isEmpty()?null:KnownStorageResources.key(ItemStackTemplate.fromNonEmptyStack(value));offset=0;apply();}
    public void exact(Snapshot source,int position){exact=source.items().stream().filter(e->e.slot()==position).map(Entry::stack).map(KnownStorageResources::key).findFirst().orElse(null);offset=0;apply();}
    public Key selected(){return selected;}
    public void select(Key key){if(scope==Scope.SELECTED){if(!checked.add(key))checked.remove(key);}else{selected=key;scope=Scope.ONE;}detail=true;filtersOpen=false;previewScroll=0;resourceSelection=null;cardSource=null;refreshResources();if(width>0)rebuild();}
    public Snapshot snapshot(){sync();return shown.stream().map(i->i.view().snapshot()).filter(s->Key.of(s).equals(selected)).findFirst().orElse(null);}
    private void sync(){policy();var views=demo?examples:ContainerKnowledge.known();long revision=demo?0:ContainerKnowledge.revision();long resources=HudInfoClient.instance().themes().resourceRevision();String language=Minecraft.getInstance().options.languageCode;
        boolean statuses=views.size()!=index.size();if(!statuses)for(int i=0;i<views.size();i++)if(views.get(i).snapshot()!=index.get(i).view().snapshot()||views.get(i).availability()!=index.get(i).view().availability()){statuses=true;break;}
        if(revision==indexedRevision&&resources==indexedResources&&language.equals(indexedLanguage)&&!statuses)return;
        templates.clear();receivedViews.clear();kinds.clear();resourceCounts.clear();var result=new ArrayList<Indexed>();
        for(var v:views){var snap=v.snapshot();var materials=snap.resourceItems();var raw=materials.stream().map(e->new ItemStack(e.stack().item(),e.stack().count(),e.stack().components())).toList();var groups=dev.hudinfo.inventory.InventoryFilter.resourceStacks(raw);var models=new ArrayList<Resource>();
            for(var stack:groups){int slot=materials.stream().filter(e->e.stack().item().value()==stack.getItem()&&e.stack().components().equals(stack.getComponentsPatch())).findFirst().orElseThrow().slot();models.add(new Resource(stack,dev.hudinfo.inventory.InventorySearch.normalize(stack.getHoverName().getString()+" "+BuiltInRegistries.ITEM.getKey(stack.getItem())),HudInfoClient.instance().inventoryInfo().categories().classify(stack),ItemStackTemplate.fromNonEmptyStack(stack.copyWithCount(1)),slot));}
            resourceCounts.put(snap,models.size());resourceBuilds++;var items=snap.preview()==null?List.<PreviewSnapshot.Entry>of():snap.preview().entries();result.add(new Indexed(v,dev.hudinfo.inventory.InventorySearch.normalize(snap.title().getString()),items,List.of(),sourceIcon(snap),List.copyOf(models)));
        }
        index=List.copyOf(result);retainKnownSources();indexedRevision=revision;indexedResources=resources;indexedLanguage=language;builds++;card=null;cardSource=null;apply();
    }
    // A query can temporarily hide a checked source. Only prune when the full index changes or a view is restored.
    private void retainKnownSources(){
        if(checked.isEmpty())return;
        var available=new HashSet<Key>();
        for(var entry:index)available.add(Key.of(entry.view().snapshot()));
        checked.retainAll(available);
    }
    public static ItemStack sourceIcon(Snapshot s){if(s.identity()!=null){var id=net.minecraft.resources.Identifier.tryParse(s.identity().block());if(id!=null){var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(id);if(block!=null&&block.asItem()!=Items.AIR)return new ItemStack(block.asItem());}}return new ItemStack(sourceItem(s.protocol()));}
    private static Item sourceItem(String protocol){return switch(protocol){
        case "hopper"->Items.HOPPER;case "shulker"->Items.SHULKER_BOX;case "furnace"->Items.FURNACE;
        case "blast_furnace"->Items.BLAST_FURNACE;case "smoker"->Items.SMOKER;case "brewing"->Items.BREWING_STAND;
        case "dispenser"->Items.DISPENSER;case "crafting"->Items.CRAFTING_TABLE;case "stonecutter"->Items.STONECUTTER;
        case "smithing"->Items.SMITHING_TABLE;case "anvil"->Items.ANVIL;case "grindstone"->Items.GRINDSTONE;
        case "loom"->Items.LOOM;case "cartography"->Items.CARTOGRAPHY_TABLE;case "enchanting"->Items.ENCHANTING_TABLE;
        default->Items.CHEST;};}
    public static Component typeName(String protocol){return dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.byId(protocol).isPresent()
        ?new ItemStack(sourceItem(protocol)).getHoverName():text("container_generic");}
    private boolean matches(Resource r,Indexed i){if(exact!=null&&!exact.equals(r.key()))return false;if(!itemType.equals("all")&&!r.categories().contains(itemType))return false;return query.isBlank()||dev.hudinfo.inventory.InventorySearch.parse(query).matches(r.terms())||dev.hudinfo.inventory.InventorySearch.parse(query).matches(i.name());}
    private long matching(Indexed i){return i.resources().stream().filter(r->matches(r,i)).mapToLong(r->r.stack().getCount()).sum();}
    private void refreshResources(){forgetRecipe();resourceFilters++;if(scope!=Scope.ONE){refreshAggregate();return;}aggregates=Map.of();var entry=shown.stream().filter(i->Key.of(i.view().snapshot()).equals(selected)).findFirst().orElse(null);var oldSelection=resourceSelection;resources=entry==null?List.of():entry.resources().stream().filter(r->matches(r,entry)).sorted(sort==Sort.ITEMS?Comparator.<Resource>comparingInt(r->r.stack().getCount()).reversed().thenComparing(Resource::terms):sort==Sort.NAME?Comparator.comparing(Resource::terms):sort==Sort.TYPE?Comparator.comparing(r->BuiltInRegistries.ITEM.getKey(r.stack().getItem()).toString()):Comparator.comparingInt(Resource::sourceSlot)).toList();
        resourceSelection=resources.stream().map(Resource::key).filter(k->k.equals(oldSelection)).findFirst().orElse(null);if(resourceSelection==null&&!resources.isEmpty())resourceSelection=resources.getFirst().key();previewScroll=Math.clamp(previewScroll,0,Math.max(0,(resources.size()+resourceColumns-1)/resourceColumns-resourceVisibleRows));resourceUnits=resources.stream().mapToLong(r->r.stack().getCount()).sum();gridCell=-1;gridSnapshot=null;
    }
    private void refreshAggregate(){
        var observations=shown.stream().filter(i->scope==Scope.ALL||checked.contains(Key.of(i.view().snapshot()))).map(Indexed::view).toList();
        var rows=KnownStorageResources.aggregate(observations);var byKey=new LinkedHashMap<ItemStackTemplate,KnownStorageResources.Row>();var list=new ArrayList<Resource>();
        for(var r:rows){var stack=r.icon();String terms=dev.hudinfo.inventory.InventorySearch.normalize(stack.getHoverName().getString()+" "+BuiltInRegistries.ITEM.getKey(stack.getItem()));var categories=HudInfoClient.instance().inventoryInfo().categories().classify(stack);var model=new Resource(stack,terms,categories,r.key(),0);if(exact!=null&&!exact.equals(r.key())||!itemType.equals("all")&&!categories.contains(itemType)||!query.isBlank()&&!dev.hudinfo.inventory.InventorySearch.parse(query).matches(terms)&&!r.sources().stream().anyMatch(v->dev.hudinfo.inventory.InventorySearch.parse(query).matches(v.title().getString())))continue;byKey.put(r.key(),r);list.add(model);}
        list.sort(sort==Sort.ITEMS?Comparator.<Resource>comparingLong(v->byKey.get(v.key()).quantity()).reversed().thenComparing(Resource::terms):Comparator.comparing(Resource::terms));
        aggregates=Map.copyOf(byKey);resources=List.copyOf(list);resourceUnits=resources.stream().mapToLong(v->byKey.get(v.key()).quantity()).sum();resourceColumns=1;gridCells.clear();if(expanded!=null&&!aggregates.containsKey(expanded))expanded=null;clampAggregate();if(resourceSelection==null||!aggregates.containsKey(resourceSelection))resourceSelection=resources.isEmpty()?null:resources.getFirst().key();gridSnapshot=null;gridCell=-1;
    }
    private int aggregateHeight(int line){return Math.max(38,line*2+12);}
    private int aggregateRow(int index,int line){
        var key=resources.get(index).key();
        return aggregateHeight(line)+(key.equals(expanded)?aggregates.get(key).sources().size()*(line+3)+4:0);
    }
    // Walk backwards only over the visible tail. The first row can clip its source list.
    private int aggregateEnd(int line){
        int i=resources.size(),room=previewH-35;
        while(i>0){
            int height=aggregateRow(i-1,line);
            if(height>room&&i<resources.size())break;
            --i;room-=height+4;
            if(room<=0)break;
        }
        return Math.max(0,i);
    }
    private void clampAggregate(){
        int line=NativeTypography.lineHeight(uiFont());
        previewScroll=Math.clamp(previewScroll,0,aggregateEnd(line));
        if(expanded==null)sourceOffset=0;
    }
    private void drawAggregate(GuiGraphicsExtractor g,int mx,int my){
        NativeSurface.panel(g,previewX,previewY,previewW,previewH,surface(),ThemeStyle.argb(style.border,.65),accent(),false);line(g,text("scope."+scope.name().toLowerCase(Locale.ROOT)).copy().append(" · ").append(text("resource_matches",resources.size(),resourceUnits)),previewX+10,previewY+9,previewW-20,ink());
        clampAggregate();resourceColumns=1;int lh=NativeTypography.lineHeight(uiFont()),rowH=aggregateHeight(lh),top=previewY+30,bottom=previewY+previewH-5;gridCells.clear();int y=top,visible=0;
        for(int i=previewScroll;i<resources.size();i++){
            var r=resources.get(i);var a=aggregates.get(r.key());boolean open=r.key().equals(expanded);int extra=aggregateRow(i,lh)-rowH;
            if(y+rowH+extra>bottom&&visible>0)break;int h=Math.min(bottom-y,rowH+extra);if(h<rowH)break;
            boolean selected=r.key().equals(resourceSelection);NativeSurface.panel(g,previewX+6,y,previewW-12,h,NativeSurface.mix(surface(),accent(),selected?17:4),selected?accent():ThemeStyle.argb(style.border,.3),accent(),false);g.item(a.icon(),previewX+12,y+7);
            int tx=previewX+36,tw=previewW-46;line(g,r.stack().getHoverName(),tx,y+5,tw,ink());line(g,text("aggregate_total",a.quantity(),a.sources().size()),tx,y+6+lh,tw,ThemeStyle.argb(style.text,.82));
            int sy=y+rowH;
            if(open)sourceOffset=Math.clamp(sourceOffset,0,Math.max(0,a.sources().size()-Math.max(1,(h-rowH+3)/(lh+3))));
            if(open)for(int si=sourceOffset;si<a.sources().size();si++){var source=a.sources().get(si);if(sy+lh>y+h)break;var p=BlockPos.of(source.source().position());line(g,source.title().copy().append(" ×"+source.quantity()+" · "+p.getX()+", "+p.getY()+", "+p.getZ()+" · ").append(text("freshness."+source.freshness().name().toLowerCase(Locale.ROOT))),tx,sy,tw,ink());sy+=lh+3;}
            var box=new PreviewLayout.Rect(previewX+6,y,previewW-12,h);
            gridCells.put(i,box);
            if(!filtersOpen&&!confirmForget&&box.contains(mx,my))recipeTarget=r.stack();
            y+=h+4;visible++;
        }
        resourceVisibleRows=Math.max(1,visible);if(resources.isEmpty())line(g,text("no_resource_results"),previewX+12,top,previewW-24,ink());
    }
    private void resourceStep(int delta,boolean edge){if(resources.isEmpty())return;int at=0;for(;at<resources.size();at++)if(resources.get(at).key().equals(resourceSelection))break;int next=edge?(delta<0?0:resources.size()-1):Math.clamp(at+delta,0,resources.size()-1);resourceSelection=resources.get(next).key();int row=next/resourceColumns;if(row<previewScroll)previewScroll=row;if(row>=previewScroll+resourceVisibleRows)previewScroll=row-resourceVisibleRows+1;gridCell=-1;recipeTarget=resources.get(next).stack();}
    private void apply(){boolean searched=!query.isBlank()||!itemType.equals("all")||exact!=null;matchCounts.clear();var result=new ArrayList<Indexed>();for(var i:index){var v=i.view();var s=v.snapshot();if(filter==Filter.LIVE&&v.availability()!=Availability.LIVE||filter==Filter.LAST_KNOWN&&v.availability()!=Availability.LAST_KNOWN||filter==Filter.UNAVAILABLE&&v.availability()!=Availability.UNAVAILABLE||filter==Filter.AVAILABLE&&v.availability()==Availability.UNAVAILABLE)continue;if(!type.equals("all")&&!s.protocol().equals(type))continue;long matches=searched?matching(i):0;boolean titleMatch=!query.isBlank()&&dev.hudinfo.inventory.InventorySearch.parse(query).matches(i.name())&&itemType.equals("all")&&exact==null;if(searched&&matches==0&&!titleMatch)continue;if(searched)matchCounts.put(Key.of(s),matches);result.add(i);}
        Comparator<Indexed> cmp=switch(sort){case RECENT->Comparator.comparingLong((Indexed i)->i.view().snapshot().receivedNanos()).reversed();case TYPE->Comparator.comparing(i->i.view().snapshot().protocol());case NAME->Comparator.comparing(Indexed::name);case CAPACITY->Comparator.comparingInt(i->i.view().availability()==Availability.UNAVAILABLE||i.view().snapshot().capacity()<0?Integer.MAX_VALUE:i.view().snapshot().capacity());case ITEMS->Comparator.comparingLong(i->i.view().availability()==Availability.UNAVAILABLE?Long.MAX_VALUE:i.view().snapshot().total());};result.sort(cmp.thenComparingLong(i->i.view().snapshot().serial()));shown=List.copyOf(result);rowsDirty=true;offset=Math.clamp(offset,0,Math.max(0,shown.size()-1));if(!shown.isEmpty()&&(selected==null||shown.stream().noneMatch(i->Key.of(i.view().snapshot()).equals(selected))))selected=Key.of(shown.getFirst().view().snapshot());if(shown.isEmpty())selected=null;cardSource=null;refreshResources();}
    private net.minecraft.client.gui.Font uiFont(){return NativeTypography.font();}
    private int statusColor(View v, int base) {
        String color = switch (v.availability()) {
            case LIVE -> options.liveColor();
            case LAST_KNOWN -> options.historyColor();
            case UNAVAILABLE -> options.unavailableColor();
        };
        return NativeSurface.opaqueInk(ThemeStyle.argb(color, style.textOpacity), base, 4.5);
    }
    private int secondary(int base) {
        return NativeSurface.opaqueInk(NativeSurface.mix(ink(), base, 20), base, 4.5);
    }
    private NativeSurface.SearchInk searchInk;
    private Component searchSummary;
    private int summaryY;
    private int ink(){return ThemeStyle.argb(style.text,style.textOpacity);}
    private int accent(){return ThemeStyle.argb(style.accent,1);}
    private int surface(){return ThemeStyle.argb(style.background,style.backgroundOpacity);}
    private boolean compact(){return width<600;}
    private Component searchHint;
    private void findSources(){
        if(resourceSelection==null)return;
        exact=resourceSelection;
        offset=0;
        apply();
    }
    private void openNearby(){
        var target=nearbyTarget();
        var host=parent.get();
        if(target!=null&&host instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> nativeHost
                &&dev.hudinfo.nearby.NearbyStations.request(target,nativeHost))onClose();
    }
    private void footer(){
        boolean small=compact();
        int y=frameY+frameH-27;
        // Reserve both optional recipe actions even when no resource is selected.
        // A hover or a selection must not move the control under a pressed button.
        int x=frameX+62,cell=(frameW-84)/4;
        button("openNearby",small?x:frameX+10,y,small?cell:124,
                text(small?"open_short":"open_nearby"),this::openNearby);
        var resourcesButton=button("resources",small?x+cell+4:frameX+frameW-308,y,small?cell:82,
                text(small&&cell<68?"resource_short":"resource_tab"),()->{resourceFocus=true;detail=true;});
        resourcesButton.setTooltip(Tooltip.create(text("readonly_help")));
        var sources=button("findResource",small?x+2*(cell+4):frameX+frameW-222,y,small?cell:92,
                text(small&&cell<80?"sources_short":"find_sources"),this::findSources);
        sources.active=resourceSelection!=null;
        sources.setTooltip(Tooltip.create(text("find_sources_help")));
        button("close",small?x+3*(cell+4):frameX+frameW-72,y,small?cell:62,Component.translatable("gui.back"),this::onClose);
    }
    // Set only during the native holder call for our own controls, including an embedded history.
    // The vanilla holder asks synchronously for a positioner. Pass only the geometry to it.
    private static List<ScreenRectangle> activeObstacles;
    private List<ScreenRectangle> scopeObstacles = List.of();
    public static boolean positioningTooltip() { return activeObstacles != null; }
    public static List<ScreenRectangle> tooltipObstacles() { return activeObstacles == null ? List.of() : activeObstacles; }

    private class SurfaceButton extends Button {
        final String id;
        @Override protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor g, int x, int y) {
            var previous = activeObstacles;
            activeObstacles = id.startsWith("scope.") ? scopeObstacles : List.of();
            try { super.extractTooltipForNextRenderPass(g, x, y); }
            finally { activeObstacles = previous; }
        }
        SurfaceButton(String id,int x,int y,int w,int h,Component label,Runnable action){super(x,y,w,h,label,b->{action.run();if(!id.equals("recipes")&&!id.equals("uses"))rebuild();},DEFAULT_NARRATION);this.id=id;}
        @Override public void onPress(InputWithModifiers input){
            if(input instanceof KeyEvent key&&(this==recipesButton||this==usesButton)){
                if(recipeAction==0){
                    queueRecipe(this==recipesButton?1:2);
                    if(recipeAction!=0){recipeKey=key.key();recipeButtons=0;}
                }
                return;
            }
            super.onPress(input);
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt){
            boolean over=active&&(isHovered()||isFocused());
            boolean chosen=id.equals("detail")&&detail||id.equals("back")&&!detail||id.equals("filters")&&filtersOpen
                    ||id.startsWith("scope.")&&id.regionMatches(6,scope.name(),0,scope.name().length())
                    ||id.equals("clear")&&(exact!=null||!query.isBlank()||!type.equals("all")||!itemType.equals("all")||filter!=Filter.ALL);
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            int base=active?NativeSurface.mix(surface(),accent(),chosen?25:over?22:7):surface();
            int fg=active?NativeSurface.opaqueInk(ink(),base,4.5):NativeSurface.opaqueInk(0xFF777787,base,3);
            int border=NativeSurface.opaqueInk(over||chosen?accent():ThemeStyle.argb(style.border,1),base,3);
            NativeSurface.textButton(g,x,y,w,h,base,active?border:ThemeStyle.argb(style.border,.6),false);
            if(id.equals("clear")){
                int center=x+w/2,middle=y+h/2;
                for(int i=-3;i<=3;i++){
                    g.fill(center+i,middle+i,center+i+1,middle+i+1,fg);
                    g.fill(center-i,middle+i,center-i+1,middle+i+1,fg);
                }
            }else{
                int inset=w<74?3:7;
                Component caption=getMessage();
                if(id.equals("filters") && w<=28)caption=Component.literal("≡");
                if(id.equals("refresh") && uiFont().width(caption)>w-2*inset)
                    caption=Component.translatableWithFallback("selectServer.refresh",caption.getString());
                int left=w<=28?Math.max(1,(w-uiFont().width(caption))/2):inset;
                line(g,caption,x+left,y+(h-NativeTypography.lineHeight(uiFont()))/2,w-2*left,fg);
                if(chosen)g.fill(x+3,y+h-3,x+w-3,y+h-1,border);
            }
            if(isFocused())g.outline(x,y,w,h,border);
        }
    }
    private record RowText(List<net.minecraft.util.FormattedCharSequence> title,List<net.minecraft.util.FormattedCharSequence> location,List<net.minecraft.util.FormattedCharSequence> detail,int height) {}
    private final Map<Key,RowText> rowText=new HashMap<>();
    private Component rowDetail(Indexed entry) {
        View view = entry.view();
        Snapshot s = view.snapshot();
        if (view.availability() == Availability.UNAVAILABLE) return text("unavailable");
        var counts = text("resources_short", resourceCounts.getOrDefault(s, 0), s.total()).copy();
        Long matches = matchCounts.get(Key.of(s));
        if (matches != null) counts.append(" · ").append(text("matches_short", matches));
        return counts;
    }

    private Component visibleDetail(Indexed entry,int available,int rows) {
        var v=entry.view();
        if (v.availability()==Availability.UNAVAILABLE) return rowDetail(entry);
        var s=v.snapshot();
        var status=text(v.availability()==Availability.LIVE?"live":"last_known");
        var quantities=rowDetail(entry);
        var summary=status.copy().append(" · ").append(quantities);
        Long matches=matchCounts.get(Key.of(s));
        boolean showSlots=options.detailed()&&s.capacity()>=0;
        if(matches!=null && (showSlots?uiFont().width(quantities)>available:uiFont().split(summary,available).size()>rows)){
            quantities=text("matches_short",matches).copy().append(" / "+s.total());
            summary=status.copy().append(" · ").append(quantities);
        }
        if (!showSlots) return summary;
        var slots=text("physical_slots",s.occupied(),s.capacity());
        if(rows>1 && uiFont().width(summary)<=available && uiFont().width(slots)<=available)
            return summary.append("\n").append(slots);
        // Keep occupied/capacity visible even in a narrow side column.
        var compact=status.copy().append(" · "+s.occupied()+" / "+s.capacity());
        if(uiFont().width(compact)>available) compact=Component.literal(s.occupied()+" / "+s.capacity()).append(" · ").append(status);
        var first=dev.hudinfo.hud.HudText.fit(uiFont(),compact,available).copy();
        if(rows>1)return first.append("\n").append(quantities);
        var combined=first.copy().append(" · ").append(quantities);
        if(uiFont().width(combined)<=available)return combined;
        if(matches!=null){
            var found=first.copy().append(" · ").append(text("matches_short",matches));
            if(uiFont().width(found)<=available)return found;
        }
        return first;
    }
    private RowText measureRow(Indexed i,int width) {
        int available=Math.max(24,width-18-(options.icons()?24:0));
        int line=NativeTypography.lineHeight(uiFont());
        int budget=Math.max(1,(listH-5)/line);
        var name=i.view().snapshot().title();
        var position=i.view().snapshot().identity();
        var p=position==null?null:BlockPos.of(position.position());
        var where=p==null?text("unlinked"):Component.literal(p.getX()+" · "+p.getY()+" · "+p.getZ());
        int detailBudget=Math.min(2,Math.max(0,budget-(budget>=3?2:1)));
        var detail=dev.hudinfo.hud.HudText.wrap(uiFont(),visibleDetail(i,available,detailBudget),available,detailBudget);
        int left=budget-detail.size();
        var title=dev.hudinfo.hud.HudText.wrap(uiFont(),name,available,Math.min(2,Math.max(1,left-1)));
        var location=dev.hudinfo.hud.HudText.wrap(uiFont(),where,available,Math.min(2,left-title.size()));
        return new RowText(title,location,detail,3+(title.size()+location.size()+detail.size())*line);
    }
    private final class StorageRow extends SurfaceButton {
        final Indexed entry;final RowText measured;
        StorageRow(String id,int x,int y,int w,int h,Indexed i){super(id,x,y,w,h,i.view().snapshot().title(),()->select(Key.of(i.view().snapshot())));entry=i;measured=rowText.get(Key.of(i.view().snapshot()));updateTooltip();}
        private KnownStorageResources.Freshness lastStatus;
        private void updateTooltip(){var i=entry;var status=KnownStorageResources.freshness(i.view());if(status==lastStatus)return;
            lastStatus=status;
            var s=i.view().snapshot();
            var hint=s.title().copy();
            if(s.identity()!=null)hint.append("\n").append(location(s));
            if(i.view().availability()!=Availability.UNAVAILABLE){
                hint.append("\n").append(rowDetail(i));
                if(s.capacity()>=0)hint.append("\n").append(text("physical_slots",s.occupied(),s.capacity()));
            }
            hint.append("\n").append(state(i.view())).append("\n").append(text("read_only"));
            setTooltip(Tooltip.create(hint));
        }
        private int lines(GuiGraphicsExtractor g,List<net.minecraft.util.FormattedCharSequence> lines,int x,int y,int color){for(int i=0;i<Math.min(2,lines.size());i++){g.text(uiFont(),lines.get(i),x,y,color,false);y+=NativeTypography.lineHeight(uiFont());}return y;}
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt) {
            updateTooltip();
            var key=Key.of(entry.view().snapshot());
            boolean chosen=scope==Scope.SELECTED?checked.contains(key):key.equals(selected),hover=isHovered()||isFocused();
            boolean card=!options.entryStyle().equals("PLAIN")||chosen||hover;
            int base=card?NativeSurface.mix(surface(),accent(),chosen?24:hover?12:3):NativeSurface.mix(surface(),0xFF000000,10);
            int marker=NativeSurface.opaqueInk(accent(),base,3);
            if(card)NativeSurface.panel(g,getX(),getY(),getWidth(),getHeight(),base,chosen||hover?marker:0,accent(),chosen);
            if(chosen)g.fill(getX()+1,getY()+7,getX()+3,getY()+getHeight()-7,marker);
            int textX=getX()+9;
            if(options.icons()){g.item(entry.sourceIcon(),getX()+8,getY()+8);textX+=24;}
            int y=lines(g,measured.title(),textX,getY()+2,NativeSurface.opaqueInk(ink(),base,4.5));
            y=lines(g,measured.location(),textX,y,secondary(base));
            lines(g,measured.detail(),textX,y,statusColor(entry.view(),base));
            if(isFocused())g.outline(getX(),getY(),getWidth(),getHeight(),marker);
        }
    }
    private Component location(Snapshot s){if(s.identity()==null)return text("unlinked");var p=BlockPos.of(s.identity().position());return text("position_short",p.getX(),p.getY(),p.getZ());}
    private Button button(String id,int x,int y,int w,Component label,Runnable action){var b=new SurfaceButton(id,x,y,Math.max(18,w),20,label,action);controls.put(id,b);return addRenderableWidget(b);}
    public AbstractWidget control(String id){return controls.get(id);}
    @Override protected void init(){closed=false;rebuild();}
    /** Keep filters, selection and scroll. No pending gesture may act at its old coordinates. */
    void resizeEmbedded(int newWidth,int newHeight){
        dragScroll=false;
        cancelRecipe();
        setDragging(false);
        width=newWidth;
        height=newHeight;
        if(compact()&&(expanded!=null||resourceFocus))detail=true;
        rebuild();
    }
    private void rebuild(){if(width<=0)return;cancelRecipe();String focus=getFocused() instanceof SurfaceButton focused?focused.id:controls.entrySet().stream().filter(e->e.getValue()==getFocused()).map(Map.Entry::getKey).findFirst().orElse(null);clearWidgets();controls.clear();gridCells.clear();gridCell=-1;cardSource=null;sync();
        frameW=Math.min(820,width-16);
        boolean stacked=!compact()&&options.layout().equals("STACK")&&!focusedPreview;
        int rowLine=NativeTypography.lineHeight(uiFont());
        int minList=5+4*rowLine;
        int minPreview=Math.max(44,28+rowLine)+2*rowLine+14+20;
        int minFrame=stacked?Math.max(332,119+rowLine+minList+8+minPreview):248;
        frameH=Math.min(Math.min(420,height-(compact()?4:16)),Math.max(minFrame,Math.min(options.rows(),index.size())*46+100));
        frameX=(width-frameW)/2;frameY=(height-frameH)/2;
        int x=frameX+10,y=frameY+(compact()?24:38),w=frameW-20;
        int filterWidth=compact()?28:68,typeWidth=compact()?64:94,sortWidth=compact()?65:90,searchWidth=w-filterWidth-typeWidth-sortWidth-12;
        if(search==null)search=new EditBox(uiFont(),x+7,y+1,Math.max(24,searchWidth-38),20,text("search")){
            // The native borderless field draws its glyphs at its top edge.
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){
                g.pose().pushMatrix();
                try {
                    g.pose().translate(0,NativeTypography.centeredY(uiFont(),0,getHeight()));
                    super.extractWidgetRenderState(g,mx,my,dt);
                } finally {g.pose().popMatrix();}
            }
        };
        else {search.setX(x+7);search.setY(y+1);}
        search.setResponder(null);search.setBordered(false);search.visible=search.active=true;
        search.setMaxLength(128);search.setHint(Component.empty());
        if(!search.getValue().equals(query))search.setValue(query);
        search.setResponder(this::query);controls.put("search",search);addRenderableWidget(search);
        searchWellWidth=searchWidth;search.setWidth(Math.max(24,searchWidth-38));int tx=x+searchWidth+4;var types=new ArrayList<String>();types.add("all");index.stream().map(i->i.view().snapshot().protocol()).distinct().sorted().forEach(types::add);
        button("type",tx,y,typeWidth,type.equals("all")?text("types"):typeName(type),()->type(types.get((Math.max(0,types.indexOf(type))+1)%types.size()))).setTooltip(Tooltip.create(text("type_hint")));tx+=typeWidth+4;
        button("sort",tx,y,sortWidth,text("sort."+sort.name().toLowerCase(Locale.ROOT)),()->sort(Sort.values()[(sort.ordinal()+1)%Sort.values().length])).setTooltip(Tooltip.create(text("sort_hint")));tx+=sortWidth+4;
        var filterButton=button("filters",tx,y,filterWidth,text("filters"),()->filtersOpen=!filtersOpen);
        if(!filtersOpen)filterButton.setTooltip(Tooltip.create(text("filters")));
        searchInk=NativeSurface.searchInk(style,1);
        boolean hideSearch=compact()&&detail;
        bodyY=hideSearch?frameY+48:y+(compact()?24:30);
        searchSummary=null;
        if(!hideSearch && options.searchStyle().equals("DETAILED")){
            summaryY=y+24;
            searchSummary=text("results",shown.size()).copy().append(" · ").append(text("filter."+filter.name().toLowerCase(Locale.ROOT)));
            bodyY=Math.max(bodyY,summaryY+NativeTypography.lineHeight(uiFont())+3);
            search.setMessage(text("search").copy().append(" · ").append(searchSummary));
        }else search.setMessage(text("search"));
        bodyH=frameY+frameH-30-bodyY;
        // Keep mode hints above the results. Prefer the space above search if it fits.
        scopeObstacles = List.of(new ScreenRectangle(frameX, bodyY, frameW, frameY + frameH - bodyY),
                new ScreenRectangle(frameX, y, frameW, Math.max(0, bodyY - y)));
        int modeW=(w-8)/3;for(var mode:Scope.values()){int i=mode.ordinal();
            var label=text("scope."+mode.name().toLowerCase(Locale.ROOT));
            if(mode==Scope.ONE&&uiFont().width(label)>modeW-14)label=text("scope.one_short");
            var b=button("scope."+mode.name(),x+i*(modeW+4),bodyY,modeW,label,()->scope(mode));
            var help = text(mode == Scope.ALL ? "scope_help_all" : mode == Scope.ONE ? "scope_help_one" : "scope_help");
            String spoken = help.getString();
            // A short window leaves only two lines above the search box. Narration keeps the full instruction.
            var shownHelp = y < 38 ? text("scope_compact." + mode.name().toLowerCase(Locale.ROOT)) : help;
            var instruction = spoken.endsWith(".") ? Component.literal(spoken.substring(0, spoken.length() - 1)) : help;
            b.setTooltip(Tooltip.create(shownHelp, instruction));
        }
        bodyY+=24;bodyH-=24;
        if(compact()){button("back",x,bodyY,w/2-2,text("list"),()->detail=false);button("detail",x+w/2+2,bodyY,w/2-2,text("contents"),()->{if(snapshot()!=null)detail=true;});bodyY+=22;bodyH-=22;if(detail){for(String id:List.of("search","type","sort","filters","clear")){var c=controls.get(id);if(c!=null)c.visible=c.active=false;}bodyY=frameY+72;bodyH=frameY+frameH-31-bodyY;controls.get("back").setY(frameY+26);controls.get("detail").setY(frameY+26);}}
        listX=x;listY=bodyY;listW=compact()?w:Math.clamp((int)Math.round(w*.26),150,230);listH=bodyH;rowHeight=34;
        previewX=compact()?x:listX+listW+10;previewY=bodyY;previewW=compact()?w:w-listW-10;previewH=bodyH;
        // Very short windows need both panes side by side to keep the preview usable.
        if(stacked&&bodyH>=minList+8+minPreview){
            listW=w;listH=Math.clamp(bodyH/3,minList,bodyH-8-minPreview);
            previewX=x;previewY=bodyY+listH+8;previewW=w;previewH=bodyH-listH-8;
        }
        if(focusedPreview){previewX=x;previewW=w;}
        if(filtersOpen && listW==w && !focusedPreview){
            // Keep a live result below the filter panel, including in stacked layout.
            int inset=Math.max(0,y+87-listY);
            if(listH-inset>=34){listY+=inset;listH-=inset;}
        }
        rowText.clear();for(var entry:shown){var measured=measureRow(entry,listW);rowText.put(Key.of(entry.view().snapshot()),measured);rowHeight=Math.max(rowHeight,measured.height()+2);}
        if(!focusedPreview&&(!compact()||!detail)){int rows=Math.min(options.rows(),Math.max(1,listH/rowHeight));offset=Math.clamp(offset,0,Math.max(0,shown.size()-rows));for(int j=0;j<rows&&offset+j<shown.size();j++){var b=new StorageRow("entry."+(offset+j),listX,listY+j*rowHeight,listW,rowHeight-2,shown.get(offset+j));controls.put(b.id,b);addRenderableWidget(b);}}
        footer();
        searchHint=text("search");
        search.setTooltip(null);
        if(exact!=null){
            var name=new ItemStack(exact.item(),1,exact.components()).getHoverName();
            var label=text("exact_filter",name);
            searchHint=uiFont().width(label)<=search.getWidth()-8?label:Component.literal("= ").append(name);
            search.setTooltip(Tooltip.create(label));
        }
        button("clear",x+searchWidth-23,y+1,20,text("reset_filters"),()->{query="";exact=null;itemType="all";filter=Filter.ALL;type="all";apply();}).setTooltip(Tooltip.create(text("reset_filters")));if(compact()&&detail)controls.get("clear").visible=controls.get("clear").active=false;
        if(filtersOpen){
            int fw=Math.min(320,w),fx=frameX+frameW-fw-10,fy=y+24,half=(fw-18)/2;
            // Native traversal follows registration order. Covered widgets must leave
            // both the hit map and the keyboard/narration path until the popup closes.
            for(var c:controls.values()){
                if(c.getX()<fx+fw && c.getX()+c.getWidth()>fx && c.getY()<fy+61 && c.getY()+c.getHeight()>fy)
                    c.visible=c.active=false;
            }
            button("filter",fx+6,fy+7,half,text("filter",text("filter."+filter.name().toLowerCase(Locale.ROOT))),
                    ()->filter(Filter.values()[(filter.ordinal()+1)%Filter.values().length]));
            button("itemType",fx+12+half,fy+7,half,text("item_type",itemType.equals("all")?text("all"):Component.translatable("hudinfo.inventory.category."+itemType)),()->{
                var cats=HudInfoClient.instance().inventoryInfo().categories().all();
                int i=0;for(;i<cats.size();i++)if(cats.get(i).id().equals(itemType))break;
                itemType(cats.get((i+1)%cats.size()).id());
            });
            button("refresh",fx+6,fy+33,half,text("refresh_local"),()->{
                if(!demo)ContainerKnowledge.tick();
                indexedRevision=Long.MIN_VALUE;sync();
            }).setTooltip(Tooltip.create(text("refresh_local_hint")));
            button("forget",fx+12+half,fy+33,half,text("forget"),()->{forgetFailed=false;confirmForget=true;filtersOpen=false;});
        }
        if(compact()&&detail&&!filtersOpen&&!confirmForget)for(var key:List.of("search","type","sort","filters","clear")){var c=controls.get(key);if(c!=null){c.visible=false;c.active=false;if(getFocused()==c)setFocused(null);}}
        recipesButton=button("recipes",compact()?frameX+10:frameX+frameW-122,frameY+frameH-27,22,Component.literal("R"),()->queueRecipe(1));usesButton=button("uses",compact()?frameX+36:frameX+frameW-97,frameY+frameH-27,22,Component.literal("U"),()->queueRecipe(2));recipesButton.visible=usesButton.visible=false;
        if(confirmForget){for(var c:controls.values()){c.active=false;c.visible=false;}int mw=Math.min(340,frameW-20),cx=(width-mw)/2,cy=(height-106)/2;button("cancelForget",cx+12,cy+70,(mw-30)/2,Component.translatable("gui.cancel"),()->confirmForget=false);button("confirmForget",cx+18+(mw-30)/2,cy+70,(mw-30)/2,text(forgetFailed?"forget_retry":"confirm_forget"),()->{
            if(!demo&&!ContainerKnowledge.tryForgetHistory()){forgetFailed=true;return;}
            confirmForget=false;forgetFailed=false;indexedRevision=Long.MIN_VALUE;sync();
        });}
        if(focus!=null&&controls.get(focus)!=null&&controls.get(focus).visible&&controls.get(focus).active)setFocused(controls.get(focus));else setInitialFocus(confirmForget?controls.get("cancelForget"):filtersOpen?controls.get("filter"):search);updateNearby();if(resourceFocus&&!filtersOpen&&!confirmForget)setFocused(controls.get("resources"));rowsDirty=false;layoutPolicy=options;layoutStyle=style;layoutResources=indexedResources;layoutLanguage=indexedLanguage;
    }
    private void step(int amount){if(shown.isEmpty())return;int i=0;for(;i<shown.size();i++)if(Key.of(shown.get(i).view().snapshot()).equals(selected))break;int next=Math.floorMod(i+amount,shown.size());selected=Key.of(shown.get(next).view().snapshot());resourceSelection=null;refreshResources();int rows=Math.min(options.rows(),Math.max(1,listH/rowHeight));if(next<offset)offset=next;if(next>=offset+rows)offset=next-rows+1;cardSource=null;rebuild();if(controls.get("entry."+next)!=null)setFocused(controls.get("entry."+next));}
    private Component state(View v){if(v.availability()!=Availability.UNAVAILABLE&&KnownStorageResources.freshness(v)==KnownStorageResources.Freshness.STALE)return text("freshness.stale");return v.availability()==Availability.UNAVAILABLE?text("unavailable"):v.availability()==Availability.LIVE?text(v.snapshot().clientObserved()?"current_client":"current_menu"):text(v.snapshot().identity()==null?"unlinked":"saved_contents");}
    private void line(GuiGraphicsExtractor g,Component text,int x,int y,int w,int color){g.text(uiFont(),dev.hudinfo.hud.HudText.fit(uiFont(),text,Math.max(1,w)),x,y,color,false);}
    @Override public void tick(){long rev=indexedRevision;sync();if(++availabilityTicks%10==0)updateNearby();if(indexedRevision!=rev||rowsDirty||!options.equals(layoutPolicy)||layoutStyle!=style||layoutResources!=indexedResources||!layoutLanguage.equals(indexedLanguage))rebuild();}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){sync();g.fill(0,0,width,height,0xA0080A13);NativeSurface.panel(g,frameX,frameY,frameW,frameH,surface(),ThemeStyle.argb(style.border,.7),accent(),true);boolean warning=!demo&&ContainerKnowledge.historyWarning();
        if(!compact()||!detail)NativeSurface.panel(g,frameX+10,search.getY()-1,searchWellWidth,22,NativeSurface.mix(surface(),0xFF000000,18),0x805F5876,accent(),false);
        if(!focusedPreview&&(!compact()||!detail)){NativeSurface.panel(g,listX-2,listY-2,listW+4,listH+4,NativeSurface.mix(surface(),0xFF000000,10),0x00444444,0,false);if(shown.isEmpty())line(g,text("no_results"),listX+10,listY+12,listW-20,secondary(NativeSurface.mix(surface(),0xFF000000,10)));if(shown.size()>Math.min(options.rows(),Math.max(1,listH/rowHeight))){int track=Math.max(1,listH-8),thumb=Math.max(12,track*Math.min(options.rows(),Math.max(1,listH/rowHeight))/shown.size()),pos=offset*(track-thumb)/Math.max(1,shown.size()-Math.min(options.rows(),Math.max(1,listH/rowHeight)));g.fill(listX+listW-3,listY+4,listX+listW-1,listY+listH-4,0x443F3B50);g.fill(listX+listW-3,listY+4+pos,listX+listW-1,listY+4+pos+thumb,accent());}}
        if(!compact()||detail||focusedPreview)drawSelected(g,mx,my);
        if(!compact())line(g,text("readonly_short",shown.size()),frameX+142,frameY+frameH-21,Math.max(1,frameW-462),secondary(surface()));
        if(filtersOpen){int fw=Math.min(320,frameW-20);NativeSurface.panel(g,frameX+frameW-fw-10,search.getY()+23,fw,61,NativeSurface.mix(surface(),0xFF151220,20),accent(),accent(),true);}
        if(confirmForget){g.fill(frameX,frameY,frameX+frameW,frameY+frameH,0xD0080910);int mw=Math.min(340,frameW-20),cx=(width-mw)/2,cy=(height-106)/2;NativeSurface.panel(g,cx,cy,mw,106,surface(),accent(),accent(),true);line(g,text("forget"),cx+12,cy+12,mw-24,ink());int yy=cy+30;for(var part:uiFont().split(text(forgetFailed?"forget_failed":"forget_warning"),mw-24)){g.text(uiFont(),part,cx+12,yy,secondary(surface()),false);yy+=dev.hudinfo.theme.NativeTypography.lineHeight(uiFont())+2;}}
        if(recipesButton!=null)recipeControls(g,warning);
        if(search!=null&&search.visible)NativeSurface.inputWell(g,search,style,1,mx,my,searchInk);
        if(search.visible&&query.isBlank())line(g,searchHint,search.getX()+3,NativeTypography.centeredY(uiFont(),search.getY(),search.getHeight()),search.getWidth()-8,exact==null?searchInk.hint():searchInk.focus());
        if(searchSummary!=null && search.visible && !filtersOpen && !confirmForget)
            line(g,searchSummary,frameX+12,summaryY,frameW-24,secondary(surface()));
        super.extractRenderState(g,mx,my,delta);
    }
    private final Map<Snapshot,Integer> resourceCounts=new IdentityHashMap<>();
    private ItemStack selectedIcon=ItemStack.EMPTY;private Snapshot gridSnapshot;private Map<Integer,ItemStack> gridStacks=Map.of();private int gridCell=-1,gridLeft,gridTop,gridCapacity;
    private void drawSelected(GuiGraphicsExtractor g,int mx,int my){if(scope!=Scope.ONE){drawAggregate(g,mx,my);return;}var s=snapshot();if(s!=gridSnapshot){gridSnapshot=s;selectedIcon=s==null?ItemStack.EMPTY:shown.stream().filter(i->i.view().snapshot()==s).findFirst().orElseThrow().sourceIcon();var stacks=new HashMap<Integer,ItemStack>();for(int i=0;i<resources.size();i++)stacks.put(i,resources.get(i).stack());gridStacks=Map.copyOf(stacks);gridCell=-1;}int base=NativeSurface.mix(surface(),0xFF303044,6);NativeSurface.panel(g,previewX,previewY,previewW,previewH,base,0x335B526F,accent(),false);if(s==null){line(g,text("no_selection"),previewX+12,previewY+14,previewW-24,secondary(base));return;}var v=shown.stream().filter(i->i.view().snapshot()==s).findFirst().orElseThrow().view();int titleX=previewX+12;if(options.icons()){g.item(selectedIcon,titleX,previewY+11);titleX+=25;}line(g,s.title(),titleX,previewY+9,previewW-(titleX-previewX)-12,ink());line(g,location(s),titleX,previewY+(compact()?19:23),previewW-(titleX-previewX)-12,secondary(base));
        if(v.availability()==Availability.UNAVAILABLE||s.capacity()<1||s.preview()==null){line(g,text("unobserved_contents"),previewX+12,previewY+55,previewW-24,statusColor(v,base));return;}
        int resourceCount=resources.size(),columns=Math.max(1,Math.min(9,Math.min(resourceCount,Math.max(1,(previewW-24)/28)))),rows=Math.max(1,(resourceCount+columns-1)/columns);
        int lh=NativeTypography.lineHeight(uiFont()),heading=Math.max(compact()?24:44,(compact()?19:23)+lh+5),footer=2*lh+14;
        if(previewH-heading-footer<20)footer=lh+10;
        int available=Math.max(12,previewH-heading-footer);
        int page=Math.min(rows,Math.clamp(available/20,1,3));
        int cell=Math.max(12,Math.min(48,Math.min((previewW-24)/columns,available/page)));
        int visibleRows=Math.max(1,Math.min(rows,available/cell));
        resourceColumns=columns;resourceVisibleRows=visibleRows;previewScroll=Math.clamp(previewScroll,0,Math.max(0,rows-visibleRows));int left=previewX+(previewW-columns*cell)/2,top=previewY+heading;
        if(cell!=gridCell||left!=gridLeft||top!=gridTop||gridCapacity!=resourceCount||gridCells.size()!=Math.min(Math.max(0,resourceCount-previewScroll*columns),visibleRows*columns)){gridBuilds++;gridCell=cell;gridLeft=left;gridTop=top;gridCapacity=resourceCount;gridCells.clear();for(int i=previewScroll*columns;i<Math.min(resourceCount,(previewScroll+visibleRows)*columns);i++)gridCells.put(i,new PreviewLayout.Rect(left+i%columns*cell,top+(i/columns-previewScroll)*cell,cell,cell));}
        for(int i=previewScroll*columns;i<Math.min(resourceCount,(previewScroll+visibleRows)*columns);i++){int x=left+i%columns*cell,y=top+(i/columns-previewScroll)*cell;var rect=gridCells.get(i);boolean hover=rect.contains(mx,my);boolean chosen=resources.get(i).key().equals(resourceSelection);NativeSurface.panel(g,x,y,cell-1,cell-1,NativeSurface.mix(surface(),accent(),chosen?20:hover?10:3),chosen||hover?accent():0,accent(),chosen);var stack=gridStacks.get(i);if(stack!=null){g.pose().pushMatrix();try{g.pose().translate(x+2,y+2).scale((cell-4)/16f);if(options.icons()){g.item(stack,0,0);g.itemDecorations(Minecraft.getInstance().font,stack,0,0,"");}else {
                    var font=Minecraft.getInstance().font;
                    var count=Integer.toString(stack.getCount());
                    g.text(font,count,(16-font.width(count))/2,3,NativeSurface.opaqueInk(ink(),NativeSurface.mix(base,accent(),chosen?20:hover?10:3),4.5),false);
                }}finally{g.pose().popMatrix();}if(options.icons()&&stack.getCount()>1){var quantity=Integer.toString(stack.getCount());var countFont=Minecraft.getInstance().font;g.text(countFont,quantity,x+cell-3-countFont.width(quantity),y+cell-12,ink(),true);}if(hover&&!confirmForget&&!filtersOpen){recipeTarget=stack;g.setTooltipForNextFrame(Screen.getTooltipFromItem(Minecraft.getInstance(),stack).stream().limit(24).flatMap(c->Minecraft.getInstance().font.split(c,Math.max(40,Math.min(260,width-24))).stream()).limit(Math.max(1,(height-30)/dev.hudinfo.theme.NativeTypography.lineHeight(Minecraft.getInstance().font))).toList(),mx,my);}}}
        if(visibleRows<rows){int track=visibleRows*cell,thumb=Math.max(6,track*visibleRows/rows),position=previewScroll*(track-thumb)/Math.max(1,rows-visibleRows);g.fill(previewX+previewW-7,top,previewX+previewW-5,top+track,ThemeStyle.argb(style.border,.5));g.fill(previewX+previewW-7,top+position,previewX+previewW-5,top+position+thumb,accent());}        int meta=top+visibleRows*cell+7;Component status=state(v),counts=s.occupied()==0?text("empty_observed"):text("resource_matches",resources.size(),resourceUnits);
        if(resources.isEmpty())line(g,text("no_resource_results"),previewX+12,top+4,previewW-24,secondary(base));
        boolean statusFirst=options.order().equals("STATUS_FIRST");
        int stateInk=statusColor(v,base),countInk=secondary(base);
        line(g,statusFirst?status:counts,previewX+12,meta,previewW-24,statusFirst?stateInk:countInk);
        if(meta+lh+12<previewY+previewH)
            line(g,statusFirst?counts:status,previewX+12,meta+lh+3,previewW-24,statusFirst?countInk:stateInk);
    }
    private ContainerPreviewOptions previewOptions(){return ContainerPreviewOptions.read(ContainerPreviewOptions.section(config().module("inventory_ui").settings));}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        if(recipeAction!=0){
            if(recipeKey!=-1)cancelRecipe();else recipeButtons|=1<<e.button();
            return true;
        }
        if(scope!=Scope.ONE&&!filtersOpen&&!confirmForget&&(!compact()||detail||focusedPreview))for(var cell:gridCells.entrySet())if(cell.getValue().contains(e.x(),e.y())){var r=resources.get(cell.getKey());resourceSelection=r.key();expanded=r.key().equals(expanded)?null:r.key();sourceOffset=0;if(expanded!=null)previewScroll=cell.getKey();clampAggregate();gridCells.clear();resourceFocus=true;recipeTarget=r.stack();return true;}if(!confirmForget&&!filtersOpen&&!focusedPreview&&(!compact()||!detail)&&shown.size()>Math.min(options.rows(),Math.max(1,listH/rowHeight))&&e.x()>=listX+listW-6&&e.x()<=listX+listW+2&&e.y()>=listY&&e.y()<listY+listH){dragScroll=true;scrollThumb(e.y());return true;}if(super.mouseClicked(e,twice))return true;if(confirmForget)return true;if(!filtersOpen&&(!compact()||detail))for(var entry:gridCells.entrySet())if(entry.getValue().contains(e.x(),e.y())){var s=snapshot();var selectedStack=gridStacks.get(entry.getKey());if(s!=null&&selectedStack!=null){resourceSelection=resources.get(entry.getKey()).key();resourceFocus=true;setFocused(controls.get("resources"));recipeTarget=selectedStack;}return true;}return true;}
    private void scrollThumb(double y){int rows=Math.min(options.rows(),Math.max(1,listH/rowHeight));offset=Math.clamp((int)Math.round((y-listY)/Math.max(1,listH)*(shown.size()-rows)),0,Math.max(0,shown.size()-rows));rebuild();}
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){if(dragScroll){scrollThumb(e.y());return true;}return super.mouseDragged(e,dx,dy);}
    private Button recipeControl(int action){return action==1?recipesButton:usesButton;}
    private int recipeKey=-1;
    private boolean releaseOnControl;
    private Component recipeLabel;
    private Button labelledRecipes;
    private ItemStack labelledStack=ItemStack.EMPTY;
    private void forgetRecipe(){
        recipeTarget=ItemStack.EMPTY;
        labelledStack=ItemStack.EMPTY;
        recipeLabel=null;
        cancelRecipe();
    }
    private void cancelRecipe(){
        recipeButtons=recipeAction=0;
        pendingRecipe=ItemStack.EMPTY;
        recipeKey=-1;
        releaseOnControl=false;
    }
    private void recipeControls(GuiGraphicsExtractor g,boolean warning){
        boolean show=!confirmForget&&!filtersOpen&&!demo&&(!compact()||detail||focusedPreview)
            &&!recipeTarget.isEmpty()&&RecipeViewer.context("recipesBrowser");
        recipesButton.visible=recipesButton.active=show&&RecipeViewer.action(RecipeViewer.Action.RECIPES);
        usesButton.visible=usesButton.active=show&&RecipeViewer.action(RecipeViewer.Action.USES);
        Component title=text(demo?"demo_title":warning?"disk_warning":"title");
        int x=frameX+12,y=frameY+(compact()?7:11),space=frameW-24;
        if(recipesButton.visible||usesButton.visible){
            if(labelledStack!=recipeTarget||labelledRecipes!=recipesButton){
                var name=recipeTarget.getHoverName().getString();
                if(labelledStack!=recipeTarget)recipeLabel=Component.literal("JEI · "+name);
                labelledStack=recipeTarget;
                labelledRecipes=recipesButton;
                recipesButton.setTooltip(Tooltip.create(RecipeViewer.text("recipes").copy().append(" · "+name)));
                usesButton.setTooltip(Tooltip.create(RecipeViewer.text("uses").copy().append(" · "+name)));
            }
            if(!warning){
                int used=Math.min(space/2,uiFont().width(title)+14);
                line(g,recipeLabel,x+used,y,space-used,ink());
                space=used-10;
            }
        }
        line(g,title,x,y,space,warning?NativeSurface.opaqueInk(0xFFFFC47B,surface(),4.5):ink());
    }
    private void queueRecipe(int action){
        if(demo||recipeAction!=0||recipeTarget.isEmpty()||!RecipeViewer.context("recipesBrowser"))return;
        pendingRecipe=recipeTarget.copy();recipeAction=action;
        recipeButtons=1<<InputConstants.MOUSE_BUTTON_LEFT;
    }
    private void finishRecipe(boolean confirmed){
        var stack=pendingRecipe;
        int action=recipeAction;
        var button=recipeControl(action);
        cancelRecipe();
        if(!confirmed||demo||closed||filtersOpen||confirmForget||!button.active||!button.visible||
           !RecipeViewer.context("recipesBrowser")||!ItemStack.isSameItemSameComponents(recipeTarget,stack)||
           resources.stream().noneMatch(r->ItemStack.isSameItemSameComponents(r.stack(),stack)))return;
        var result=RecipeViewer.open(stack,action==1?RecipeViewer.Action.RECIPES:RecipeViewer.Action.USES);
        if(result==RecipeViewer.Result.NO_RESULTS){
            recipeLabel=RecipeViewer.text(action==1?"no_recipes":"no_uses",stack.getHoverName().getString());
            // Leave the action label on wide layouts where the result is already fully visible.
            int space=frameW-24;
            if(ContainerKnowledge.historyWarning()||uiFont().width(recipeLabel)>space-Math.min(space/2,uiFont().width(text("title"))+14))
                button.setTooltip(Tooltip.create(recipeLabel));
        }
    }
    boolean releaseRecipeKey(KeyEvent key){
        if(recipeAction==0||recipeKey!=key.key())return false;
        finishRecipe(getFocused()==recipeControl(recipeAction));
        return true;
    }
    @Override public boolean keyReleased(KeyEvent key){
        return releaseRecipeKey(key)||super.keyReleased(key);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){
        if(dragScroll){dragScroll=false;return true;}
        if(recipeAction==0)return super.mouseReleased(e);
        if(recipeKey!=-1)return true;
        if(e.button()==InputConstants.MOUSE_BUTTON_LEFT)
            releaseOnControl=recipeControl(recipeAction).isMouseOver(e.x(),e.y());
        recipeButtons&=~(1<<e.button());
        if(recipeButtons==0)finishRecipe(releaseOnControl);
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(confirmForget||filtersOpen)return true;
        if((!compact()||detail||focusedPreview)&&x>=previewX&&x<previewX+previewW&&y>=previewY&&y<previewY+previewH){
            int delta=-(int)Math.signum(vertical);
            if(scope!=Scope.ONE){
                int line=NativeTypography.lineHeight(uiFont());
                if(expanded!=null)for(var cell:gridCells.entrySet()){
                    var box=cell.getValue();
                    if(!box.contains(x,y)||!resources.get(cell.getKey()).key().equals(expanded))continue;
                    int shown=Math.max(1,(box.height()-aggregateHeight(line)+3)/(line+3));
                    int next=Math.clamp(sourceOffset+delta,0,Math.max(0,aggregates.get(expanded).sources().size()-shown));
                    if(next!=sourceOffset){sourceOffset=next;return true;}
                }
                int next=Math.clamp(previewScroll+delta,0,aggregateEnd(line));
                if(next!=previewScroll){previewScroll=next;gridCells.clear();}
            }else{previewScroll=Math.max(0,previewScroll+delta);gridCell=-1;}
            return true;
        }
        int rows=Math.min(options.rows(),Math.max(1,listH/rowHeight));if(!focusedPreview&&(!compact()||!detail)&&x>=listX&&x<listX+listW&&y>=listY&&y<listY+listH){offset=Math.clamp(offset-(int)Math.signum(vertical),0,Math.max(0,shown.size()-rows));rebuild();}return true;}
    @Override public boolean keyPressed(KeyEvent e){if(recipeAction!=0){
            if(e.key()==InputConstants.KEY_ESCAPE)cancelRecipe();
            return true;
        }
        if(e.key()==InputConstants.KEY_ESCAPE){if(resourceFocus){resourceFocus=false;return true;}if(confirmForget){confirmForget=false;rebuild();}else if(filtersOpen){filtersOpen=false;rebuild();}else if(compact()&&detail){detail=false;rebuild();}else onClose();return true;}if(!confirmForget&&!filtersOpen&&resourceFocus&&getFocused()!=search&&getFocused()!=recipesButton&&getFocused()!=usesButton){int k=e.key();if(k==InputConstants.KEY_HOME||k==InputConstants.KEY_END){resourceStep(k==InputConstants.KEY_HOME?-1:1,true);return true;}if(k==InputConstants.KEY_DOWN||k==InputConstants.KEY_UP||k==InputConstants.KEY_LEFT||k==InputConstants.KEY_RIGHT||k==InputConstants.KEY_PAGEDOWN||k==InputConstants.KEY_PAGEUP){resourceStep(k==InputConstants.KEY_LEFT?-1:k==InputConstants.KEY_RIGHT?1:k==InputConstants.KEY_UP?-resourceColumns:k==InputConstants.KEY_DOWN?resourceColumns:k==InputConstants.KEY_PAGEUP?-resourceColumns*resourceVisibleRows:resourceColumns*resourceVisibleRows,false);return true;}if(k==InputConstants.KEY_RETURN){var r=resources.stream().filter(v->v.key().equals(resourceSelection)).findFirst().orElse(null);if(r!=null){if(scope==Scope.ONE)exact(r.stack());else{expanded=r.key().equals(expanded)?null:r.key();sourceOffset=0;}}return true;}}if(!confirmForget&&!filtersOpen&&getFocused()!=search&&(e.key()==InputConstants.KEY_DOWN||e.key()==InputConstants.KEY_UP)){step(e.key()==InputConstants.KEY_DOWN?1:-1);return true;}return super.keyPressed(e);}
    @Override public void onClose(){closedView=viewState();closed=true;forgetRecipe();labelledRecipes=null;index=shown=List.of();resources=List.of();gridStacks=Map.of();resourceCounts.clear();resourceSelection=null;selected=null;resourceFocus=false;templates.clear();receivedViews.clear();kinds.clear();matchCounts.clear();exact=null;card=null;cardSource=null;gridCells.clear();var p=editorParent!=null?editorParent:parent.get();editorParent=null;if(Minecraft.getInstance().gui.screen()==this)Minecraft.getInstance().gui.setScreen(p);}
    @Override public boolean isPauseScreen(){return false;}

    public static List<View> examples(){var result=new ArrayList<View>();var reader=new PreviewReader();long now=System.nanoTime();for(int n=0;n<7;n++){int capacity=n==1?54:27;var entries=new ArrayList<Entry>();if(n!=2&&n!=3){var a=new ItemStack(Items.IRON_INGOT,n+1);a.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Demo iron"));if(n==6)a.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);entries.add(new Entry(0,ItemStackTemplate.fromNonEmptyStack(a)));if(n==6){var b=a.copy();var tag=new net.minecraft.nbt.CompoundTag();tag.putString("variant","B");b.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));b.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);entries.add(new Entry(2,ItemStackTemplate.fromNonEmptyStack(b)));}}
        var view=reader.readMenu(text("demo_name",n+1),capacity,entries.stream().map(e->new ContainerPreviewAdapter.SlotData(e.slot(),new ItemStack(e.stack().item(),e.stack().count(),e.stack().components()))).toList(),ContainerPreviewOptions.read(null));long total=entries.stream().mapToLong(e->e.stack().count()).sum();var s=new Snapshot(-100-n,-1,n==1?"storage_54":"storage_27",text("demo_name",n+1),capacity,entries,entries.size(),total,System.currentTimeMillis()-n*1000,now-n*1_000_000_000L,null,List.of(),false,view);result.add(new View(n==3?Availability.UNAVAILABLE:n==0?Availability.LIVE:Availability.LAST_KNOWN,s));}return List.copyOf(result);}
}
