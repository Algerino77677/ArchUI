package dev.hudinfo.inventory;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.studio.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.theme.*;
import java.lang.ref.WeakReference;
import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;

/** Owns panel input before native outside-slot handling; delegates mutations to the native input adapter. */
public final class InventoryScreenAdapter {
    private final WeakReference<InventoryScreen> screen;
    private final InventoryInfo owner;
    private final EditBox search;
    private final InventoryInputAdapter input;
    private final SurvivalPresentation presentation;
    private boolean presentationKeyHeld;
    public SurvivalPresentation presentation(){return presentation;}
    public void presentationGeometryChanged(){layoutBuilds++;var s=screen.get();if(s!=null)((InventoryScreenAccess)s).hudinfo$hoveredSlot(null);}
    public void presentationChanged(){survivalSearchRevision=-1;presentationGeometryChanged();input.cancel();nativeSlots.cancel();positionKey=null;geometryDirty=true;dirty=true;search.setFocused(false);}
    public InventoryScreen screen(){return screen.get();}
    private final NativeSlotAdapter nativeSlots;
    public NativeSlotAdapter nativeSlots(){return nativeSlots;}
    public void prepareNative(){position();nativeSlots.update();}
    private List<SlotViewModel> displayRows=List.of();
    private List<SlotViewModel.Cell> cells=List.of();
    private boolean custom,geometryDirty=true,reorder=true;
    private ItemStack lastCursor=ItemStack.EMPTY;
    private int lastState=-1,paddingX=4,paddingY=4,gap;
    private int hintWidth=-1;private net.minecraft.locale.Language hintLanguage;private long hintResources=-1;
    private Rect survivalSearchArea;
    private Set<Integer> survivalSearchMatches = Set.of();
    private Component survivalSearchSummary = Component.empty();
    private String survivalQuery = "";
    private long survivalSearchRevision = -1;
    private InventoryOptions survivalOptions;
    private InventoryOptions.Sort survivalSort;
    private List<SlotViewModel> survivalRows = List.of();
    private List<InventoryCategory> survivalCategories = List.of();
    private int survivalOffset;
    private boolean survivalCategoryOpen;private int survivalCategoryCursor;private Rect survivalCategoryPopup;
    private List<ItemStack> survivalCategoryIcons=List.of();
    private static final int RESULT_TOP = 31;
    private static final int ROW_HEIGHT = 18;
    private static final int LIST_TOP = 58;
    public List<SlotViewModel> survivalResults() { return survivalRows; }
    private InventoryOptions options;
    private InventoryLayout layout=new InventoryLayout(0,0,0,0,20);
    private InventoryFilter.Results results=new InventoryFilter.Results(List.of(),0,0);
    private Component catalogSummary=Component.empty();
    private Map<Integer,PortableResources.Entry> origins=Map.of();
    private List<Component> matchingSources=List.of();
    private final PortableResources portable=new PortableResources();
    private boolean lastContentsIncluded=true;
    private List<Component> portableDetails=List.of();
    private static final Component CONTENTS_LABEL=Component.translatable("hudinfo.inventory.portable.toggle");
    public PortableResources portable(){return portable;}

