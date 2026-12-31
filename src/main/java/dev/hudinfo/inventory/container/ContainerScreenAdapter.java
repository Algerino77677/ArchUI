package dev.hudinfo.inventory.container;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import dev.hudinfo.mixin.ContainerGestureMouseAccess;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.theme.*;
import java.lang.ref.WeakReference;
import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** One native menu, one gesture owner. Only presentation changes; all operations remain Minecraft's. */
public final class ContainerScreenAdapter {
    private static final net.minecraft.resources.Identifier NATIVE_FUEL=net.minecraft.resources.Identifier.withDefaultNamespace("container/furnace/lit_progress"),NATIVE_COOK=net.minecraft.resources.Identifier.withDefaultNamespace("container/furnace/burn_progress");
    private static final String[] PERCENT_LABELS=java.util.stream.IntStream.rangeClosed(0,100).mapToObj(i->i+"%").toArray(String[]::new);
    public static void drawProgress(GuiGraphicsExtractor g,String mode,double fraction,int x,int y,int w,int h,boolean fuel,ThemeStyle style){
        fraction=Math.clamp(fraction,0,1);int color=ThemeStyle.argb(fuel?"E4B86C":style.accent,1);
        switch(mode){
            case "NATIVE"->{int n=(int)Math.ceil(fraction*(fuel?14:24));if(n>0)g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,fuel?NATIVE_FUEL:NATIVE_COOK,fuel?14:24,fuel?14:16,0,fuel?14-n:0,x,y+(fuel?14-n:0),fuel?14:n,fuel?n:16);}
            case "NUMERIC"->g.text(dev.hudinfo.theme.NativeTypography.font(),PERCENT_LABELS[(int)Math.round(fraction*100)],x,y+3,color,false);
            case "VERTICAL"->{g.fill(x,y,x+Math.min(8,w),y+h,0x99404040);g.fill(x,y+h-(int)Math.round(h*fraction),x+Math.min(8,w),y+h,color);}
            case "SEGMENTED"->{for(int i=0;i<5;i++)g.fill(x+i*w/5,y+3,x+(i+1)*w/5-1,y+Math.min(h,10),i<Math.ceil(fraction*5)?color:0x99404040);}
            default->{g.fill(x,y+3,x+w,y+Math.min(h,10),0x99404040);g.fill(x,y+3,x+(int)Math.round(w*fraction),y+Math.min(h,10),color);}
        }
    }
    private static final net.minecraft.resources.Identifier BREW_FUEL=net.minecraft.resources.Identifier.withDefaultNamespace("container/brewing_stand/fuel_length"),BREW_PROGRESS=net.minecraft.resources.Identifier.withDefaultNamespace("container/brewing_stand/brew_progress");
    public static void drawBrewingProgress(GuiGraphicsExtractor g,String mode,double brew,double fuel,int x,int y,ThemeStyle style){
        brew=Math.clamp(brew,0,1);fuel=Math.clamp(fuel,0,1);
        if(mode.equals("NATIVE")){
            int f=(int)Math.ceil(fuel*18),b=(int)Math.floor(brew*28);
            if(f>0)g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,BREW_FUEL,18,4,0,0,x+60,y+44,f,4);
            if(b>0)g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,BREW_PROGRESS,9,28,0,0,x+97,y+16,9,b);
        }else{
            drawProgress(g,mode,fuel,x+10,y+38,42,12,true,style);
            drawProgress(g,mode,brew,x+100,y+20,60,20,false,style);
        }
    }

    private static final Component[] BREWING_STATES=java.util.stream.IntStream.range(0,6).mapToObj(i->Component.translatable("hudinfo.gui3.brewing_state."+i)).toArray(Component[]::new);
    public static Component brewingStatusLabel(int state){return BREWING_STATES[Math.clamp(state,0,5)];}
    private Component brewingStatus;
    private int brewingStatusState=-1;private net.minecraft.locale.Language brewingStatusLanguage;private long brewingStatusResources=Long.MIN_VALUE;
    /** Presence and received menu progress only; the idle state does not invent a server refusal reason. */
    public int brewingState(){
        var s=screen.get();var mc=Minecraft.getInstance();
        if(s==null||!(s.getMenu() instanceof BrewingStandMenu b)||!dev.hudinfo.interaction.MenuInteraction.ready(mc,s))return 0;
        if(b.getBrewingTicks()>0)return 1;
        if(b.getSlot(3).getItem().isEmpty())return 2;
        if(b.getSlot(0).getItem().isEmpty()&&b.getSlot(1).getItem().isEmpty()&&b.getSlot(2).getItem().isEmpty())return 3;
        if(b.getFuel()<=0)return 4;
        return 5;
    }
    public Component brewingStatus(){
        int state=brewingState();var language=net.minecraft.locale.Language.getInstance();long resources=owner.resourceRevision();
        if(brewingStatus==null||brewingStatusState!=state||brewingStatusLanguage!=language||brewingStatusResources!=resources){
            brewingStatusState=state;brewingStatusLanguage=language;brewingStatusResources=resources;
            brewingStatus=Component.literal(dev.hudinfo.theme.NativeTypography.font().substrByWidth(brewingStatusLabel(state),156).getString());
        }
        return brewingStatus;
    }

    private static WeakReference<ContainerScreenAdapter> current=new WeakReference<>(null);
    private final WeakReference<AbstractContainerScreen<?>> screen;private final InventoryInfo owner;
    private long widgetGeometryRevision=-1; private List<Rect> layoutReservations=List.of();
    private final NativeWidgetAdapter widgets;private NativeWidgetLayout nativeWidgets; private final ContainerScreenAdapterRegistry.Adapter descriptor;private final ContainerDataSnapshot data=new ContainerDataSnapshot();
    private boolean presentationKeyHeld;private final EditBox search;private String category="all";private int categoryOffset,scroll;
    private JsonObject settings=new JsonObject();private InventoryOptions options=ContainerScreenOptions.read(null);
    private InventoryStudioOptions studio;private InventoryStudioLayout layout;private Rect nativeArea;private Rect compositionBounds;
    private List<InventoryCategory> categories=List.of();private int categoryRevision=-1; private List<SlotViewModel.Cell> overview=List.of();private List<InventoryPart> parts=List.of();private long occupied;
    private Map<Integer,SlotViewModel.Cell> cells=Map.of();private List<SlotViewModel> filtered=List.of();
    private long styleRevision = -1;
    private int slotColor=0xFF777777,inputColor=0xFF777777,resultColor=0xFF777777;
    private InventoryStudioLayout titleLayout;private long titleRevision=-1,titleResources=-1;private net.minecraft.locale.Language titleLanguage;private Component titleSource,titleText;private int titleOffset,headerReserve=-1;
    private Component headerCount, headerDetail;
    private List<net.minecraft.util.FormattedCharSequence> titleLines;
    private dev.hudinfo.ui.StudioTooltipPositioner titleTip;
    private long countRevision=-1, lastOccupied=-1, progressPercent=-1;
    private final EnumMap<InventoryPart,ThemeStyle> styles=new EnumMap<>(InventoryPart.class);
    private int[] slotGeometry=new int[0];private long revision=-1,builds,filterBuilds;private int width,height,left,top;private boolean dirty=true,closed,custom,book;private boolean implicitExtendedWorkspace;
    private MouseButtonInfo quickCraftPress;
    private int recipeEnd, hudStart, hudEnd;
    private AbstractContainerMenu pressedMenu;
    private List<Slot> pressedSlots=List.of();
    private Slot pressedSlot;
    private SlotViewModel.Cell pressedCell;
    private boolean showProgress;
    private record SearchHint(net.minecraft.client.gui.Font font, net.minecraft.locale.Language language,
                              long resources, int width, int guiScale, int guiWidth, int guiHeight,
                              List<net.minecraft.util.FormattedCharSequence> lines) {}
    private SearchHint searchHint;
    private Set<Integer> matchingSlots = Set.of();
    private int availableStacks;
    private net.minecraft.client.input.MouseButtonInfo ownedPress;private boolean holding,cancelled;private int state,container;private ItemStack cursor=ItemStack.EMPTY;private List<ItemStack> gesture=List.of();
    private final ContainerPresentationController presentation;private long presentationEpoch=-1;private JsonObject baseSettings;
    private NativeSurface.SearchInk searchInk;
    public ContainerScreenAdapter(AbstractContainerScreen<?> s,InventoryInfo owner,ContainerScreenAdapterRegistry.Adapter descriptor){this.screen=new WeakReference<>(s);this.owner=owner;this.descriptor=descriptor;widgets=new NativeWidgetAdapter(this,descriptor);presentation=new ContainerPresentationController(this,owner);current=new WeakReference<>(this);search=new EditBox(dev.hudinfo.theme.NativeTypography.font(),0,0,140,16,Component.translatable("hudinfo.inventory.search"));search.setMaxLength(128);search.setHint(Component.translatable("hudinfo.inventory.search"));search.setResponder(v->{owner.rememberSearch(this.screen.get(),v);viewChanged();});}
    public NativeWidgetAdapter widgets(){return widgets;}public NativeWidgetLayout nativeWidgets(){return custom&&layout!=null?nativeWidgets:null;}public int left(){return left;}public int top(){return top;}public long revision(){return owner.revision(id());}public AbstractContainerScreen<?> screen(){return screen.get();}
    public static ContainerScreenAdapter get(Object s){var a=current.get();return a!=null&&a.live()&&(a.extended()||a.holding()||a.widgets().gesture()||a.presentation.supported())&&a.screen.get()==s?a:null;}
    public ContainerPresentationController presentation(){return presentation;}
    public void nativeFallback(){presentation.suspend();custom=false;nativeWidgets=null;layout=null;cells=Map.of();overview=List.of();parts=List.of();dirty=true;}
    public ThemeStyle presentationStyle(){var value=styles.get(InventoryPart.COUNTER);return value==null?owner.resolveStyle(owner.settings()):value;}
    public void presentationChanged(){if(screen.get()!=null)((InventoryScreenAccess)screen.get()).hudinfo$hoveredSlot(null);cancel();custom=false;nativeWidgets=null;layout=null;cells=Map.of();overview=List.of();dirty=true;revision=-1;search.setFocused(false);prepare();}
    public boolean widgetAt(double x,double y){return widgets.widgetAt(x,y)||presentation.widgetAt(x,y);}
    public boolean isScreen(Screen s){return !closed&&screen.get()==s;}public String id(){return descriptor.id();}public boolean custom(){return custom;}public boolean extended(){return layout!=null;}public long builds(){return builds;}public long indexBuilds(){return data.builds();}public long filterBuilds(){return filterBuilds;}public EditBox search(){return search;}public InventoryStudioLayout layout(){return layout;}public Map<Integer,SlotViewModel.Cell> cells(){return cells;}
    public boolean live(){var c=Minecraft.getInstance();var s=screen.get();return !closed&&s!=null&&c.gui.screen()==s&&c.player!=null&&c.player.containerMenu==s.getMenu()&&owner.containersAvailable();}
    public void bind(){var s=screen.get();presentation.bind();ScreenMouseEvents.allowMouseClick(s).register((v,e)->click(e));ScreenMouseEvents.allowMouseRelease(s).register((v,e)->!dev.hudinfo.protection.ProtectionControls.release(s,e));ScreenMouseEvents.allowMouseScroll(s).register((v,x,y,h,z)->scroll(x,y,z));ScreenKeyboardEvents.allowKeyPress(s).register((v,e)->key(e));ScreenKeyboardEvents.allowKeyRelease(s).register((v,e)->{if(owner.presentationKeyMatches(e))presentationKeyHeld=false;return true;});ScreenKeyboardEvents.allowCharType(s).register((v,e)->{if(owner.preview().ownsKeyboard()||!live()||layout==null||!search.isFocused())return true;search.charTyped(e);return false;});tick();}
    public void invalidate(){data.invalidate();viewChanged();revision=-1;}
    private void viewChanged(){cancel();dirty=true;scroll=0;}
    public void choose(String id){category=owner.categories().all().stream().anyMatch(c->c.id().equals(id))?id:"all";viewChanged();}
    private MouseButtonInfo activeMousePress() {
        return ((ContainerGestureMouseAccess)Minecraft.getInstance().mouseHandler).hudinfo$activeButton();
    }

    private void preserveQuickCraftRelease() {
        var oldScreen = screen.get();
        if (!holding || oldScreen == null) return;

        var input = (InventoryScreenAccess)oldScreen;
        if (input.hudinfo$quickCrafting()) {
            owner.capturePresentationRelease(input.hudinfo$quickCraftButton());
        } else if (quickCraftPress != null && quickCraftPress == activeMousePress()) {
            // A foreign drag can clear native quick-craft while its original press is still active.
            owner.capturePresentationRelease(quickCraftPress.button());
        }
    }
    public void close(){preserveQuickCraftRelease();quickCraftPress=null;cancel();presentation.close();widgets.finish();nativeWidgets=null;closed=true;slotGeometry=new int[0];overview=List.of();parts=List.of();cells=Map.of();filtered=List.of();data.clear();layout=null;search.setFocused(false);screen.clear();if(current.get()==this)current.clear();}
    private boolean known(){var s=screen.get();if(!descriptor.matches(s))return false;var m=s.getMenu();var player=Minecraft.getInstance().player;if(player==null)return false;for(int i=0;i<m.slots.size();i++){var slot=m.getSlot(i);if(slot.index!=i||!descriptor.standardPosition(i,slot.x,slot.y))return false;if(i>=descriptor.workSlots()){int index=i-descriptor.workSlots();if(slot.container!=player.getInventory()||slot.getContainerSlot()!=(index<27?index+9:index-27))return false;}}return true;}
    private boolean geometryChanged(){
        var slots=screen.get().getMenu().slots;boolean changed=slotGeometry.length!=slots.size()*4;
        if(changed)slotGeometry=new int[slots.size()*4];
        for(int i=0;i<slots.size();i++){var slot=slots.get(i);int n=i*4,index=slot.getContainerSlot();if(slotGeometry[n]!=slot.index||slotGeometry[n+1]!=slot.x||slotGeometry[n+2]!=slot.y||slotGeometry[n+3]!=index)changed=true;slotGeometry[n]=slot.index;slotGeometry[n+1]=slot.x;slotGeometry[n+2]=slot.y;slotGeometry[n+3]=index;}return changed;
    }
    private boolean compatibleShape(){if(descriptor.matches(screen.get()))return true;if(layout!=null||!data.rows().isEmpty()){cancel();custom=false;cells=Map.of();overview=List.of();parts=List.of();layout=null;data.clear();slotGeometry=new int[0];}dirty=true;return false;}
    public void tick(){
        if(!live())return;
        if(holding&&PresentationLease.completed(ownedPress,screen.get()))end();
        widgets.retireCompleted();
        // Do not copy or index a foreign menu shape, and do not keep cancelling native fallback gestures.
        if(!compatibleShape())return;
        if(geometryChanged()){cancel();if(nativeWidgets!=null||presentation.supported())custom=false;presentation.invalidate();dirty=true;}
        if(holding&&!safe()||widgets.gesture()&&!widgets.safe())cancel();
        if(data.update(screen.get().getMenu(),owner.categories())){occupied=data.rows().stream().limit(descriptor.workSlots()).filter(row->!row.stack().isEmpty()).count();dirty=true;}prepare();
    }
    public void prepareInput(){if((nativeWidgets!=null||presentation.active())&&geometryChanged()){cancel();custom=false;presentation.invalidate();dirty=true;}prepare();}
    // Keep the *applied* layout until release. The next prepare after end() compares
    // against that same snapshot, so even several HUD changes need no pending queue.
    private boolean deferHud(List<Rect> next,int start,int end) {
        if(!holding || pressedCell==null || !custom || widgets.gesture() || !safe()
                || dev.hudinfo.menu.MenuOwners.foreignUnknown(screen.get()))return false;
        // The caller checked the recipe and foreign owner counts. Never defer a
        // provider, child or native geometry change, even on the same menu.
        if(layoutReservations.size()-hudEnd!=next.size()-end)return false;
        for(int i=0;i<start;i++)if(!layoutReservations.get(i).equals(next.get(i)))return false;
        for(int i=end;i<next.size();i++)if(!layoutReservations.get(hudEnd+i-end).equals(next.get(i)))return false;
        // Quick craft can cross multiple cells. Do not defer a new obstruction
        // over any possible destination. Removing a HUD area cannot obscure one.
        for(int i=start;i<end;i++){
            Rect r=next.get(i);
            int k=hudStart;
            while(k<hudEnd&&!layoutReservations.get(k).equals(r))k++;
            if(k<hudEnd)continue;
            // Studio panel bounds exclude detached workstation slots. Match the
            // same half-open hit boxes as ContainerScreenMixin and native isHovering.
            for(Slot slot:pressedSlots){
                if(moved(slot)){
                    var cell=cell(slot);
                    if(cell!=null&&overlaps(r,cell.x(),cell.y(),cell.size())&&slot.isActive())return false;
                }else if(overlaps(r,left+slot.x-1,top+slot.y-1,18)&&nativeDragTarget(slot))return false;
            }
        }
        return true;
    }

    private static boolean overlaps(Rect r,int x,int y,int size){
        return r.x()<x+size&&r.x()+r.width()>x&&r.y()<y+size&&r.y()+r.height()>y;
    }

    // A drag from a moved player cell can also reach an untransformed work slot.
    private boolean nativeDragTarget(Slot slot){
        var input=(InventoryScreenAccess)screen.get();
        if(!input.hudinfo$quickCrafting()||!slot.isActive())return false;
        if(input.hudinfo$quickCraftSlots().contains(slot))return true;
        // Use the same remaining-count and creative fill rules as native mouseDragged.
        // Already selected cells must stay protected even when no new cell can join.
        return input.hudinfo$canAddQuickCraftSlot(slot,pressedMenu.getCarried());
    }

    public void prepare(){
        if(!live()||!compatibleShape()){if(presentation.supported())presentation.invalidate();return;}var s=screen.get();var a=(InventoryScreenAccess)s;
        boolean nextBook=s.children().stream().anyMatch(w->w instanceof RecipeBookComponent<?> r&&r.isVisible())&&!dev.hudinfo.inventory.recipe.RecipeBookAdapter.allowsCustom(s);
        if(data.rows().isEmpty()&&data.update(s.getMenu(),owner.categories()))dirty=true;
        var reservations=new java.util.ArrayList<Rect>(dev.hudinfo.recipe.RecipeViewer.reservedAreas());
        int recipes=reservations.size();
        reservations.addAll(dev.hudinfo.menu.MenuOwners.foreignAreas(s));
        int start=reservations.size();
        var client=dev.hudinfo.HudInfoClient.instance();
        if(client!=null&&Minecraft.getInstance().level!=null)ModeControlPlacement.appendGameplayHud(reservations,s,client);
        int end=reservations.size();
        for(var child:s.children())if(child!=search&&owner.preview().browser().knownEntryBounds(s,child)==null&&child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.visible&&!(child instanceof PresentationSwitchButton)&&!dev.hudinfo.nearby.NearbyPanel.owns(child))reservations.add(new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight()));
        boolean changed=revision!=owner.revision(id())||presentationEpoch!=presentation.epoch()
            ||categoryRevision!=owner.categories().revision()||width!=s.width||height!=s.height
            ||left!=a.hudinfo$left()||top!=a.hudinfo$top()||book!=nextBook;
        if(changed || recipes!=recipeEnd || start!=hudStart
                || ((end!=hudEnd || !layoutReservations.equals(reservations)) && !deferHud(reservations,start,end))){
            recipeEnd=recipes;hudStart=start;hudEnd=end;
            cancel();presentation.suspend();custom=false;layoutReservations=reservations;revision=owner.revision(id());width=s.width;height=s.height;left=a.hudinfo$left();top=a.hudinfo$top();book=nextBook;
            baseSettings=ContainerScreenOptions.effective(owner.settings().settings,id());presentation.prepare(baseSettings);presentationEpoch=presentation.epoch();settings=presentation.effective(baseSettings);showProgress=ContainerScreenOptions.showProgress(settings);options=ContainerScreenOptions.read(settings,id());if(!presentation.requested())studio=ContainerLayout.recommended(ContainerScreenOptions.studio(settings,id()),width,height,settings,id(),reservations);categoryRevision=owner.categories().revision();categories=owner.categories().all().stream().filter(c->!options.disabledCategories().contains(c.id())).toList();if(categories.stream().noneMatch(c->c.id().equals(category)))category="all";
            styleRevision=-1;dirty=true;
        }
        if (styleRevision != owner.styleRevision(id()) && (styles.isEmpty() || !holding && !widgets.gesture()
                && !presentation.mouseHeld() && s.getMenu().getCarried().isEmpty())) {
            styleRevision = owner.styleRevision(id());
            for (var part : InventoryPart.values()) {
                var module = new HudConfig.Module();
                var styleSettings = ContainerScreenOptions.effective(owner.settings().settings,id());
                try { module.themeOverride = ThemeId.valueOf(styleSettings.get("themeOverride").getAsString()); }
                catch (RuntimeException ignored) { /* Inherit global theme. */ }
                try { module.themeOverride = ThemeId.valueOf(styleSettings.getAsJsonObject("panelThemes").get(part.key()).getAsString()); }
                catch (RuntimeException ignored) { /* Inherit container theme. */ }
                var resolved=owner.resolveStyle(module);
                styles.put(part, ContainerScreenOptions.presentationActive(styleSettings,id())?ContainerPresentationOptions.style(styleSettings,resolved):resolved);
                if(part==InventoryPart.SEARCH)searchInk=NativeSurface.searchInk(styles.get(part),opacity());
                if(part==InventoryPart.GRID){
                    slotColor=ThemeStyle.argb(ContainerPresentationOptions.visual(styleSettings,"slotColor",styles.get(part)).getAsString(),opacity());
                    inputColor=ThemeStyle.argb(ContainerPresentationOptions.visual(styleSettings,"inputColor",styles.get(part)).getAsString(),opacity());
                    resultColor=ThemeStyle.argb(ContainerPresentationOptions.visual(styleSettings,"resultColor",styles.get(part)).getAsString(),opacity());
                }
            }
        }
        presentation.prepare(baseSettings);
        
        // Detached owners retain native coordinates for config-loaded legacy layouts too.
        if(ClientSortPresentationBridge.detachedOverlay()||presentation.requested()&&!presentation.ready()){if(holding||widgets.gesture())cancel();nativeFallback();return;}
        if(!presentation.requested()&&NativeWidgetOptions.section(settings)!=null){
            widgets.childrenChanged(s);
            // Presentation validation and the legacy layout observe the same fingerprint.
            // A revision lets each consumer invalidate even when the other observed it first.
            if(widgetGeometryRevision!=widgets.geometryRevision()){
                widgetGeometryRevision=widgets.geometryRevision();
                cancel();custom=false;dirty=true;
            }
        }
        if(presentation.active()&&presentation.mouseHeld()&&layout!=null)return;
        if(holding&&safe()||custom&&layout!=null&&!s.getMenu().getCarried().isEmpty())return;
        if(!dirty)return;dirty=false;builds++;presentation.suspend();custom=false;nativeWidgets=null;cells=Map.of();overview=List.of();parts=List.of();layout=null;nativeArea=new Rect(left,top,a.hudinfo$width(),a.hudinfo$height());
        if(options.mode()==InventoryOptions.Mode.VANILLA||book||!known()||!CreativeOptions.valid(settings)||a.hudinfo$width()!=176||a.hudinfo$height()!=descriptor.imageHeight())return;
        if(presentation.requested()){
            if(!presentation.ready())return;
            studio=presentation.preparedStudio();
        }
        var nextFilter=new ResourceFilterKey(data.builds(),options,category,search.getValue(),owner.categories().revision(),dev.hudinfo.HudInfoClient.instance().themes().resourceRevision());
        if(!nextFilter.equals(resourceFilterKey)){
        var source=data.rows().stream().filter(row->descriptor.storage()?row.menuSlotId()<descriptor.workSlots():row.menuSlotId()>=descriptor.workSlots()).filter(r->!r.stack().isEmpty()).toList();
        var results = InventoryFilter.apply(source, category, search.getValue(), options);
        filtered = results.rows();
        availableStacks = results.totalStacks();
        matchingSlots = InventoryFilter.active(category, search.getValue(), options.categories(), options.search())
            ? filtered.stream().map(SlotViewModel::menuSlotId).collect(java.util.stream.Collectors.toUnmodifiableSet())
            : Set.of();
        if(options.mode()==InventoryOptions.Mode.VANILLA_EXTENDED){filtered=InventoryFilter.resources(results,options.sort()).rows();availableStacks=filtered.size();}
        filterBuilds++;
        resourceFilterKey=nextFilter;}

        implicitExtendedWorkspace=false;
        InventoryStudioLayout solved;
        if (options.mode() == InventoryOptions.Mode.VANILLA_EXTENDED) {
            implicitExtendedWorkspace=ContainerScreenOptions.studio(settings,id()).equals(ContainerScreenOptions.defaults(id()));
            var extended = ContainerLayout.extended(id(), ContainerScreenOptions.studio(settings, id()), options, width, height, nativeArea, filtered.size(), layoutReservations);
            studio = extended.options();
            solved = extended.layout();
        } else {
            solved = presentation.requested()?presentation.candidate():ContainerLayout.solve(studio,width,height,dev.hudinfo.inventory.recipe.RecipeBookAdapter.allowsCustom(s)&&NativeWidgetOptions.read(settings,"surface").enabled()?new Rect(0,0,0,0):nativeArea,options);
        }
        if(!solved.valid())return;
        var nativePlan=options.mode()==InventoryOptions.Mode.CUSTOM_GRID&&options.interactive()?NativeWidgetLayout.solve(descriptor,settings,width,height,nativeArea,studio,solved,slotGeometry):null;if(nativePlan!=null&&(!nativePlan.valid()||!widgets.compatible(s,left,top)))return;
        layout=solved;int bx=Integer.MAX_VALUE,by=Integer.MAX_VALUE,br=0,bb=0;for(var part:layout.ordered(studio)){var box=layout.get(part);bx=Math.min(bx,box.x());by=Math.min(by,box.y());br=Math.max(br,box.x()+box.width());bb=Math.max(bb,box.y()+box.height());}compositionBounds=new Rect(bx-4,by-4,br-bx+8,bb-by+8);custom=options.mode()==InventoryOptions.Mode.CUSTOM_GRID&&options.interactive();
        if(custom&&(!ContainerLayout.fitsPlayer(studio,layout,InventoryPart.PREVIEW)||!ContainerLayout.fitsPlayer(studio,layout,InventoryPart.PINNED))){custom=false;}
        nativeWidgets=custom?nativePlan:null;var result=new LinkedHashMap<Integer,SlotViewModel.Cell>();
        if(custom){
            if(descriptor.storage()){var rows=InventoryFilter.nativeRows(data.rows(),0,descriptor.workSlots());grid(result,InventoryPart.GRID,rows,options.grid().columns(),Math.max(18,(int)Math.round(options.grid().cellSize()*studio.panel(InventoryPart.GRID).scale())),(int)Math.round(options.grid().spacing()*studio.panel(InventoryPart.GRID).scale()),scroll);}
            else if(nativeWidgets!=null){for(var box:nativeWidgets.slots().values()){var r=box.rect();put(result,data.rows().get(box.id()),r.x(),r.y(),r.width());}}else if(descriptor.moveWork())work(result);
            if(custom){player(result,InventoryPart.PREVIEW,descriptor.workSlots(),27);player(result,InventoryPart.PINNED,descriptor.workSlots()+27,9);}
        }
        cells=Map.copyOf(result);if(!presentation.requested()&&(nativeWidgets!=null||!custom||!descriptor.storage()&&!descriptor.moveWork())){var readOnly=new LinkedHashMap<Integer,SlotViewModel.Cell>();grid(readOnly,InventoryPart.GRID,filtered,options.grid().columns(),(int)Math.round(options.grid().cellSize()*studio.panel(InventoryPart.GRID).scale()),(int)Math.round(options.grid().spacing()*studio.panel(InventoryPart.GRID).scale()),scroll);overview=List.copyOf(readOnly.values());}parts=layout.ordered(studio).stream().filter(this::shown).toList();occupied=data.rows().stream().limit(descriptor.workSlots()).filter(row->!row.stack().isEmpty()).count();var r=layout.get(InventoryPart.SEARCH);var p=studio.panel(InventoryPart.SEARCH);search.setPosition(r.x()+p.padding(),r.y()+p.padding());search.setWidth(Math.max(20,(int)((r.width()-2*p.padding()-16)/p.scale())));search.setHint(Component.literal(dev.hudinfo.theme.NativeTypography.font().plainSubstrByWidth(Component.translatable("hudinfo.inventory.search").getString(),search.getWidth()-8)).withStyle(style->style.withColor(searchInk.hint()&0xFFFFFF).withoutShadow()));if(presentation.requested()&&!presentation.commit(cells)){custom=false;nativeWidgets=null;layout=null;cells=Map.of();parts=List.of();}
    }
    private void put(Map<Integer,SlotViewModel.Cell> out,SlotViewModel r,int x,int y,int size){var slot=screen.get().getMenu().getSlot(r.menuSlotId());out.put(r.menuSlotId(),new SlotViewModel.Cell(r,x,y,size,slot.isActive(),true,true));}
    private void player(Map<Integer,SlotViewModel.Cell> out,InventoryPart p,int start,int count){if(!studio.panel(p).visible())return;var source=data.rows().subList(start,start+count);List<SlotViewModel> rows=InventoryFilter.nativeRows(source,start,count);grid(out,p,rows,9,(int)Math.round(18*studio.panel(p).scale()),0,0);}
    private void grid(Map<Integer,SlotViewModel.Cell> out,InventoryPart p,List<SlotViewModel> rows,int columns,int cell,int gap,int offset){var r=layout.get(p);int pad=studio.panel(p).padding();columns=Math.max(1,Math.min(columns,(r.width()-2*pad+gap)/(cell+gap)));int visible=Math.max(1,(r.height()-2*pad-ContainerLayout.heading(studio)+gap)/(cell+gap));int max=Math.max(0,(rows.size()+columns-1)/columns-visible);offset=Math.clamp(offset,0,max);if(p==InventoryPart.GRID)scroll=offset;for(int i=offset*columns;i<rows.size()&&i<(offset+visible)*columns;i++)put(out,rows.get(i),r.x()+pad+(i%columns)*(cell+gap),r.y()+pad+ContainerLayout.heading(studio)+(i/columns-offset)*(cell+gap),cell);}
    private void work(Map<Integer,SlotViewModel.Cell> out){var r=layout.get(InventoryPart.GRID);var m=screen.get().getMenu();int minX=10000,minY=10000,maxX=0,maxY=0;for(int i=0;i<descriptor.workSlots();i++){var slot=m.getSlot(i);minX=Math.min(minX,slot.x);minY=Math.min(minY,slot.y);maxX=Math.max(maxX,slot.x+18);maxY=Math.max(maxY,slot.y+18);}double scale=studio.panel(InventoryPart.GRID).scale();int pad=studio.panel(InventoryPart.GRID).padding();if((maxX-minX)*scale>r.width()-2*pad||(maxY-minY)*scale>r.height()-2*pad-ContainerLayout.heading(studio)){custom=false;out.clear();return;}for(int i=0;i<descriptor.workSlots();i++){var slot=m.getSlot(i);put(out,data.rows().get(i),r.x()+pad+(int)Math.round((slot.x-minX)*scale),r.y()+pad+ContainerLayout.heading(studio)+(int)Math.round((slot.y-minY)*scale),(int)Math.round(18*scale));}}
    public boolean moved(Slot slot){if(!custom||slot==null)return false;return slot.index>=descriptor.workSlots()||descriptor.storage()||descriptor.moveWork()||nativeWidgets!=null;}
    public SlotViewModel.Cell cell(Slot slot){return slot==null?null:cells.get(slot.index);}
    public void transform(GuiGraphicsExtractor g,Slot slot){if(nativeWidgets!=null&&nativeWidgets.slots().containsKey(slot.index)){var box=nativeWidgets.slots().get(slot.index);g.pose().translate(box.rect().x()-left+box.scale(),box.rect().y()-top+box.scale()).scale(box.scale()).translate(-slot.x,-slot.y);return;}var b=cell(slot);float scale=(b.size()-4)/16f;g.pose().translate(b.x()-left+2,b.y()-top+2).scale(scale).translate(-slot.x,-slot.y);}
    public boolean occupiesPanel(Rect box){
        if(layout==null)return false;
        return parts.stream().anyMatch(part->box.intersects(layout.get(part)));
    }
    boolean occupiesSlot(Rect box){
        for(var cell:cells.values())if(box.intersects(new Rect(cell.x(),cell.y(),cell.size(),cell.size())))return true;
        return false;
    }
    boolean exactScreen() { return descriptor.matches(screen()); }
    boolean extendedBookBlocked() { return book; }
    String extendedFailure(JsonObject base) {
        var screen=screen();
        var access=(InventoryScreenAccess)screen;
        if(!descriptor.matches(screen)||!known()||!CreativeOptions.valid(base)
            ||access.hudinfo$width()!=176||access.hudinfo$height()!=descriptor.imageHeight())return "unknown_menu";
        var changed = base.deepCopy();
        changed.addProperty("inventoryMode", "VANILLA_EXTENDED");
        var style = ContainerScreenOptions.studio(changed, id());
        var bounds = new Rect(access.hudinfo$left(), access.hudinfo$top(), access.hudinfo$width(), access.hudinfo$height());
        // The implicit rail must avoid the same live HUD, recipe and foreign widgets as the final layout.
        return ContainerLayout.extended(id(), style, ContainerScreenOptions.read(changed,id()), screen.width,
            screen.height, bounds, descriptor.workSlots(), layoutReservations).layout().error();
    }
    public List<Rect> informationObstacles() {
        var boxes = new ArrayList<Rect>();
        if (layout != null) for (var part : parts) boxes.add(layout.get(part));
        if (nativeWidgets != null) {
            boxes.add(nativeWidgets.surface());
            nativeWidgets.slots().values().forEach(slot -> boxes.add(slot.rect()));
            boxes.addAll(nativeWidgets.groups().values());
        }
        return boxes;
    }

    public boolean contains(double x,double y){return presentation.ownControlAt(x,y)||layout!=null&&(nativeWidgets!=null&&nativeWidgets.contains(x,y)||parts.stream().anyMatch(p->p.interactive()&&layout.get(p).contains(x,y)));}
    public boolean retired(double x,double y){if(!custom||slotAt(x,y))return false;if(nativeWidgets!=null){if(slotAt(x,y)||widgets.surface(x,y)||contains(x,y))return false;if(nativeArea.contains(x,y))return true;}var m=screen.get().getMenu();for(var slot:m.slots)if(moved(slot)&&x>=left+slot.x-1&&x<left+slot.x+17&&y>=top+slot.y-1&&y<top+slot.y+17)return true;return false;}
    public boolean slotAt(double x,double y){return cells.values().stream().anyMatch(c->c.contains(x,y));}
    public dev.hudinfo.inventory.preview.PreviewTarget browserTarget(double x,double y){if(!live()||layout==null)return null;for(var c:cells.values())if(c.contains(x,y))return new dev.hudinfo.inventory.preview.PreviewTarget(dev.hudinfo.inventory.preview.PreviewTarget.Source.INVENTORY_GRID,screen.get().getMenu().containerId,c.menuSlotId(),new Rect(c.x(),c.y(),c.size(),c.size()));for(var c:overview)if(c.contains(x,y))return new dev.hudinfo.inventory.preview.PreviewTarget(dev.hudinfo.inventory.preview.PreviewTarget.Source.INVENTORY_GRID,screen.get().getMenu().containerId,c.item().menuSlotId(),new Rect(c.x(),c.y(),c.size(),c.size()));return null;}
    /** Actual owned labels/controls, shared with Nearby and Lock placement. Slot geometry is unchanged. */
    public List<Rect> labelAreas(){if(!presentation.active()||layout==null){var host=screen.get();if(host==null)return List.of();var nativeBox=(InventoryScreenAccess)host;return List.of(new Rect(nativeBox.hudinfo$left(),nativeBox.hudinfo$top(),nativeBox.hudinfo$width(),16),new Rect(nativeBox.hudinfo$left(),nativeBox.hudinfo$top()+nativeBox.hudinfo$height()-96,nativeBox.hudinfo$width(),14));}var out=new ArrayList<Rect>();for(var p:parts)if(shown(p)){var r=layout.get(p);out.add(new Rect(r.x(),r.y(),r.width(),Math.min(r.height(),p==InventoryPart.COUNTER||p==InventoryPart.SEARCH||p==InventoryPart.CATEGORIES||p==InventoryPart.SORT?r.height():14)));}if(nativeWidgets!=null)out.add(nativeWidgets.surface());return List.copyOf(out);}
    public List<Rect> browserReserved(){var result=new ArrayList<Rect>();if(layout!=null)for(var p:parts)result.add(layout.get(p));if(nativeWidgets!=null){result.add(nativeWidgets.surface());result.addAll(nativeWidgets.groups().values());}return List.copyOf(result);}
    /** Only an ArchUI-owned gesture may invalidate native input state. Stable fallback is inert. */
    public void cancel(){boolean owned=holding||widgets.gesture();widgets.cancel();if(holding)cancelled=true;var s=screen.get();if(owned&&s!=null){s.setDragging(false);var a=(InventoryScreenAccess)s;a.hudinfo$quickCrafting(false);a.hudinfo$quickCraftSlots().clear();a.hudinfo$doubleclick(false);a.hudinfo$skipRelease(widgets.gesture());a.hudinfo$lastClickSlot(null);}clearPress();}
    public void begin(Slot slot){
        ownedPress=PresentationLease.press();holding=true;cancelled=false;quickCraftPress=null;
        pressedMenu=screen.get().getMenu();
        pressedSlots=List.copyOf(pressedMenu.slots);
        pressedSlot=slot;
        pressedCell=moved(slot)?cell(slot):null;
        capture();
    }
    private void clearPress(){
        pressedMenu=null;pressedSlots=List.of();pressedSlot=null;pressedCell=null;
        gesture=List.of();cursor=ItemStack.EMPTY;
    }
    public boolean holding(){return holding;}
    public void afterPress() {
        if (!holding || cancelled) return;

        capture();
        var input = (InventoryScreenAccess)screen.get();
        if (input.hudinfo$quickCrafting()) {
            var press = activeMousePress();
            if (press != null && press.button() == input.hudinfo$quickCraftButton()) {
                quickCraftPress = press;
            }
        }
    }
    private void capture(){var m=screen.get().getMenu();container=m.containerId;state=m.getStateId();cursor=m.getCarried().copy();gesture=m.slots.stream().map(s->s.getItem().copy()).toList();}
    public boolean safe(){
        if(!holding)return true;
        if(cancelled||!live())return false;
        var m=screen.get().getMenu();
        if(m!=pressedMenu||m.containerId!=container||m.getStateId()!=state||m.slots.size()!=gesture.size()
                ||m.slots.size()!=pressedSlots.size()||!ItemStack.matches(cursor,m.getCarried()))return false;
        if(pressedCell!=null&&(!moved(pressedSlot)||cell(pressedSlot)!=pressedCell))return false;
        for(int i=0;i<gesture.size();i++){
            Slot slot=m.getSlot(i);
            if(slot!=pressedSlots.get(i)||!ItemStack.matches(gesture.get(i),slot.getItem()))return false;
        }
        return true;
    }
    public void end(){ownedPress=null;holding=false;cancelled=false;quickCraftPress=null;clearPress();}
    private boolean shown(InventoryPart p){return studio.panel(p).visible()&&(p!=InventoryPart.PREVIEW&&p!=InventoryPart.PINNED||custom)&&(p!=InventoryPart.SEARCH||options.search())&&(p!=InventoryPart.CATEGORIES||options.categories())&&(p!=InventoryPart.SORT||options.sorting())&&(p!=InventoryPart.COUNTER||options.count()||showProgress||presentation.requested());}
    public double presentationOpacity(){return opacity();}
    public Rect compositionBounds(){return presentation.active()?compositionBounds:null;}
    public void backgroundsRoot(GuiGraphicsExtractor g){g.pose().pushMatrix();try{g.pose().translate(left,top);backgrounds(g);}finally{g.pose().popMatrix();}}
    private record ResourceFilterKey(long revision,InventoryOptions options,String category,String query,int catalog,long resources){}
    private ResourceFilterKey resourceFilterKey;
    private ItemStack cachedHeaderIcon;
    private ItemStack headerIcon(){if(cachedHeaderIcon!=null)return cachedHeaderIcon;return cachedHeaderIcon=new ItemStack(switch(id()){case "crafting"->net.minecraft.world.item.Items.CRAFTING_TABLE;case "furnace"->net.minecraft.world.item.Items.FURNACE;case "blast_furnace"->net.minecraft.world.item.Items.BLAST_FURNACE;case "smoker"->net.minecraft.world.item.Items.SMOKER;case "anvil"->net.minecraft.world.item.Items.ANVIL;case "brewing"->net.minecraft.world.item.Items.BREWING_STAND;case "stonecutter"->net.minecraft.world.item.Items.STONECUTTER;case "grindstone"->net.minecraft.world.item.Items.GRINDSTONE;case "smithing"->net.minecraft.world.item.Items.SMITHING_TABLE;case "loom"->net.minecraft.world.item.Items.LOOM;case "cartography"->net.minecraft.world.item.Items.CARTOGRAPHY_TABLE;case "enchanting"->net.minecraft.world.item.Items.ENCHANTING_TABLE;case "hopper"->net.minecraft.world.item.Items.HOPPER;case "dispenser"->net.minecraft.world.item.Items.DISPENSER;case "shulker"->net.minecraft.world.item.Items.SHULKER_BOX;default->net.minecraft.world.item.Items.CHEST;});}
    private Component counterText(){
        return counterText(layout!=null&&layout.get(InventoryPart.COUNTER).width()<140);
    }
    private Component counterText(boolean compact){
        var counter=Component.empty();
        if(options.count()){
            counter.append(compact?Component.literal(occupied+"/"+descriptor.workSlots()):Component.translatable("hudinfo.presentation.occupied_slots",occupied,descriptor.workSlots()));
            if(InventoryFilter.active(category,search.getValue(),options.categories(),options.search()))
                counter.append(" · ").append(compact?Component.translatable("hudinfo.inventory.matches_compact",filtered.size()):Component.translatable("hudinfo.inventory.matches_short",filtered.size(),availableStacks));
        }
        double progress=showProgress?progress():Double.NaN;
        if(Double.isFinite(progress))counter.append((options.count()?" · ":"")+Math.round(progress*100)+"%");
        return counter;
    }
    private void presentationLabels(GuiGraphicsExtractor g,int mx,int my){
        var title=layout.get(InventoryPart.COUNTER);
        var font=dev.hudinfo.theme.NativeTypography.font();
        var style=styles.get(InventoryPart.COUNTER);
        double scale=style.textScale*studio.panel(InventoryPart.COUNTER).scale();
        boolean inline=title.height()<=24;
        int reserved=presentation.titleReserved();
        double fraction=showProgress?progress():Double.NaN;
        long percent=Double.isFinite(fraction)?Math.round(fraction*100):-1;
        if(titleLayout!=layout||titleRevision!=styleRevision||titleSource!=screen.get().getTitle()
                ||headerReserve!=reserved||titleResources!=owner.resourceRevision()||titleLanguage!=net.minecraft.locale.Language.getInstance()
                ||countRevision!=filterBuilds||lastOccupied!=occupied||progressPercent!=percent){
            headerReserve=reserved;titleResources=owner.resourceRevision();titleLanguage=net.minecraft.locale.Language.getInstance();
            titleLayout=layout;titleRevision=styleRevision;titleSource=screen.get().getTitle();
            countRevision=filterBuilds;lastOccupied=occupied;progressPercent=percent;
            var displayTitle=titleSource.getString().isBlank()?Component.translatable("hudinfo.containers.type."+id()):titleSource;
            int room=Math.max(0,title.width()-32-reserved);
            int needed=(int)Math.ceil(font.width(displayTitle)*scale);
            var full=counterText(false);
            headerCount=full;
            int gap=inline&&!full.getString().isEmpty()?6:0;
            if(inline&&gap!=0&&needed+font.width(full)+gap>room)headerCount=counterText(true);
            if(inline&&font.width(headerCount)+gap>room)headerCount=Component.empty();
            int counterWidth=inline&&!headerCount.getString().isEmpty()?font.width(headerCount)+gap:0;
            int fit=Math.max(0,(int)((room-counterWidth)/scale));
            boolean cut=font.width(displayTitle)>fit;
            titleText=cut?Component.literal(fit>=font.width("…")?font.substrByWidth(displayTitle,fit-font.width("…")).getString()+"…":"")
                    :Component.literal(displayTitle.getString());
            headerDetail=cut||headerCount!=full?Component.empty().append(displayTitle).append(full.getString().isEmpty()?"":" · ").append(full):null;
            titleLines=null;
            String align=ContainerPresentationOptions.visual(settings,"titleAlign",style).getAsString();
            int spare=Math.max(0,room-counterWidth-(int)Math.ceil(font.width(titleText)*scale));
            titleOffset=align.equals("CENTER")?spare/2:align.equals("END")?spare:0;
        }
        if(headerDetail!=null&&title.contains(mx,my)&&mx<title.x()+title.width()-reserved){
            if(titleLines==null){
                var host=screen.get();
                var lines=font.split(headerDetail,Math.max(48,Math.min(256,host.width-32)));
                int limit=Math.max(2,(host.height-title.height()-24)/10);
                if(lines.size()>limit){
                    titleLines=new ArrayList<>(lines.subList(0,limit-1));
                    titleLines.add(Component.literal("…").getVisualOrderText());
                }else titleLines=lines;
                titleTip=new dev.hudinfo.ui.StudioTooltipPositioner(new net.minecraft.client.gui.navigation.ScreenRectangle(title.x(),title.y(),title.width(),title.height()));
            }
            g.setTooltipForNextFrame(font,titleLines,titleTip,mx,my,false);
        }
        g.item(headerIcon(),title.x()+6,title.y()+(title.height()<=24?2:7));
        g.pose().pushMatrix();try{g.pose().translate(title.x()+28+titleOffset,title.y()+3).scale((float)scale);g.text(font,titleText,0,0,ThemeStyle.argb(style.text,opacity()*style.textOpacity),style.textShadow);}finally{g.pose().popMatrix();}
        for(var part:List.of(InventoryPart.GRID,InventoryPart.PREVIEW,InventoryPart.PINNED,InventoryPart.ITEM_INFO))text(g,part,Component.translatable(part==InventoryPart.GRID&&!descriptor.storage()?"hudinfo.convergence.operation."+id():"hudinfo.presentation.part."+part.key()),layout.get(part).y()+1);
    }
    private boolean click(MouseButtonEvent event){if(dev.hudinfo.protection.ProtectionControls.press(screen.get(),event))return false;if(presentation.handleClick(event))return false;if(owner.preview().ownsPointer(event.x(),event.y()))return true;var e=widgets.actual(event);if(!live())return true;prepare();if(presentation.foreignAt(e.x(),e.y())||widgets.surface(e.x(),e.y()) || !custom && layout != null && presentation.foreignOwnsPointer(e.x(),e.y())){search.setFocused(false);return true;}if(layout==null)return true;if(!contains(e.x(),e.y())){search.setFocused(false);return true;}if(custom&&slotAt(e.x(),e.y())){search.setFocused(false);return true;}cancel();if(e.button()!=InputConstants.MOUSE_BUTTON_LEFT)return false;var r=layout.get(InventoryPart.SEARCH);if(options.search()&&studio.panel(InventoryPart.SEARCH).visible()&&r.contains(e.x(),e.y())){dev.hudinfo.inventory.recipe.RecipeBookAdapter.ownSearch(screen.get());search.setFocused(true);if(e.x()>r.x()+r.width()-18)search.setValue("");else{double scale=studio.panel(InventoryPart.SEARCH).scale();search.mouseClicked(new MouseButtonEvent(search.getX()+(e.x()-search.getX())/scale,search.getY()+(e.y()-search.getY())/scale,new MouseButtonInfo(e.button(),e.modifiers())),false);}return false;}search.setFocused(false);if(options.categories()&&studio.panel(InventoryPart.CATEGORIES).visible()&&layout.get(InventoryPart.CATEGORIES).contains(e.x(),e.y())){var all=categories;int index=-1;for(int i=0;i<Math.min(categoryCount(),all.size());i++)if(categoryRect(i).contains(e.x(),e.y())){index=i;break;}int count=categoryCount();if(index>=0&&count==1){choose(all.get((InventoryCategory.index(all,category)+1)%all.size()).id());}else if(index==count-1&&all.size()>count){categoryOffset=(categoryOffset+Math.max(1,count-1))%all.size();}else if(index>=0&&index<count)choose(all.get((categoryOffset+index)%all.size()).id());return false;}if(options.sorting()&&studio.panel(InventoryPart.SORT).visible()&&layout.get(InventoryPart.SORT).contains(e.x(),e.y())){if(presentation.active()){search.setFocused(options.search());if(options.search())dev.hudinfo.inventory.recipe.RecipeBookAdapter.ownSearch(screen.get());}else owner.containerSorting(id(),InventoryOptions.Sort.values()[(options.sort().ordinal()+1)%InventoryOptions.Sort.values().length]);}return false;}
    private boolean scroll(double x,double y,double amount){if(presentation.active())return true;if(owner.preview().ownsPointer(x,y))return true;if(!live()||layout==null||!layout.get(InventoryPart.GRID).contains(x,y)||!custom&&presentation.foreignOwnsPointer(x,y))return true;cancel();scroll=Math.max(0,scroll-(int)Math.signum(amount));dirty=true;return false;}
    public boolean scrollView(double x,double y,double amount){return !scroll(x,y,amount);}
    private boolean key(KeyEvent e){if(owner.preview().ownsKeyboard())return true;if(presentation.supportsControl(id())&&owner.presentationKeyMatches(e)&&!search.isFocused()){if(!dev.hudinfo.inventory.interaction.ContainerInputPolicy.plain(e.modifiers()))return true;if(presentationKeyHeld)return false;if(presentation.requestToggle(false)){presentationKeyHeld=true;return false;}return true;}if(!live()||layout==null)return true;var c=Minecraft.getInstance();if(c.options.keyDebugModifier.matches(e)||c.options.keyDebugModifier.isDown()&&c.options.keyDebugReloadResourcePacks.matches(e))return true;if(!search.isFocused())return true;if(e.key()==InputConstants.KEY_ESCAPE)search.setFocused(false);else search.keyPressed(e);return false;}
    private int categorySize(){var r=layout.get(InventoryPart.CATEGORIES);int cross=options.direction()==InventoryOptions.Direction.VERTICAL?r.width():r.height();return Math.max(1,Math.min(Math.max(1,cross-8),Math.max(16,(int)Math.round(20*options.iconScale()*studio.panel(InventoryPart.CATEGORIES).scale()))));}
    private int categoryCount(){var r=layout.get(InventoryPart.CATEGORIES);return Math.max(1,(options.direction()==InventoryOptions.Direction.VERTICAL?r.height()-8:r.width()-8)/categorySize());}
    private Rect categoryRect(int i){var r=layout.get(InventoryPart.CATEGORIES);int n=categorySize();return new Rect(r.x()+4+(options.direction()==InventoryOptions.Direction.HORIZONTAL?i*n:0),r.y()+4+(options.direction()==InventoryOptions.Direction.VERTICAL?i*n:0),n,n);}
    public double progress(){var m=screen.get().getMenu();if(m instanceof AbstractFurnaceMenu f)return f.getBurnProgress();if(m instanceof BrewingStandMenu b)return b.getTotalBrewingTicks()>0?1-(double)b.getBrewingTicks()/b.getTotalBrewingTicks():Double.NaN;return Double.NaN;}
    public void decorateSlot(GuiGraphicsExtractor graphics, Slot slot, boolean hovered) {
        if (!presentation.active() || !slot.hasItem()) return;
        var style = styles.get(InventoryPart.GRID);
        if (style != null) {
            new HudPainter(graphics, dev.hudinfo.theme.NativeTypography.font(), style, opacity())
                .itemWell(slot.getItem(), slot.x, slot.y, hovered, matchingSlots.contains(slot.index));
        }
    }

    /** Called before native slot extraction, in the translated native pose. Never covers original artwork. */
    /** Trim empty visual space only; native geometry and saved panel positions stay unchanged. */
    private int paintHeight(InventoryPart part,Rect bounds){
        if(presentation.active()&&part==InventoryPart.GRID&&nativeWidgets!=null)return bounds.height();
        if(!presentation.active()||!(part==InventoryPart.GRID||part==InventoryPart.PREVIEW||part==InventoryPart.PINNED))return bounds.height();
        int bottom=bounds.y()+20;for(var cell:cells.values())if(bounds.contains(cell.x(),cell.y()))bottom=Math.max(bottom,cell.y()+cell.size()+4);
        return Math.min(bounds.height(),Math.max(24,bottom-bounds.y()));
    }
    private void roleLabels(GuiGraphicsExtractor g){if(!presentation.active()||nativeWidgets==null||nativeWidgets.scale()<.75||id().equals("anvil")||id().equals("enchanting"))return;var st=styles.get(InventoryPart.GRID);var font=dev.hudinfo.theme.NativeTypography.font();for(var entry:nativeWidgets.groups().entrySet()){String role=entry.getKey();if(role.equals("surface")||id().equals("loom")&&role.equals("output"))continue;var box=entry.getValue();boolean below=role.equals("fuel")&&!id().equals("brewing")||role.equals("bottles");double scale=Math.min(.7*nativeWidgets.scale(),st.textScale);var name=Component.translatable("hudinfo.convergence.role."+(role.equals("inputs")&&box.width()<30*nativeWidgets.scale()?"input":role));int y=below?box.y()+box.height()+2:box.y()-(int)Math.ceil(11*nativeWidgets.scale());g.pose().pushMatrix();try{g.pose().translate(box.x(),y).scale((float)scale);g.text(font,dev.hudinfo.hud.HudText.fit(font,name,Math.max(16,(int)(Math.max(box.width(),48*nativeWidgets.scale())/scale))),0,0,ThemeStyle.argb(st.text,opacity()*.7),false);}finally{g.pose().popMatrix();}}}
    public void backgrounds(GuiGraphicsExtractor g){if(!live()||layout==null)return;g.pose().pushMatrix();try{g.pose().translate(-left,-top);if((presentation.active()||implicitExtendedWorkspace)&&compositionBounds!=null){var st=styles.get(InventoryPart.GRID);var b=implicitExtendedWorkspace?new Rect(compositionBounds.x()+4,compositionBounds.y()+4,compositionBounds.width()-8,compositionBounds.height()-8):compositionBounds;NativeSurface.panel(g,b.x(),b.y(),b.width(),b.height(),ThemeStyle.argb(st.background,opacity()*st.backgroundOpacity),ThemeStyle.argb(st.border,opacity()*.5),ThemeStyle.argb(st.accent,opacity()),true);}for(var p:parts){if(p==InventoryPart.ITEM_INFO&&!presentation.active())continue;var r=layout.get(p);g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());if(implicitExtendedWorkspace){var st=styles.get(p);if(p==InventoryPart.GRID)NativeSurface.well(g,2,0,Math.max(1,r.width()-4),paintHeight(p,r),ThemeStyle.argb(st.background,opacity()*st.backgroundOpacity),ThemeStyle.argb(st.border,opacity()*.3),ThemeStyle.argb(st.accent,opacity()),false,false);else if(!st.background.equals(styles.get(InventoryPart.GRID).background))new HudPainter(g,dev.hudinfo.theme.NativeTypography.font(),st,opacity()).card(r.width(),paintHeight(p,r),false);else if(p==InventoryPart.COUNTER)g.fill(6,paintHeight(p,r)-1,r.width()-6,paintHeight(p,r),ThemeStyle.argb(st.border,opacity()*.35));}else if(presentation.active()){var st=styles.get(p);int fill=ThemeStyle.argb(st.background,opacity()*st.backgroundOpacity);NativeSurface.panel(g,0,0,r.width(),paintHeight(p,r),fill,p==InventoryPart.COUNTER?ThemeStyle.argb(st.border,opacity()*.65):0,ThemeStyle.argb(st.accent,opacity()),p==InventoryPart.COUNTER);if(p==InventoryPart.GRID||p==InventoryPart.PREVIEW||p==InventoryPart.PINNED){int header=Math.min(paintHeight(p,r),ContainerLayout.heading(studio));g.fill(4,2,r.width()-4,header,NativeSurface.mix(fill,ThemeStyle.argb(st.accent,opacity()),8));}}else new HudPainter(g,dev.hudinfo.theme.NativeTypography.font(),styles.get(p),opacity()).card(r.width(),paintHeight(p,r),p!=InventoryPart.COUNTER);}finally{g.pose().popMatrix();}}for(var c:cells.values()){var st=styles.get(InventoryPart.GRID);if(presentation.active())NativeSurface.well(g,c.x(),c.y(),c.size(),c.size(),ThemeStyle.argb(st.background,opacity()*st.backgroundOpacity),ThemeStyle.argb(st.border,opacity()*.7),ThemeStyle.argb(st.accent,opacity()),false,c.menuSlotId()<descriptor.workSlots()&&descriptor.role(c.menuSlotId())==ContainerScreenAdapterRegistry.Role.OUTPUT);else HudPainter.outline(g,c.x(),c.y(),c.size(),c.size(),0xFF777777);}roleLabels(g);if(presentation.active()&&nativeWidgets!=null&&java.util.Set.of("crafting","anvil","grindstone","smithing").contains(id())){var from=nativeWidgets.groups().get("inputs");var to=nativeWidgets.groups().get("output");if(from!=null&&to!=null&&to.x()-from.x()-from.width()>12*nativeWidgets.scale()){g.pose().pushMatrix();try{g.pose().translate((float)((from.x()+from.width()+to.x())/2.-6*nativeWidgets.scale()),(float)(to.y()+to.height()/2.-5*nativeWidgets.scale())).scale((float)nativeWidgets.scale());NativeGlyph.arrow(g,0,0,ThemeStyle.argb(styles.get(InventoryPart.GRID).accent,opacity()));}finally{g.pose().popMatrix();}}}}finally{g.pose().popMatrix();}}
    private double opacity() {
        var value = settings.get("opacity");
        if (value == null) return 1;
        try {
            return HudConfig.clamp(value.getAsDouble(), .15, 1, 1);
        } catch (RuntimeException ex) {
            return 1;
        }
    }
    private void text(GuiGraphicsExtractor g,InventoryPart p,Component value,int y){if(!shown(p))return;var r=layout.get(p);var font=dev.hudinfo.theme.NativeTypography.font();var st=styles.get(p);float scale=(float)(studio.panel(p).scale()*(presentation.active()&&(p==InventoryPart.GRID||p==InventoryPart.PREVIEW||p==InventoryPart.PINNED)?.75:1));g.pose().pushMatrix();try{g.pose().translate(r.x()+(presentation.active()&&p==InventoryPart.COUNTER?28:4),y).scale(scale);new HudPainter(g,font,st,opacity()).text(net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(value,(int)((r.width()-(presentation.active()&&p==InventoryPart.COUNTER?32:8))/(scale*st.textScale)))),0,0,false);}finally{g.pose().popMatrix();}}
    private void renderSort(GuiGraphicsExtractor g){
        var r=layout.get(InventoryPart.SORT);var font=dev.hudinfo.theme.NativeTypography.font();
        var value=Component.translatable("hudinfo.inventory.value."+options.sort().name().toLowerCase(Locale.ROOT));
        var caption=Component.translatable(presentation.active()?"hudinfo.inventory.native_filter":"hudinfo.inventory.sort.short",value);
        var style=styles.get(InventoryPart.SORT);
        float scale=(float)(studio.panel(InventoryPart.SORT).scale()*style.textScale);
        int available=Math.max(1,(int)((r.width()-8)/scale));
        if(font.width(caption)<=available){text(g,InventoryPart.SORT,caption,r.y()+4);return;}
        int lineHeight=dev.hudinfo.theme.NativeTypography.lineHeight(font);
        // The narrow tool beside categories needs both its role and current key.
        // Use the actual glyph height and give back the padding before shortening text.
        var lines=font.split(caption,available);
        if(lines.size()>1&&r.height()>=26){
            scale=Math.max(.85f,Math.min(scale,(r.height()-2f)/(2*lineHeight)));
            scale=Math.min(scale,(float)(studio.panel(InventoryPart.SORT).scale()*style.textScale));
            available=Math.max(1,(int)((r.width()-8)/scale));
            lines=font.split(caption,available);
        }
        int count=Math.min(lines.size(),(int)((r.height()-2)/(scale*lineHeight)));
        if(count<lines.size()){
            var shortTitle=presentation.active()?caption:value;
            text(g,InventoryPart.SORT,shortTitle,r.y()+Math.max(1,(r.height()-lineHeight)/2));
            return;
        }
        float top=(r.height()-count*lineHeight*scale)*.5f;
        g.pose().pushMatrix();
        try {
            g.pose().translate(r.x()+4,r.y()+Math.round(top)).scale(scale);
            for(int i=0;i<count;i++)g.text(font,lines.get(i),0,i*lineHeight,
                    ThemeStyle.argb(style.text,opacity()),style.textShadow);
        } finally { g.pose().popMatrix(); }
    }

    private void renderSearchHint(GuiGraphicsExtractor graphics, int y) {
        var part = InventoryPart.ITEM_INFO;
        if (!shown(part)) return;
        var bounds = layout.get(part);
        var font = dev.hudinfo.theme.NativeTypography.font();
        var style = styles.get(part);
        float scale = (float) studio.panel(part).scale();
        int width = (int) ((bounds.width() - 8) / (scale * style.textScale));
        int lineHeight = Math.max(1, (int) Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(font) * style.textScale));
        int rows = (int) ((bounds.y() + bounds.height() - y - 4) / (scale * lineHeight));
        if (width < 1 || rows < 1) return;

        var client = Minecraft.getInstance();
        var language = net.minecraft.locale.Language.getInstance();
        long resources = owner.resourceRevision();
        int guiScale = client.getWindow().getGuiScale();
        int guiWidth = client.getWindow().getGuiScaledWidth();
        int guiHeight = client.getWindow().getGuiScaledHeight();
        if (searchHint == null || searchHint.font() != font || searchHint.language() != language
                || searchHint.resources() != resources || searchHint.width() != width
                || searchHint.guiScale() != guiScale || searchHint.guiWidth() != guiWidth || searchHint.guiHeight() != guiHeight) {
            var lines = font.split(Component.translatable("hudinfo.presentation.search_hint"), width);
            searchHint = new SearchHint(font, language, resources, width, guiScale, guiWidth, guiHeight, lines);
        }
        var lines = searchHint.lines();
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(bounds.x() + 4, y).scale(scale);
            var painter = new HudPainter(graphics, font, style, opacity());
            for (int i = 0; i < Math.min(rows, lines.size()); i++) {
                painter.text(lines.get(i), 0, i * lineHeight, false);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    public void render(GuiGraphicsExtractor g,int mx,int my){if(!live())return;presentation.observeNativeFrame();if(layout==null)return;var c=Minecraft.getInstance();if(presentation.active())presentationLabels(g,mx,my);else for(var p:parts)if(p!=InventoryPart.SEARCH&&p!=InventoryPart.SORT&&p!=InventoryPart.CATEGORIES)text(g,p,p==InventoryPart.GRID?(custom&&nativeWidgets==null&&(descriptor.storage()||descriptor.moveWork())?screen.get().getTitle():options.mode()==InventoryOptions.Mode.VANILLA_EXTENDED&&options.count()?Component.translatable("hudinfo.inventory.readonly"):screen.get().getTitle().copy().append(" · ").append(Component.translatable("hudinfo.inventory.readonly"))):p==InventoryPart.COUNTER?screen.get().getTitle():Component.translatable(p==InventoryPart.COUNTER&&layout.get(p).width()<140?"hudinfo.containers.compact_counter":ContainerScreenOptions.label(p)),layout.get(p).y()+3);
        if(!presentation.active()&&(nativeWidgets!=null||!custom||!descriptor.storage()&&!descriptor.moveWork())){for(var v:overview){g.pose().pushMatrix();try{g.pose().translate(v.x()+2,v.y()+2).scale((v.size()-4)/16f);new HudPainter(g,dev.hudinfo.theme.NativeTypography.font(),styles.get(InventoryPart.GRID),opacity()).presentedItem(v.item().stack(),0,0,v.contains(mx,my),matchingSlots.contains(v.item().menuSlotId()));g.itemDecorations(Minecraft.getInstance().font,v.item().stack(),0,0);}finally{g.pose().popMatrix();}if(v.contains(mx,my))g.setTooltipForNextFrame(dev.hudinfo.theme.NativeTypography.font(),Screen.getTooltipFromItem(c,v.item().stack()),v.item().stack().getTooltipImage(),mx,my);}}
        if(options.search()&&studio.panel(InventoryPart.SEARCH).visible()){search.setBordered(false);double scale=studio.panel(InventoryPart.SEARCH).scale();g.pose().pushMatrix();try{g.pose().translate(search.getX(),search.getY()).scale((float)scale).translate(-search.getX(),-search.getY());NativeSurface.inputWell(g,search,styles.get(InventoryPart.SEARCH),opacity(),mx,my,searchInk);search.extractRenderState(g,mx,my,0);}finally{g.pose().popMatrix();}var r=layout.get(InventoryPart.SEARCH);g.text(dev.hudinfo.theme.NativeTypography.font(),"×",r.x()+r.width()-14,r.y()+7,searchInk.text(),false);}
        if(options.categories()&&studio.panel(InventoryPart.CATEGORIES).visible()){var clip=layout.get(InventoryPart.CATEGORIES);g.enableScissor(clip.x()+2,clip.y()+2,clip.x()+clip.width()-2,clip.y()+clip.height()-2);try{var cats=categories;int count=categoryCount();for(int i=0;i<Math.min(count,cats.size());i++){var cat=cats.get(count==1?InventoryCategory.index(cats,category):(categoryOffset+i)%cats.size());var r=categoryRect(i);if(count>1&&i==count-1&&cats.size()>count)g.text(dev.hudinfo.theme.NativeTypography.font(),"»",r.x()+3,r.y()+3,ThemeStyle.argb(styles.get(InventoryPart.CATEGORIES).text,opacity()),false);else{if(category.equals(cat.id()))g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),ThemeStyle.argb(styles.get(InventoryPart.CATEGORIES).accent,opacity()*.35));g.pose().pushMatrix();try{g.pose().translate(r.x()+2,r.y()+2).scale((r.width()-4)/16f);g.item(new ItemStack(cat.icon()),0,0);}finally{g.pose().popMatrix();}}if(r.contains(mx,my))g.setTooltipForNextFrame(cat.name(),mx,my);}}finally{g.disableScissor();}}
        if(options.sorting()&&studio.panel(InventoryPart.SORT).visible()){
            renderSort(g);
            if(layout.get(InventoryPart.SORT).contains(mx,my)){
                var hint=presentation.active()?Component.translatable("hudinfo.inventory.native_filter_help")
                        :Component.translatable("hudinfo.inventory.sort.short",Component.translatable(
                          "hudinfo.inventory.value."+options.sort().name().toLowerCase(Locale.ROOT)))
                            .append("\n").append(Component.translatable("hudinfo.inventory.sort.help"));
                g.setTooltipForNextFrame(dev.hudinfo.theme.NativeTypography.font().split(hint,Math.min(220,screen.get().width-24)),mx,my);
            }
        }
        double progress=showProgress?progress():Double.NaN;
        if(options.count() || Double.isFinite(progress)){
            var counter=presentation.active()&&layout.get(InventoryPart.COUNTER).height()<=24?headerCount:counterText();
            var head=layout.get(InventoryPart.COUNTER);if(head.height()<=24){var font=dev.hudinfo.theme.NativeTypography.font();g.text(font,counter,head.x()+head.width()-font.width(counter)-6-(presentation.active()?presentation.titleReserved():0),head.y()+5,ThemeStyle.argb(styles.get(InventoryPart.COUNTER).text,opacity()),false);}else text(g,InventoryPart.COUNTER,counter,head.y()+17);
        }
        int infoY = layout.get(InventoryPart.ITEM_INFO).y() + 17;
        if (presentation.active() && studio.panel(InventoryPart.ITEM_INFO).visible()) {
            var hovered = ((InventoryScreenAccess) screen.get()).hudinfo$hoveredSlot();
            if (hovered == null || hovered.getItem().isEmpty()) renderSearchHint(g, infoY);
            else {text(g,InventoryPart.ITEM_INFO,hovered.getItem().getHoverName(),infoY);text(g,InventoryPart.ITEM_INFO,Component.translatable("hudinfo.preview.count",hovered.getItem().getCount()),infoY+12);}

        } else if(studio.panel(InventoryPart.ITEM_INFO).visible()) {
            text(g, InventoryPart.ITEM_INFO, Component.translatable(descriptor.storage()
                ? "hudinfo.containers.visual_only" : "hudinfo.containers.native_widgets"), infoY);
        }
    }
}