    private List<InventoryCategory> categories=List.of();
    private String category="all";
    private boolean dirty=true,closed,panelGesture;
    private int categoryOffset,scroll,gridX,gridY,columns=1,visibleRows=1,categorySize=20,categoryVisible=1;
    private long filterRuns;
    private int categoryRevision=-1;
    private InventoryStudioOptions studioOptions=InventoryStudioOptions.read(null);
    private InventoryStudioLayout studioLayout;
    private boolean studioActive,studioDataValid=true;
    private long studioRevision=-1,layoutBuilds;
    private SlotViewModel information;
    private PositionKey positionKey;
    private record PositionKey(int w,int h,int x,int y,int nw,int nh,boolean effects,boolean book,double scale,InventoryOptions options,long revision,long resources,int contentCount,List<Rect> reservations){}
    public boolean studio(){return studioActive;}
    public InventoryStudioLayout studioLayout(){return studioLayout;}
    public InventoryStudioOptions studioOptions(){return studioOptions;}
    public long layoutBuilds(){return layoutBuilds;}
    public Rect studioBounds(InventoryPart p){return studioActive&&studioOptions.panel(p).visible()?studioLayout.get(p):null;}
    public boolean presentationHasPanel() { return layout.visible(); }
    public List<Rect> panelAreas(){if(studioActive)return studioLayout.ordered(studioOptions).stream().filter(p->!p.preview()).map(studioLayout::get).toList();return layout.visible()?List.of(new Rect(layout.x(),layout.y(),layout.width(),layout.height())):List.of();}
    public List<Rect> reservedAreas(){var result=new ArrayList<Rect>();if(presentation.active())result.add(presentation.plan().bounds());else{result.addAll(panelAreas());result.addAll(nativeSlots.reserved());}var button=presentation.controlBounds();if(button!=null)result.add(button);if(presentation.active()&&survivalSearchArea!=null)result.add(survivalSearchArea);var book=presentation.bookBounds();if(book!=null)result.add(book);var effects=presentation.nativeEffectsBounds();if(effects!=null)result.add(effects);return List.copyOf(result);}
    private boolean shown(InventoryPart p){return !studioActive||studioOptions.panel(p).visible();}
    private Rect region(InventoryPart p){return studioLayout.get(p);}
    public InventoryScreenAdapter(InventoryScreen screen,InventoryInfo owner){
        this.screen=new WeakReference<>(screen);this.owner=owner;
        input=new InventoryInputAdapter(screen);
        nativeSlots=new NativeSlotAdapter(screen,this,owner);
        presentation=new SurvivalPresentation(screen,this,owner);
        search=new EditBox(dev.hudinfo.theme.NativeTypography.font(),0,0,48,16,Component.translatable("hudinfo.inventory.search"));
        search.setMaxLength(128);search.setHint(Component.translatable("hudinfo.inventory.search"));search.setResponder(value->{owner.rememberSearch(this.screen.get(),value);viewChanged();});
    }
    public boolean isScreen(Screen value){return !closed && screen.get()==value;}
    public InventoryLayout layout(){return layout;}
    public InventoryFilter.Results results(){return results;}
    public long filterRuns(){return filterRuns;}
    public String category(){return category;}
    public EditBox search(){return search;}
    public int gridX(){return gridX;}
    public int gridY(){return gridY;}
    public List<SlotViewModel.Cell> cells(){return cells;}
    public InventoryInputAdapter input(){return input;}
    public boolean custom(){return custom;}
    public dev.hudinfo.inventory.preview.PreviewTarget previewTarget(double x,double y){
        if(!live() || !inside(x,y))return null;
        int id;dev.hudinfo.inventory.preview.PreviewLayout.Rect rect;
        if(custom){var cell=cellAt(x,y);if(cell==null)return null;id=cell.menuSlotId();rect=new dev.hudinfo.inventory.preview.PreviewLayout.Rect(cell.x(),cell.y(),cell.size(),cell.size());}
        else{
            if(x<gridX || y<gridY)return null;int col=(int)(x-gridX)/layout.cell(),row=(int)(y-gridY)/layout.cell();int index=(scroll+row)*columns+col;
            if(col>=columns || row>=visibleRows || index>=results.rows().size())return null;var projected=portable.entry(results.rows().get(index));if(projected!=null&&projected.hasContained())return null;id=results.rows().get(index).menuSlotId();rect=new dev.hudinfo.inventory.preview.PreviewLayout.Rect(gridX+col*layout.cell(),gridY+row*layout.cell(),layout.cell(),layout.cell());
        }
        return new dev.hudinfo.inventory.preview.PreviewTarget(dev.hudinfo.inventory.preview.PreviewTarget.Source.INVENTORY_GRID,screen.get().getMenu().containerId,id,rect);
    }
    public boolean interactive(){return custom && options.interactive() && owner.settings().layout.opacity>0;}
    public void choose(String id){category=categories.stream().anyMatch(c->c.id().equals(id))?id:"all";viewChanged();}
    private void viewChanged(){input.cancel();dirty=true;reorder=true;geometryDirty=true;hintWidth=-1;scroll=0;}
    public void invalidate(){presentation.invalidate();positionKey=null;viewChanged();}
    public void close(){portable.clear();origins=Map.of();matchingSources=List.of();closed=true;presentation.close();nativeSlots.close();input.close();lastCursor=ItemStack.EMPTY;information=null;studioLayout=null;studioActive=false;positionKey=null;cells=List.of();displayRows=List.of();search.setFocused(false);results=new InventoryFilter.Results(List.of(),0,0);categories=List.of();screen.clear();}
    public void bind(){
        var s=screen.get();if(s==null)return;presentation.bind();
        ScreenKeyboardEvents.allowKeyRelease(s).register((current,event)->{if(owner.presentationKeyMatches(event))presentationKeyHeld=false;return true;});
        ScreenMouseEvents.allowMouseClick(s).register((current,event)->allowClick(event));
        ScreenMouseEvents.allowMouseRelease(s).register((current,event)->allowRelease(event));
        ScreenMouseEvents.allowMouseDrag(s).register((current,event,dx,dy)->{
            if(knownModal())return true;
            if(!live())return true;
            if(panelGesture){if(interactive())input.drag(cellAt(event.x(),event.y()),event);return false;}
            if(inside(event.x(),event.y())){cancelGesture();return false;}return true;
        });
        ScreenMouseEvents.allowMouseScroll(s).register((current,x,y,h,v)->{
            if(survivalCategoryOpen){survivalCategoryCursor=Math.clamp(survivalCategoryCursor-(int)Math.signum(v),0,survivalCategories.size()-1);return false;}if(knownModal()||owner.preview().ownsPointer(x,y)||!live())return true;
            var resultsArea = survivalSearchArea;
            if (resultsArea != null && resultsArea.height() > 31 && resultsArea.contains(x,y) && presentation.safeSearchArea(resultsArea)) {
                survivalOffset = Math.clamp(survivalOffset - (int)Math.signum(v), 0, Math.max(0, survivalRows.size() - visibleSurvivalRows(resultsArea)));
                return false;
            }
            if(!inside(x,y))return true;
            input.cancel();scroll=Math.clamp(scroll-(int)Math.signum(v),0,maxScroll());geometryDirty=true;return false;
        });
        ScreenKeyboardEvents.allowKeyPress(s).register((current,event)->{
            if(knownModal())return true;
            if(survivalCategoryOpen){if(event.key()==InputConstants.KEY_ESCAPE||event.key()==InputConstants.KEY_TAB)survivalCategoryOpen=false;else if(event.key()==InputConstants.KEY_UP)survivalCategoryCursor=Math.max(0,survivalCategoryCursor-1);else if(event.key()==InputConstants.KEY_DOWN)survivalCategoryCursor=Math.min(survivalCategories.size()-1,survivalCategoryCursor+1);else if(event.key()==InputConstants.KEY_RETURN){chooseSurvivalCategory(survivalCategoryCursor);survivalCategoryOpen=false;}return false;}
            if(Minecraft.getInstance().options.keyDebugModifier.matches(event))return true;
            if(owner.presentationKeyMatches(event)&&!search.isFocused()){
                if(!dev.hudinfo.inventory.interaction.ContainerInputPolicy.plain(event.modifiers()))return true;
                if(presentationKeyHeld)return false;if(presentation.toggle(false)){presentationKeyHeld=true;return false;}return true;
            }
            if(!live())return true;
            if(event.key()==InputConstants.KEY_F3 || InputConstants.isKeyDown(InputConstants.KEY_F3))return true;
            if(!search.isFocused()){
                var c=Minecraft.getInstance();double x=c.mouseHandler.xpos()*current.width/c.getWindow().getWidth(),y=c.mouseHandler.ypos()*current.height/c.getWindow().getHeight();
                // Native hoveredSlot is frame-cached. Never let Q/F/number keys act on its stale value.
                boolean action=c.options.keyDrop.matches(event) || c.options.keySwapOffhand.matches(event) || c.options.keyPickItem.matches(event) || Arrays.stream(c.options.keyHotbarSlots).anyMatch(k->k.matches(event));
                if (action && survivalSearchArea != null && survivalSearchArea.contains(x,y)
                        && presentation.safeSearchArea(survivalSearchArea)) return false;
                if(inside(x,y) && action){
                    cancelGesture();
                    if(interactive()){
                        if(c.options.keySwapOffhand.matches(event))input.swap(cellAt(x,y),40);
                        else for(int i=0;i<9;i++)if(c.options.keyHotbarSlots[i].matches(event)){input.swap(cellAt(x,y),i);break;}
                        dirty=true;geometryDirty=true;
                    }
                    return false;
                }
                return true;
            }
            if(event.key()==InputConstants.KEY_ESCAPE){search.setFocused(false);return false;}
            search.keyPressed(event);return false;
        });
        ScreenKeyboardEvents.allowCharType(s).register((current,event)->{if(survivalCategoryOpen)return false;if(knownModal()||owner.preview().ownsKeyboard()||!live() || !search.isFocused() || presentation.engaged() && survivalSearchArea == null)return true;search.charTyped(event);return false;});
        tick();
    }
    private boolean knownModal(){return owner.preview().browser().ownsKnownInput(screen.get());}
    private boolean live(){return !closed && owner.available() && screen.get()!=null && Minecraft.getInstance().gui.screen()==screen.get();}
    private boolean activePart(InventoryPart p){return switch(p){case SEARCH->options.search();case CATEGORIES->options.categories();case SORT->options.sorting();case COUNTER->options.count();case ITEM_INFO->information!=null;default->true;};}
    private boolean inside(double x,double y){return !presentation.engaged()&&!presentation.vanilla()&&owner.settings().layout.opacity>0 && (studioActive?studioLayout.ordered(studioOptions).stream().anyMatch(p->!p.preview()&&activePart(p)&&region(p).contains(x,y)):layout.contains(x,y));}
    private void cancelGesture(){nativeSlots.cancel();var access=(InventoryScreenAccess)screen.get();access.hudinfo$quickCrafting(false);access.hudinfo$quickCraftSlots().clear();access.hudinfo$doubleclick(false);access.hudinfo$skipRelease(false);access.hudinfo$lastClickSlot(null);}
    public boolean allowClick(MouseButtonEvent event){if(knownModal())return true;if(survivalCategoryOpen){var box=survivalCategoryPopup;owner.captureModePress(screen.get(),event,box,ignored->presentation.active());if(event.button()==InputConstants.MOUSE_BUTTON_LEFT&&box.contains(event.x(),event.y()))chooseSurvivalCategory(Math.clamp(Math.max(0,survivalCategoryCursor-box.height()/18+1)+(int)(event.y()-box.y())/18,0,survivalCategories.size()-1));survivalCategoryOpen=false;return false;}if(dev.hudinfo.protection.ProtectionControls.press(screen.get(),event))return false;
        if(presentation.click(event))return false;
        if(owner.preview().ownsPointer(event.x(),event.y()))return true;
        if(presentation.engaged())return !pressSurvivalSearch(event);
        if(!live())return true;
        position();
        // Fabric can suppress the matching release after a cancelled press. A new native press
        // starts a new gesture, so a previous preview press must never consume its release.
        if(!inside(event.x(),event.y())){input.clear();panelGesture=false;search.setFocused(false);return true;}
        panelGesture=true;cancelGesture();nativeSlots.clearGesture();
        if(event.button()==InputConstants.MOUSE_BUTTON_LEFT && shown(InventoryPart.GRID)
                && hit(event.x(),event.y(),layout.x()+paddingX,layout.y()+paddingY,custom?12:layout.width()-2*paddingX,12)){
            owner.contentsIncluded(!owner.contentsIncluded());lastContentsIncluded=owner.contentsIncluded();viewChanged();return false;
        }

        var cell=cellAt(event.x(),event.y());
        if(interactive() && cell!=null){search.setFocused(false);input.press(cell,event);dirty=true;geometryDirty=true;return false;}
        input.cancel();
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT)return false;
        double x=event.x(),y=event.y();
        if(options.search() && shown(InventoryPart.SEARCH) && (studioActive?region(InventoryPart.SEARCH).contains(x,y):y>=search.getY() && y<search.getY()+search.getHeight())){
            dev.hudinfo.inventory.recipe.RecipeBookAdapter.ownSearch(screen.get());
            int right=studioActive?region(InventoryPart.SEARCH).x()+region(InventoryPart.SEARCH).width()-studioOptions.panel(InventoryPart.SEARCH).padding():layout.x()+layout.width()-paddingX;
            if(x>=right-15){search.setValue("");search.setFocused(true);}else{search.setFocused(true);if(studioActive){double scale=studioOptions.panel(InventoryPart.SEARCH).scale();event=new MouseButtonEvent(search.getX()+(x-search.getX())/scale,search.getY()+(y-search.getY())/scale,new MouseButtonInfo(event.button(),event.modifiers()));}search.mouseClicked(event,false);}return false;
        }
        search.setFocused(false);
        if(options.categories()&&shown(InventoryPart.CATEGORIES))for(int i=0;i<categoryVisible;i++){
            int cx=categoryX(i),cy=categoryY(i);
            if(hit(x,y,cx,cy,categorySize,categorySize)){
                if(categoryVisible==1){choose(categories.get((InventoryCategory.index(categories,category)+1)%categories.size()).id());}
                else if(categoryVisible>1 && i==categoryVisible-1 && categories.size()>categoryVisible){categoryOffset=(categoryOffset+Math.max(1,categoryVisible-1))%categories.size();}
                else choose(categories.get(categoryVisible==1?InventoryCategory.index(categories,category):(categoryOffset+i)%categories.size()).id());return false;
            }
        }
        if(options.sorting() && shown(InventoryPart.SORT) && (studioActive?region(InventoryPart.SORT).contains(x,y):hit(x,y,layout.x()+paddingX,sortY(),layout.width()-2*paddingX,14))){
            owner.sorting(InventoryOptions.Sort.values()[(options.sort().ordinal()+1)%InventoryOptions.Sort.values().length]);viewChanged();
        }
        return false;
    }
    public boolean allowRelease(MouseButtonEvent event){if(knownModal())return true;if(dev.hudinfo.protection.ProtectionControls.release(screen.get(),event))return false;if(presentation.engaged())return true;if(owner.preview().ownsPointer(event.x(),event.y()))return true;
        if(!live())return true;
        if(panelGesture || inside(event.x(),event.y())){
            if(input.holding()){input.release(interactive()?cellAt(event.x(),event.y()):null,event);dirty=true;geometryDirty=true;}
            panelGesture=false;search.mouseReleased(event);cancelGesture();nativeSlots.clearGesture();return false;
        }
        return true;
    }
    public void tick(){
        if(closed || screen.get()==null)return;
        presentation.prepare();
        if(presentation.engaged()||presentation.vanilla()){custom=false;studioActive=false;cells=List.of();layout=new InventoryLayout(0,0,0,0,20);nativeSlots.update();updateSurvivalSearch();return;}
        clearSurvivalSearch();
        input.tick();
        var next=presentation.effectiveOptions();
        if(!next.equals(options) || categoryRevision!=owner.categories().revision()){options=next;categoryRevision=owner.categories().revision();viewChanged();categories=owner.categories().all().stream().filter(c->!options.disabledCategories().contains(c.id())).toList();if(categories.stream().noneMatch(c->c.id().equals(category)))category="all";}
        position();
        var menu=screen.get().getMenu();
        if(lastState!=menu.getStateId()){lastState=menu.getStateId();geometryDirty=true;}
        if(!ItemStack.matches(lastCursor,menu.getCarried())){lastCursor=menu.getCarried().copy();dirty=true;geometryDirty=true;}
        if(owner.data().update(screen.get().getMenu(),owner.categories()))dirty=true;
        if(portable.update(owner.data(),owner.categories(),owner.preview().reader(),owner.resourceRevision())){dirty=true;geometryDirty=true;}
        if(lastContentsIncluded!=owner.contentsIncluded()){lastContentsIncluded=owner.contentsIncluded();viewChanged();}
        if(dirty){
            var view=portable.filter(owner.contentsIncluded(),category,search.getValue(),options,options.sort());
            results=view.results();
            catalogSummary=view.summary();portableDetails=view.details();origins=view.origins();filterRuns++;
            if(custom && results.rows().size()==1 && portable.entry(results.rows().getFirst()).hasContained())
                portableDetails=portable.entry(results.rows().getFirst()).tooltip();
            var nextRows=new ArrayList<SlotViewModel>();
            if(!custom)nextRows.addAll(results.rows());
            else {
                // Never pass summed counts or nested items to the slot input adapter.
                for(var row:owner.data().rows())
                    if(row.menuSlotId()>=9 && row.menuSlotId()<45 && view.matchingSlots().contains(row.menuSlotId()))nextRows.add(row);
                if(options.sorting())nextRows.sort(InventorySort.comparator(options.sort()));
                for(int id=9;id<Math.min(45,menu.slots.size());id++)if(menu.getSlot(id).getItem().isEmpty())nextRows.add(SlotViewModel.empty(id));
                // Keep visible identities stable while carrying an item; explicit view changes opt out.
                if(!lastCursor.isEmpty() && !reorder){var order=new HashMap<Integer,Integer>();for(int i=0;i<displayRows.size();i++)order.put(displayRows.get(i).menuSlotId(),i);nextRows.sort(Comparator.comparingInt(r->order.getOrDefault(r.menuSlotId(),Integer.MAX_VALUE)));}
            }
            displayRows=List.copyOf(nextRows);dirty=false;reorder=false;geometryDirty=true;scroll=Math.min(scroll,maxScroll());
        }
        if(!custom&&options.mode()==InventoryOptions.Mode.VANILLA_EXTENDED)position();
        if(geometryDirty)rebuildCells();
        nativeSlots.update();
        if(studioActive){var c=Minecraft.getInstance();double x=c.mouseHandler.xpos()*screen.get().width/c.getWindow().getWidth(),y=c.mouseHandler.ypos()*screen.get().height/c.getWindow().getHeight();var cell=cellAt(x,y);SlotViewModel nextInfo=cell==null?null:cell.item();
            if(nextInfo==null){for(var row:owner.data().rows()){var slot=menu.getSlot(row.menuSlotId());var r=nativeSlots.bounds(slot);if(r!=null&&r.contains(x,y)){nextInfo=row;break;}}}
            if(nextInfo!=null&&nextInfo.stack().isEmpty())nextInfo=null;
            if(nextInfo!=null||information==null||!region(InventoryPart.ITEM_INFO).contains(x,y))information=nextInfo;
        }else information=null;
    }
    public boolean survivalSearchMatches(int menuSlotId) {
        return survivalSearchArea != null && survivalSearchMatches.contains(menuSlotId);
    }

    private void clearSurvivalSearch() {
        if (survivalSearchArea == null) return;
        survivalSearchArea = null;survivalCategoryOpen=false;survivalCategoryPopup=null;
        survivalSearchMatches = Set.of();
        survivalRows = List.of();
        matchingSources = List.of();
        survivalOffset = 0;
        survivalSearchRevision = -1;
        search.setFocused(false);
    }

    private void updateSurvivalSearch() {
        var area = presentation.searchArea();
        if (area == null) {
            clearSurvivalSearch();
            return;
        }
        if (!area.equals(survivalSearchArea)) {
            survivalCategoryOpen=false;
            search.setPosition(area.x() + 3, area.y() + 2);
            search.setWidth(area.width() - (presentation.inventoryOptions().categories()?43:23));
            hintWidth = -1;
        }
        survivalSearchArea = area;
        updateHint();
        var inventory = owner.data();
        inventory.update(screen.get().getMenu(), owner.categories());
        boolean changed=portable.update(inventory,owner.categories(),owner.preview().reader(),owner.resourceRevision());
        if(changed || owner.contentsIncluded()!=lastContentsIncluded){
            lastContentsIncluded=owner.contentsIncluded();survivalSearchRevision=-1;
        }
        var currentOptions = presentation.inventoryOptions();
        if (!currentOptions.equals(survivalOptions)) {
            if (survivalOptions == null || survivalOptions.sort() != currentOptions.sort()) survivalSort = currentOptions.sort();
            survivalOptions = currentOptions;
            survivalCategories = owner.categories().all().stream().filter(c -> !currentOptions.disabledCategories().contains(c.id())).toList();
            if (survivalCategories.stream().noneMatch(c -> c.id().equals(category))) category = "all";
            survivalCategoryIcons=survivalCategories.stream().map(c->new ItemStack(c.icon())).toList();
            survivalSearchRevision = -1;
        }
        var text = search.getValue();
        if (portable.revision() == survivalSearchRevision && text.equals(survivalQuery)) return;
        survivalSearchRevision = portable.revision();
        survivalQuery = text;
        var view=portable.filter(lastContentsIncluded,category,text,currentOptions,survivalSort);
        results=view.results();
        survivalRows=results.rows();
        survivalOffset=0;
        survivalSearchMatches=InventoryFilter.active(category,text,currentOptions.categories(),currentOptions.search())
                ?view.matchingSlots():Set.of();
        survivalSearchSummary=view.summary();
        portableDetails=view.details();
        matchingSources=List.of();
        if(survivalRows.size()==1 && currentOptions.count()){
            var entry=portable.entry(survivalRows.getFirst());
            if(entry.hasContained()){
                var lines=new ArrayList<Component>();
                lines.add(Component.translatable("hudinfo.inventory.portable.direct",entry.direct()));
                for(var src:entry.markers()){
                    if(lines.size()>PortableResources.MAX_TOOLTIP_SOURCES)break;
                    lines.add(src.title().copy().append(" ×"+entry.from(src)));
                }
                matchingSources=List.copyOf(lines);
            }
        }
        filterRuns++;
    }

    private boolean pressSurvivalSearch(MouseButtonEvent event) {
        var area = survivalSearchArea;
        if (area == null || !area.contains(event.x(), event.y()) || !presentation.safeSearchArea(area)) {
            search.setFocused(false);
            return false;
        }
        boolean focus = event.button() == InputConstants.MOUSE_BUTTON_LEFT && presentation.searchFocusAllowed();
        owner.captureModePress(screen.get(), event, area, presentation::safeSearchArea);
        if (focus) {
            var options = presentation.inventoryOptions();
            double y = event.y() - area.y();
            double x = event.x() - area.x();
            if (area.height() > 31 && y >= 18) {
                search.setFocused(false);
                if(y>=RESULT_TOP && y<44){
                    owner.contentsIncluded(!owner.contentsIncluded());
                    survivalSearchRevision=-1;
                    updateSurvivalSearch();
                }else if (y < RESULT_TOP) {
                    if (x < 64 && options.categories()) {
openSurvivalCategories();
                    } else if (x >= 64 && options.sorting() && survivalSort != null) {
                        var values = InventoryOptions.Sort.values();
                        survivalSort = values[(survivalSort.ordinal() + 1) % values.length];
                        owner.sorting(survivalSort);
                    }
                    survivalSearchRevision = -1;
                }
                return true;
            }
            if(x>=area.width()-39&&x<area.width()-19&&options.categories()){openSurvivalCategories();return true;}
            if (x >= area.width() - 19) {
                search.setValue("");
                category = "all";
                survivalSearchRevision = -1;
                return true;
            }
            if (!options.search()) return true;
            dev.hudinfo.inventory.recipe.RecipeBookAdapter.ownSearch(screen.get());
            search.setFocused(true);
            search.mouseClicked(event, false);
        }
        return true;
    }

    private void openSurvivalCategories(){if(survivalCategories.isEmpty())return;survivalCategoryCursor=InventoryCategory.index(survivalCategories,category);int h=Math.min(survivalCategories.size()*18,screen.get().height-8);int y=Math.min(survivalSearchArea.y()+20,screen.get().height-h-4);survivalCategoryPopup=new Rect(survivalSearchArea.x(),Math.max(4,y),Math.max(126,survivalSearchArea.width()),h);survivalCategoryOpen=true;search.setFocused(false);}
    private void chooseSurvivalCategory(int index){category=survivalCategories.get(index).id();survivalSearchRevision=-1;updateSurvivalSearch();}
    private void categoryPopup(net.minecraft.client.gui.GuiGraphicsExtractor g,ThemeStyle style,int mx,int my){if(!survivalCategoryOpen||survivalCategoryPopup==null)return;var b=survivalCategoryPopup;double alpha=owner.settings().layout.opacity;NativeSurface.panel(g,b.x(),b.y(),b.width(),b.height(),ThemeStyle.argb(style.background,alpha),ThemeStyle.argb(style.border,alpha),ThemeStyle.argb(style.accent,alpha),true);int rows=Math.min(survivalCategories.size(),b.height()/18),first=Math.clamp(survivalCategoryCursor-rows+1,0,Math.max(0,survivalCategories.size()-rows));for(int row=0;row<rows;row++){int i=first+row,y=b.y()+row*18;boolean selected=survivalCategories.get(i).id().equals(category),hover=b.contains(mx,my)&&my>=y&&my<y+18;NativeSurface.button(g,b.x()+2,y,b.width()-4,18,style,alpha,hover||i==survivalCategoryCursor,selected,true);g.item(survivalCategoryIcons.get(i),b.x()+5,y+1);label(g,style,survivalCategories.get(i).name(),b.x()+25,y+4,b.width()-29,selected);}}

    private void renderSurvivalSearch(GuiGraphicsExtractor graphics, ThemeStyle style, int mouseX, int mouseY) {
        var area = survivalSearchArea;
        if (area == null || !presentation.safeSearchArea(area)) return;
        var font = dev.hudinfo.theme.NativeTypography.font();
        if(area.contains(mouseX,mouseY)&&mouseY>=area.y()+18&&mouseY<area.y()+RESULT_TOP)
            graphics.setTooltipForNextFrame(font.split(Component.translatable("hudinfo.inventory.native_filter_help"),Math.min(220,screen.get().width-24)),mouseX,mouseY);
        double opacity = owner.settings().layout.opacity;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(area.x(), area.y());
            NativeSurface.panel(graphics,0,0,area.width(),area.height(),ThemeStyle.argb(style.background,opacity*style.backgroundOpacity),ThemeStyle.argb(style.border,opacity*.4),ThemeStyle.argb(style.accent,opacity),false);
            search.setBordered(false);
        } finally {
            graphics.pose().popMatrix();
        }
        if (presentation.inventoryOptions().search()) NativeSurface.input(graphics,search,owner.style(InventoryPart.SEARCH),opacity,mouseX,mouseY);
        label(graphics, style, Component.literal("×"), area.x() + area.width() - 15, area.y() + 5, 12, false);
        if(presentation.inventoryOptions().categories()){if(mouseX>=area.x()+area.width()-39&&mouseX<area.x()+area.width()-19&&mouseY>=area.y()+2&&mouseY<area.y()+18)graphics.setTooltipForNextFrame(Component.translatable("hudinfo.studio.part.categories"),mouseX,mouseY);NativeSurface.button(graphics,area.x()+area.width()-39,area.y()+2,18,16,style,opacity,false,survivalCategoryOpen,true);NativeGlyph.grid(graphics,area.x()+area.width()-36,area.y()+5,ThemeStyle.argb(style.accent,opacity));}
        if (area.height() <= 31) {
            if (area.height()>24 && presentation.inventoryOptions().count()) label(graphics,owner.style(InventoryPart.COUNTER),survivalSearchSummary, area.x() + 4, area.y() + 20, area.width() - 8, false);
            categoryPopup(graphics,style,mouseX,mouseY);return;
        }
        if (survivalOptions != null && survivalOptions.categories()) {
            for (var categoryOption : survivalCategories) if (categoryOption.id().equals(category)) {
                label(graphics,owner.style(InventoryPart.CATEGORIES),categoryOption.name(), area.x() + 4, area.y() + 20, 60, true);
                if (area.contains(mouseX, mouseY) && mouseX < area.x() + 64 && mouseY >= area.y() + 18 && mouseY < area.y() + RESULT_TOP)
                    graphics.setTooltipForNextFrame(categoryOption.name(), mouseX, mouseY);
                break;
            }
        }
        if (survivalOptions != null && survivalOptions.sorting() && survivalSort != null) {
            var name = Component.translatable("hudinfo.inventory.value." + survivalSort.name().toLowerCase(Locale.ROOT));
            label(graphics,owner.style(InventoryPart.SORT),Component.literal("↕ ").append(name), area.x() + 65, area.y() + 20, 59, true);
            if (mouseX >= area.x() + 64 && area.contains(mouseX, mouseY) && mouseY >= area.y() + 18 && mouseY < area.y() + RESULT_TOP)
                graphics.setTooltipForNextFrame(Component.translatable("hudinfo.inventory.sort.short", name), mouseX, mouseY);
        }
        contentsBox(graphics,style,area.x()+4,area.y()+32,mouseX,mouseY,area.width()-8,false);
        if(presentation.inventoryOptions().count()){
            label(graphics,owner.style(InventoryPart.COUNTER),survivalSearchSummary,area.x()+4,area.y()+46,area.width()-8,false);
            if(hit(mouseX,mouseY,area.x(),area.y()+44,area.width(),13))
                graphics.setTooltipForNextFrame(font,portableDetails,Optional.empty(),mouseX,mouseY);
        }
        var painter = new HudPainter(graphics, font, style, opacity);
        int end = Math.min(survivalOffset + visibleSurvivalRows(area), survivalRows.size());
        for (int row = survivalOffset; row < end; row++) {
            var item = survivalRows.get(row);
            int y = area.y() + LIST_TOP + (row - survivalOffset) * ROW_HEIGHT;
            boolean hover = area.contains(mouseX, mouseY) && mouseY >= y && mouseY < y + ROW_HEIGHT;
            painter.presentedItem(item.stack(), area.x() + 4, y, hover, false);
            graphics.itemDecorations(Minecraft.getInstance().font, item.stack(), area.x() + 4, y, presentation.inventoryOptions().count() ? null : "");
            label(graphics, style, item.stack().getHoverName(), area.x() + 24, y + 4, area.width() - 28, false);
            var resource=portable.entry(item);
            if(hover && resource!=null)graphics.setTooltipForNextFrame(font,resource.tooltip(),Optional.empty(),mouseX,mouseY);
            else if(hover)graphics.setTooltipForNextFrame(font,item.stack(),mouseX,mouseY);
            if(resource!=null && resource.hasContained())
                graphics.outline(area.x()+3,y-1,18,18,ThemeStyle.argb(style.accent,opacity));
        }
        if(!matchingSources.isEmpty()){
            var info=owner.style(InventoryPart.ITEM_INFO);
            int y=area.y()+LIST_TOP+ROW_HEIGHT+2;
            int index=0;
            var entry=portable.entry(survivalRows.getFirst());
            for(var line:matchingSources){
                if(y+13>area.y()+area.height()-2)break;
                if(index>0){
                    graphics.pose().pushMatrix();
                    try{
                        graphics.pose().translate(area.x()+5,y).scale(.75f);
                        new HudPainter(graphics,font,info,opacity).presentedItem(entry.markers().get(index-1).icon(),0,0,false,false);
                    }finally{graphics.pose().popMatrix();}
                }
                label(graphics,info,line,area.x()+24,y+1,area.width()-28,index>0);
                if(hit(mouseX,mouseY,area.x(),y,area.width(),14))graphics.setTooltipForNextFrame(font,entry.tooltip(),Optional.empty(),mouseX,mouseY);
                y+=14;index++;
            }
        }
        categoryPopup(graphics,style,mouseX,mouseY);
    }

    private int visibleSurvivalRows(Rect area) { return Math.max(0, (area.height() - LIST_TOP) / ROW_HEIGHT); }

    private SlotViewModel.Cell cellAt(double x,double y){return cells.stream().filter(c->c.contains(x,y)).findFirst().orElse(null);}
    private void rebuildCells(){
        var s=screen.get();var c=Minecraft.getInstance();
        if(!custom || s==null || c.player==null || !layout.visible()){cells=List.of();geometryDirty=false;return;}
        var next=new ArrayList<SlotViewModel.Cell>();int start=scroll*columns,end=Math.min(displayRows.size(),start+columns*visibleRows);
        for(int i=start;i<end;i++){var row=displayRows.get(i);var slot=s.getMenu().getSlot(row.menuSlotId());next.add(new SlotViewModel.Cell(row,gridX+(i-start)%columns*(layout.cell()+gap),gridY+(i-start)/columns*(layout.cell()+gap),layout.cell(),slot.isActive(),slot.mayPickup(c.player),s.getMenu().getCarried().isEmpty() || slot.mayPlace(s.getMenu().getCarried())));}
        cells=List.copyOf(next);geometryDirty=false;
    }
    private List<Rect> implicitReservations(){
        var s=screen.get();if(s==null)return List.of();var out=new ArrayList<Rect>(dev.hudinfo.inventory.container.ModeControlPlacement.hudRegions(s));out.addAll(dev.hudinfo.recipe.RecipeViewer.reservedAreas());
        var frame=owner.preview().frame();if(frame!=null)out.add(frame.bounds());var card=owner.preview().card();if(card!=null)out.add(card.bounds());
        for(var child:s.children())if(child!=search&&owner.preview().browser().knownEntryBounds(s,child)==null&&child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.visible&&!(child instanceof dev.hudinfo.inventory.container.PresentationSwitchButton)&&!dev.hudinfo.nearby.NearbyPanel.owns(child))out.add(new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight()));
        return List.copyOf(out);
    }
    /** The mode admission and the actual implicit preview consume this same recommendation. */
    public InventoryLayout extendedLayout(){
        var s=screen.get();if(s==null)return new InventoryLayout(0,0,0,0,20);var a=(InventoryScreenAccess)s;
        var o=presentation.effectiveOptions().withMode(InventoryOptions.Mode.VANILLA_EXTENDED);
        boolean book=s.children().stream().anyMatch(v->v instanceof RecipeBookComponent<?> b&&b.isVisible())&&!dev.hudinfo.inventory.recipe.RecipeBookAdapter.allowsCustom(s);
        var base=InventoryLayout.fit(s.width,s.height,a.hudinfo$left(),a.hudinfo$width(),dev.hudinfo.inventory.InventoryInfo.effectsVisible(s),book,owner.settings().layout.scale);
        int cat=Math.min(28,Math.max(16,(int)Math.round(20*o.iconScale()))),columns=Math.max(1,(base.width()-8-(o.categories()&&o.direction()==InventoryOptions.Direction.VERTICAL?cat+2:0))/Math.max(1,base.cell()));
        int count=InventoryFilter.apply(portable.rows(owner.contentsIncluded()),category,search.getValue(),o).rows().size();
        int chrome=8+18+(o.search()?searchFlow():0)+(o.sorting()?16:0)+(o.categories()&&o.direction()==InventoryOptions.Direction.HORIZONTAL?cat+2:0)+(o.count()?16:0);
        int natural=chrome+Math.max(1,(count+columns-1)/columns)*base.cell();
        return InventoryLayout.fit(s.width,s.height,a.hudinfo$left(),a.hudinfo$width(),dev.hudinfo.inventory.InventoryInfo.effectsVisible(s),book,owner.settings().layout.scale,natural,implicitReservations(),chrome+base.cell());
    }

    private void position(){
        var s=screen.get();if(s==null)return;
        presentation.prepare();if(presentation.engaged()||presentation.vanilla()){custom=false;studioActive=false;cells=List.of();layout=new InventoryLayout(0,0,0,0,20);return;}
        if(options==null)return;
        boolean book=s.children().stream().anyMatch(w->w instanceof RecipeBookComponent<?> r && r.isVisible())&&!dev.hudinfo.inventory.recipe.RecipeBookAdapter.allowsCustom(s);
        var access=(InventoryScreenAccess)s;
        search.setHeight(options.mode()==InventoryOptions.Mode.VANILLA_EXTENDED?searchHeight():16);
        var key=new PositionKey(s.width,s.height,access.hudinfo$left(),access.hudinfo$top(),access.hudinfo$width(),access.hudinfo$height(),dev.hudinfo.inventory.InventoryInfo.effectsVisible(s),book,owner.settings().layout.scale,options,owner.revision("survival"),owner.resourceRevision(),displayRows.size(),implicitReservations());
        if(key.equals(positionKey))return;positionKey=key;layoutBuilds++;
        if(studioRevision!=owner.revision("survival")){studioRevision=owner.revision("survival");var settings=owner.settings().settings;var raw=InventoryStudioOptions.section(settings);studioOptions=InventoryStudioOptions.read(raw);studioDataValid=(!settings.has("inventoryStudio")||raw!=null)&&InventoryStudioOptions.validData(raw);input.cancel();geometryDirty=true;}
        boolean requested=(!studioDataValid||studioOptions.enabled())&&options.mode()==InventoryOptions.Mode.CUSTOM_GRID;
        boolean oldStudio=studioActive;studioActive=false;
        if(requested){var nativeBox=new Rect(access.hudinfo$left(),access.hudinfo$top(),access.hudinfo$width(),access.hudinfo$height());var blocked=dev.hudinfo.inventory.InventoryInfo.effectsVisible(s)?List.of(new Rect(nativeBox.x()+nativeBox.width(),nativeBox.y(),Math.max(0,s.width-nativeBox.x()-nativeBox.width()),s.height-nativeBox.y())):List.<Rect>of();studioLayout=InventoryStudioLayout.solve(studioOptions,s.width,s.height,nativeBox,blocked,options);studioActive=studioDataValid&&studioLayout.valid()&&!book;}
        if(studioActive){var r=region(InventoryPart.GRID);var p=studioOptions.panel(InventoryPart.GRID);var proposed=new InventoryLayout(r.x(),r.y(),r.width(),r.height(),Math.max(18,(int)Math.round(options.grid().cellSize()*p.scale())));
            if(!custom||!oldStudio||!layout.equals(proposed)){input.cancel();dirty=true;reorder=true;}custom=true;layout=proposed;geometryDirty=true;paddingX=paddingY=p.padding();gap=(int)Math.round(options.grid().spacing()*p.scale());gridX=r.x()+paddingX;gridY=r.y()+paddingY+14;
            columns=Math.max(1,Math.min(options.grid().columns(),(r.width()-2*paddingX+gap)/(layout.cell()+gap)));visibleRows=Math.max(1,(r.height()-2*paddingY-14+gap)/(layout.cell()+gap));
            var sr=region(InventoryPart.SEARCH);var sp=studioOptions.panel(InventoryPart.SEARCH);search.setX(sr.x()+sp.padding());search.setY(sr.y()+sp.padding());search.setWidth(Math.max(22,(int)((sr.width()-2*sp.padding()-16)/sp.scale())));updateHint();if(!shown(InventoryPart.SEARCH)||!options.search())search.setFocused(false);
            var cr=region(InventoryPart.CATEGORIES);var cp=studioOptions.panel(InventoryPart.CATEGORIES);categorySize=Math.max(14,(int)Math.round(20*cp.scale()*options.iconScale()));int extent=vertical()?cr.height():cr.width();categoryVisible=options.categories()&&shown(InventoryPart.CATEGORIES)?Math.max(1,Math.min(categories.size(),(extent-2*cp.padding())/categorySize)):0;scroll=Math.min(scroll,maxScroll());return;
        }
        if(oldStudio){input.cancel();dirty=true;reorder=true;geometryDirty=true;}
        var proposed=!requested&&options.mode()==InventoryOptions.Mode.CUSTOM_GRID?InventoryLayout.custom(s.width,s.height,access.hudinfo$left(),access.hudinfo$width(),dev.hudinfo.inventory.InventoryInfo.effectsVisible(s),book,owner.settings().layout.scale,options.grid()):null;
        boolean nextCustom=proposed!=null;
        if(proposed==null)proposed=options.mode()==InventoryOptions.Mode.VANILLA_EXTENDED?extendedLayout():InventoryLayout.fit(s.width,s.height,access.hudinfo$left(),access.hudinfo$width(),dev.hudinfo.inventory.InventoryInfo.effectsVisible(s),book,owner.settings().layout.scale);
        if(!proposed.equals(layout) || nextCustom!=custom){input.cancel();geometryDirty=true;cells=List.of();if(nextCustom!=custom){dirty=true;reorder=true;}custom=nextCustom;layout=proposed;}
        paddingX=custom?options.grid().paddingX():4;paddingY=custom?options.grid().paddingY():4;gap=custom?(int)Math.round(options.grid().spacing()*owner.settings().layout.scale):0;
        if(!layout.visible()){search.setFocused(false);return;}
        search.setX(layout.x()+paddingX);search.setY(layout.y()+paddingY+(custom?14:18));search.setWidth(Math.max(22,layout.width()-2*paddingX-16));
        updateHint();
        if(!options.search())search.setFocused(false);
        categorySize=Math.min(28,Math.max(16,(int)Math.round(20*options.iconScale())));
        categorySize=Math.min(categorySize,(layout.width()-2*paddingX)/2);
        boolean vertical=vertical();
        gridX=layout.x()+paddingX+(options.categories() && vertical?categorySize+2:0);
        gridY=sortY()+(options.sorting()?16:0)+(options.categories() && !vertical?categorySize+2:0);
        columns=Math.max(1,(layout.x()+layout.width()-paddingX-gridX+gap)/(layout.cell()+gap));
        if(custom)columns=Math.min(columns,options.grid().columns());
        visibleRows=Math.max(1,(layout.y()+layout.height()-12-paddingY-gridY+gap)/(layout.cell()+gap));
        categoryVisible=options.categories()?Math.max(2,Math.min(categories.size(),vertical?(layout.y()+layout.height()-16-paddingY-gridY)/categorySize:(layout.width()-2*paddingX)/categorySize)):0;
        scroll=Math.min(scroll,maxScroll());
    }
    private void updateHint(){if(hintWidth!=search.getWidth()||hintLanguage!=net.minecraft.locale.Language.getInstance()||hintResources!=owner.resourceRevision()){hintWidth=search.getWidth();hintLanguage=net.minecraft.locale.Language.getInstance();hintResources=owner.resourceRevision();search.setHint(Component.literal(dev.hudinfo.theme.NativeTypography.font().plainSubstrByWidth(Component.translatable("hudinfo.inventory.search").getString(),Math.max(0,hintWidth-8))));}}
    private boolean vertical(){return options.direction()==InventoryOptions.Direction.VERTICAL && (studioActive||layout.width()>=86 && layout.width()-2*paddingX>=categorySize+2+layout.cell());}
    private static int searchHeight(){return Math.max(16,dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font()));}
    private static int searchFlow(){return searchHeight()+8;}
    private int sortY(){return studioActive?region(InventoryPart.SORT).y()+studioOptions.panel(InventoryPart.SORT).padding():layout.y()+paddingY+(custom?14:18)+(options.search()?(custom?20:searchFlow()):0);}
    private int categoryX(int i){return (studioActive?region(InventoryPart.CATEGORIES).x()+studioOptions.panel(InventoryPart.CATEGORIES).padding():layout.x()+paddingX)+(vertical()?0:i*categorySize);}
    private int categoryY(int i){return (studioActive?region(InventoryPart.CATEGORIES).y()+studioOptions.panel(InventoryPart.CATEGORIES).padding():sortY()+(options.sorting()?16:0))+(vertical()?i*categorySize:0);}
    private int maxScroll(){return Math.max(0,((custom?displayRows.size():results.rows().size())+columns-1)/columns-visibleRows);}
    private static boolean hit(double x,double y,int bx,int by,int w,int h){return x>=bx && y>=by && x<bx+w && y<by+h;}
    private void label(GuiGraphicsExtractor g,ThemeStyle style,Component text,int x,int y,int maxWidth,boolean accent){
        var font=dev.hudinfo.theme.NativeTypography.font();
        double scale=Math.min(style.textScale,10.0/dev.hudinfo.theme.NativeTypography.lineHeight(font));
        var clipped=net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(text,(int)(maxWidth/scale)));
        g.pose().pushMatrix();try{g.pose().translate(x,y).scale((float)(scale/style.textScale));new HudPainter(g,font,style,owner.settings().layout.opacity).text(clipped,0,0,accent);}finally{g.pose().popMatrix();}
    }
    private void studioText(GuiGraphicsExtractor g,InventoryPart part,Component text,int x,int y,int width,boolean accent){
        double scale=studioOptions.panel(part).scale();var style=owner.style(part);var font=dev.hudinfo.theme.NativeTypography.font();var clipped=font.substrByWidth(text,Math.max(0,(int)(width/(scale*style.textScale))));
        g.pose().pushMatrix();try{g.pose().translate(x,y).scale((float)scale);new HudPainter(g,font,style,owner.settings().layout.opacity).text(net.minecraft.locale.Language.getInstance().getVisualOrder(clipped),0,0,accent);}finally{g.pose().popMatrix();}
    }
    private void slotDetails(GuiGraphicsExtractor g,SlotViewModel.Cell cell,int x,int y){
        var entry=origins.get(cell.menuSlotId());
        var font=NativeTypography.font();
        if(entry!=null && entry.hasContained() && entry.row().stack().getItem()==cell.item().stack().getItem())
            g.setTooltipForNextFrame(font,entry.tooltip(),Optional.empty(),x,y);
        else g.setTooltipForNextFrame(font,cell.item().stack(),x,y);
    }
    private void contentsBox(GuiGraphicsExtractor g,ThemeStyle style,int x,int y,int mx,int my,int width,boolean slots){
        int ink=ThemeStyle.argb(style.text,owner.settings().layout.opacity);
        g.outline(x,y+1,10,10,ink);
        if(owner.contentsIncluded()){g.fill(x+2,y+5,x+4,y+8,ink);g.fill(x+4,y+3,x+8,y+6,ink);}
        var title=slots?Component.translatable(interactive()?"hudinfo.inventory.interactive_title":"hudinfo.inventory.readonly"):CONTENTS_LABEL;
        label(g,style,title,x+14,y,Math.max(0,width-14),true);
        if(hit(mx,my,x,y,slots?12:width,12))
            g.setTooltipForNextFrame(CONTENTS_LABEL.copy().append(" · ").append(Component.translatable("hudinfo.inventory.portable.readonly")),mx,my);
        else if(slots && hit(mx,my,x+12,y,width-12,12))
            g.setTooltipForNextFrame(Component.translatable(interactive()?"hudinfo.inventory.interactive_help":"hudinfo.inventory.help"),mx,my);
    }
    private void renderStudio(GuiGraphicsExtractor g,int mx,int my){
        var font=dev.hudinfo.theme.NativeTypography.font();double opacity=owner.settings().layout.opacity;
        for(var part:studioLayout.ordered(studioOptions)){
            if(part.preview()||!activePart(part))continue;
            var r=region(part);var p=studioOptions.panel(part);var style=owner.style(part);int x=r.x()+p.padding(),y=r.y()+p.padding(),width=r.width()-2*p.padding();
            g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());new HudPainter(g,font,style,opacity).panel(r.width(),r.height());}finally{g.pose().popMatrix();}
            g.enableScissor(r.x(),r.y(),r.x()+r.width(),r.y()+r.height());try{switch(part){
                case GRID->{
                    contentsBox(g,style,x,y,mx,my,width,true);
                    for(var cell:cells){int cx=cell.x(),cy=cell.y(),size=cell.size();boolean hovered=cell.contains(mx,my)||input.selected(cell.menuSlotId());g.fill(cx,cy,cx+size,cy+size,ThemeStyle.argb(hovered?style.accent:style.border,opacity*(hovered?.4:.22)));
                        if(!cell.item().stack().isEmpty()){g.pose().pushMatrix();try{g.pose().translate(cx+2,cy+2).scale((size-4)/16f);new HudPainter(g,font,style,opacity*(cell.available()?1:.35)).presentedItem(cell.item().stack(),0,0,cell.contains(mx,my)||input.selected(cell.menuSlotId()),false);g.itemDecorations(font,cell.item().stack(),0,0,options.count()?null:"");}finally{g.pose().popMatrix();}}
                        if(cell.contains(mx,my)&&screen.get().getMenu().getCarried().isEmpty()){if(cell.item().stack().isEmpty())g.setTooltipForNextFrame(Component.translatable("hudinfo.inventory.empty_slot"),mx,my);else slotDetails(g,cell,mx,my);}
                    }
                }
                case SEARCH->{g.pose().pushMatrix();try{g.pose().translate(search.getX(),search.getY()).scale((float)p.scale()).translate(-search.getX(),-search.getY());NativeSurface.input(g,search,style,opacity,(int)(search.getX()+(mx-search.getX())/p.scale()),(int)(search.getY()+(my-search.getY())/p.scale()));}finally{g.pose().popMatrix();}label(g,style,Component.literal("×"),r.x()+r.width()-p.padding()-12,y+3,12,false);}
                case SORT->studioText(g,part,Component.translatable("hudinfo.inventory.sort.short",Component.translatable("hudinfo.inventory.value."+options.sort().name().toLowerCase(Locale.ROOT))),x,y,width,false);
                case CATEGORIES->{for(int i=0;i<categoryVisible;i++){int cx=categoryX(i),cy=categoryY(i);if(categoryVisible>1&&i==categoryVisible-1&&categories.size()>categoryVisible){label(g,style,Component.literal("»"),cx+3,cy+3,categorySize-4,true);if(hit(mx,my,cx,cy,categorySize,categorySize))g.setTooltipForNextFrame(Component.translatable("hudinfo.inventory.more_categories"),mx,my);continue;}var categoryValue=categories.get(categoryVisible==1?InventoryCategory.index(categories,category):(categoryOffset+i)%categories.size());if(category.equals(categoryValue.id()))g.fill(cx,cy,cx+categorySize-1,cy+categorySize-1,ThemeStyle.argb(style.accent,opacity*.35));g.pose().pushMatrix();try{g.pose().translate(cx+2,cy+2).scale((categorySize-4)/16f);new HudPainter(g,font,style,opacity).item(categoryValue.icon().getDefaultInstance(),0,0);}finally{g.pose().popMatrix();}if(hit(mx,my,cx,cy,categorySize,categorySize))g.setTooltipForNextFrame(categoryValue.name(),mx,my);}}
                case COUNTER->{studioText(g,part,catalogSummary.copy().append(maxScroll()>0?" ↕":""),x,y,width,false);if(r.contains(mx,my))g.setTooltipForNextFrame(font,portableDetails,Optional.empty(),mx,my);}
                case ITEM_INFO->{studioText(g,part,Component.literal(information.name()),x,y,width,true);int line=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(font)*p.scale()*style.textScale)+3;if(y+2*line<r.y()+r.height()-p.padding())studioText(g,part,Component.translatable("hudinfo.preview.count",information.count()),x,y+line,width,false);if(information.durability()>=0&&y+3*line<r.y()+r.height()-p.padding())studioText(g,part,Component.translatable("hudinfo.studio.durability",dev.hudinfo.equipment.Durability.displayPercent(information.durability())),x,y+2*line,width,false);}
                default->{}
            }}finally{g.disableScissor();}
        }
    }
    public void render(GuiGraphicsExtractor g,ThemeStyle style,int mx,int my){
        if(knownModal())return;
        presentation.observeNativeFrame();
        if (presentation.active() && live()) {
            renderSurvivalSearch(g, owner.style(InventoryPart.GRID), mx, my);
            return;
        }
        if(!live())return;if(!layout.visible() || owner.settings().layout.opacity<=0)return;
        if(studioActive){renderStudio(g,mx,my);return;}
        style=owner.style(InventoryPart.GRID);
        var font=dev.hudinfo.theme.NativeTypography.font();double opacity=owner.settings().layout.opacity;
        g.pose().pushMatrix();try{g.pose().translate(layout.x(),layout.y());new HudPainter(g,font,style,opacity).panel(layout.width(),layout.height());}finally{g.pose().popMatrix();}
        contentsBox(g,style,layout.x()+paddingX,layout.y()+paddingY,mx,my,layout.width()-2*paddingX,custom);
        if(options.search()){NativeSurface.input(g,search,owner.style(InventoryPart.SEARCH),opacity,mx,my);label(g,style,Component.literal("×"),layout.x()+layout.width()-paddingX-12,search.getY()+3,12,false);}
        if(options.sorting()){
            label(g,owner.style(InventoryPart.SORT),Component.translatable("hudinfo.inventory.sort.short",Component.translatable("hudinfo.inventory.value."+options.sort().name().toLowerCase(Locale.ROOT))),layout.x()+paddingX,sortY()+2,layout.width()-2*paddingX,false);
            if(hit(mx,my,layout.x()+paddingX,sortY(),layout.width()-2*paddingX,14))g.setTooltipForNextFrame(Component.translatable("hudinfo.inventory.sort.help"),mx,my);
        }
        for(int i=0;i<categoryVisible;i++){
            int x=categoryX(i),y=categoryY(i);
            if(categoryVisible>1 && i==categoryVisible-1 && categories.size()>categoryVisible){label(g,style,Component.literal("»"),x+3,y+3,categorySize-4,true);if(hit(mx,my,x,y,categorySize,categorySize))g.setTooltipForNextFrame(Component.translatable("hudinfo.inventory.more_categories"),mx,my);continue;}
            var c=categories.get(categoryVisible==1?InventoryCategory.index(categories,category):(categoryOffset+i)%categories.size());
            if(category.equals(c.id()))g.fill(x,y,x+categorySize-1,y+categorySize-1,ThemeStyle.argb(owner.style(InventoryPart.CATEGORIES).accent,opacity*.35));
            g.pose().pushMatrix();try{g.pose().translate(x+2,y+2).scale((categorySize-4)/16f);new HudPainter(g,font,style,opacity).item(c.icon().getDefaultInstance(),0,0);}finally{g.pose().popMatrix();}
            if(hit(mx,my,x,y,categorySize,categorySize))g.setTooltipForNextFrame(c.name(),mx,my);
        }
        if(custom)for(var cell:cells){
            int x=cell.x(),y=cell.y(),size=cell.size();boolean hovered=cell.contains(mx,my) || input.selected(cell.menuSlotId());
            g.fill(x,y,x+size,y+size,ThemeStyle.argb(hovered?style.accent:style.border,opacity*(hovered?.4:.22)));
            if(!cell.item().stack().isEmpty()){g.pose().pushMatrix();try{g.pose().translate(x+2,y+2).scale((size-4)/16f);new HudPainter(g,font,style,opacity*(cell.available()?1:.35)).presentedItem(cell.item().stack(),0,0,cell.contains(mx,my)||input.selected(cell.menuSlotId()),false);g.itemDecorations(font,cell.item().stack(),0,0,options.count()?null:"");}finally{g.pose().popMatrix();}}
            if(cell.contains(mx,my) && screen.get().getMenu().getCarried().isEmpty()){if(cell.item().stack().isEmpty())g.setTooltipForNextFrame(Component.translatable("hudinfo.inventory.empty_slot"),mx,my);else slotDetails(g,cell,mx,my);}
        }
        int start=scroll*columns,end=custom?start:Math.min(results.rows().size(),start+columns*visibleRows);
        for(int i=start;i<end;i++){
            var row=results.rows().get(i);int x=gridX+(i-start)%columns*layout.cell(),y=gridY+(i-start)/columns*layout.cell();
            // No recessed slot backgrounds: these are preview icons, not duplicate actionable slots.
            float itemScale=Math.min(layout.cell()-4,layout.x()+layout.width()-4-x)/16f;
            g.pose().pushMatrix();try{g.pose().translate(x+1,y+1).scale(itemScale);new HudPainter(g,font,style,opacity).presentedItem(row.stack(),0,0,hit(mx,my,x,y,layout.cell(),layout.cell()),InventoryFilter.active(category,search.getValue(),options.categories(),options.search()));g.itemDecorations(font,row.stack(),0,0,options.count()?null:"");}finally{g.pose().popMatrix();}
            var resource=portable.entry(row);
            if(resource!=null&&resource.hasContained()){
                g.outline(x,y,layout.cell()-1,layout.cell()-1,ThemeStyle.argb(style.accent,opacity));
                for(int mark=0;mark<Math.min(2,resource.markers().size());mark++){var source=resource.markers().get(mark);g.pose().pushMatrix();try{g.pose().translate(x+1+mark*8,y+1).scale(.4375f);new HudPainter(g,font,style,opacity).item(source.icon(),0,0);}finally{g.pose().popMatrix();}}
            }
            if(hit(mx,my,x,y,layout.cell(),layout.cell())){if(resource!=null)g.setTooltipForNextFrame(font,resource.tooltip(),Optional.empty(),mx,my);else g.setTooltipForNextFrame(font,row.stack(),mx,my);}
        }
        if(results.rows().isEmpty() && !custom){
            int y=gridY;for(var line:font.split(InventoryFilter.resultLabel(0,results.totalStacks()),layout.x()+layout.width()-4-gridX)){if(y+dev.hudinfo.theme.NativeTypography.lineHeight(font)>=layout.y()+layout.height()-16)break;g.text(font,line,gridX,y,ThemeStyle.argb(style.text,opacity),style.textShadow);y+=dev.hudinfo.theme.NativeTypography.lineHeight(font)+1;}
        }
        var counts=catalogSummary.copy().append(maxScroll()>0?" ↕":"");
        label(g,owner.style(InventoryPart.COUNTER),counts,layout.x()+paddingX,layout.y()+layout.height()-paddingY-8,layout.width()-2*paddingX,false);
        if(hit(mx,my,layout.x()+paddingX,layout.y()+layout.height()-paddingY-12,layout.width()-2*paddingX,12)){g.setTooltipForNextFrame(font,portableDetails,Optional.empty(),mx,my);}
    }
}

