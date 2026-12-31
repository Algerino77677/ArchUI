package dev.hudinfo.inventory.creative;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.*;
import dev.hudinfo.inventory.container.ContainerPresentationController.Mode;
import dev.hudinfo.inventory.container.ModeControlPlacement;
import dev.hudinfo.inventory.container.PresentationLease;
import dev.hudinfo.inventory.container.PresentationSwitchButton;
import net.minecraft.client.gui.components.AbstractWidget;
import dev.hudinfo.inventory.preview.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.theme.*;
import java.lang.ref.WeakReference;
import java.util.*;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;

/** Creative screen glue. Shared value/layout/presentation services; independent input authority. */
public final class CreativeScreenAdapter {
    private static WeakReference<CreativeScreenAdapter> current=new WeakReference<>(null);
    private final CreativeNativeAdapter nativeAreaController=new CreativeNativeAdapter(this);
    public CreativeNativeAdapter nativeArea(){return nativeAreaController;}
    boolean isDormantModeControl(Object child) {
        return child!=modeButton&&floatingControl(child) || modeButton != null && child == modeButton && (ownPresentation || !modeButton.visible && !modeButton.active);
    }
    public CreativeModeInventoryScreen screen(){return screen.get();}
    long revision(){return owner.revision("creative");}
    public static CreativeScreenAdapter current(Object screen){var a=current.get();return a!=null&&a.live()&&a.screen.get()==screen?a:null;}
    public record Cell(CreativeData.Entry entry,Rect bounds){}
    private final WeakReference<CreativeModeInventoryScreen> screen;
    private final InventoryInfo owner;
    private final CreativeData data=new CreativeData();
    private final CreativeInputAdapter input;
    private final EditBox search;
    private final InventoryStudioLayout nativePresentationLayout=new InventoryStudioLayout(Map.of(),true,"");
    private boolean creativeValid;private boolean ownPresentation;private ThemeStyle presentationStyle;private String slotTint,searchTint;private int tabInset;
    private Mode temporaryMode;
    private PresentationSwitchButton modeButton;
    private long modeRevision = -1;
    private JsonObject temporarySettings;
    private final PreviewReader reader=new PreviewReader();
    private long styleRevision = -1;
    private long informationRevision = -1;
    private final Map<InventoryPart,ThemeStyle> styles=new EnumMap<>(InventoryPart.class);
    private List<CreativeData.Entry> results=List.of();
    private List<Cell> cells=List.of();
    private List<InventoryCategory> categories=List.of();
    private InventoryOptions options;
    private InventoryStudioOptions studio;
    private InventoryStudioLayout layout,nativeCandidate;
    private Rect nativeArea;
    private String category="all";
    private int scroll,categoryOffset,columns=1,rows=1,cellSize=20,gap;
    private long configRevision=-1,filterRuns,layoutBuilds;
    private int width=-1,height=-1,categoryRevision=-1,hintWidth=-1;
    private boolean dirty=true,geometryDirty=true,custom,studioActive,closed,gesture;
    private CreativeData.Entry hovered,previewEntry;
    private PreviewCard card;
    private ContainerPreviewOptions previewOptions,cardOptions;
    public CreativeScreenAdapter(CreativeModeInventoryScreen s,InventoryInfo owner){
        screen=new WeakReference<>(s);this.owner=owner;input=new CreativeInputAdapter(s);current=new WeakReference<>(this);
        search=new EditBox(Minecraft.getInstance().font,0,0,100,16,Component.translatable("hudinfo.creative.search"));search.setHint(Component.translatable("hudinfo.creative.search"));search.setMaxLength(128);search.setResponder(v->{owner.rememberSearch(this.screen.get(),v);viewChanged();});
    }
    public CreativeData data(){return data;}public CreativeInputAdapter input(){return input;}public EditBox search(){return search;}
    public List<Cell> cells(){return cells;}public List<CreativeData.Entry> results(){return results;}
    public InventoryStudioLayout layout(){return layout;}public boolean custom(){return custom;}public long filterRuns(){return filterRuns;}public long layoutBuilds(){return layoutBuilds;}
    public boolean isScreen(Screen s){return !closed&&screen.get()==s;}
    private JsonObject savedSettings(){return CreativeOptions.section(owner.settings().settings);}
    private JsonObject settings(){return temporarySettings!=null?temporarySettings:savedSettings();}
    private boolean live(){var s=screen.get();var c=Minecraft.getInstance();return !closed&&s!=null&&c.gui.screen()==s&&c.player!=null&&c.player.hasInfiniteMaterials()&&c.player.containerMenu==s.getMenu()&&s.getMenu().getClass()==CreativeModeInventoryScreen.ItemPickerMenu.class&&owner.creativeAvailable();}
    public void invalidate(){data.invalidate();configRevision=-1;hintWidth=-1;dirty=true;geometryDirty=true;previewEntry=null;card=null;}
    public void close(){if(modeButton!=null&&screen.get()!=null)Screens.getWidgets(screen.get()).remove(modeButton);modeButton=null;temporaryMode=null;temporarySettings=null;nativeAreaController.close();focusSearch(false);if(screen.get()!=null)((CreativeBridge)screen.get()).hudinfo$debugPassthrough(false);closed=true;data.clear();input.close();screen.clear();results=List.of();cells=List.of();categories=List.of();styles.clear();layout=null;nativeCandidate=null;hovered=null;previewEntry=null;card=null;gesture=false;if(current.get()==this)current.clear();}
    private void viewChanged(){dirty=true;geometryDirty=true;scroll=0;hovered=null;card=null;previewEntry=null;}
    public void choose(String id){category=id;viewChanged();}
    private void focusSearch(boolean focused){var s=screen.get();if(s!=null){var nativeSearch=((CreativeBridge)s).hudinfo$search();if(nativeSearch!=null){boolean nativeTab=((FabricCreativeModeInventoryScreen)s).getSelectedTab().getType()==net.minecraft.world.item.CreativeModeTab.Type.SEARCH;nativeSearch.setCanLoseFocus(focused||!nativeTab);nativeSearch.setFocused(!focused&&nativeTab);}if(focused)s.setFocused(null);}search.setFocused(focused);}
    private void cancel(){nativeAreaController.cancel();var s=screen.get();if(s!=null)CreativeInputAdapter.cancelNative(s);}
    public void bind(){var s=screen.get();
        modeButton=new PresentationSwitchButton(()->owner.creativeStyle(InventoryPart.GRID),button->switchMode(false));
        modeButton.place(null,false);
        Screens.getWidgets(s).add(modeButton);
        ScreenMouseEvents.allowMouseClick(s).register((current,event)->allowClick(event));
        ScreenMouseEvents.allowMouseRelease(s).register((current,event)->{if(dev.hudinfo.protection.ProtectionControls.release(s,event))return false;if(owner.preview().ownsPointer(event.x(),event.y())||!live())return true;if(gesture||inside(event.x(),event.y())){gesture=false;cancel();nativeAreaController.ownedRelease();return false;}return true;});
        ScreenMouseEvents.allowMouseDrag(s).register((current,event,dx,dy)->{if(owner.preview().ownsPointer(event.x(),event.y())||!live())return true;if(gesture||inside(event.x(),event.y())){gesture=true;cancel();return false;}return true;});
        ScreenMouseEvents.allowMouseScroll(s).register((current,x,y,h,v)->{if(owner.preview().ownsPointer(x,y)||!live()||!inside(x,y))return true;cancel();scroll=Math.clamp(scroll-(int)Math.signum(v),0,maxScroll());geometryDirty=true;return false;});
        ScreenKeyboardEvents.allowKeyPress(s).register((current,event)->allowKey(event));
        ScreenKeyboardEvents.allowCharType(s).register((current,event)->{if(owner.preview().ownsKeyboard()||!live())return true;if(Minecraft.getInstance().options.keyDebugModifier.isDown())return false;if(!search.isFocused())return true;search.charTyped(event);return false;});
        tick();
    }
    public static Rect reserved(int x,int y,int w,int h){return new Rect(x-24,y-52,w+48,h+100);}
    private boolean shown(InventoryPart p){if(layout==null||!layout.bounds().containsKey(p)||!studio.panel(p).visible()||p==InventoryPart.PINNED)return false;return switch(p){case SEARCH->options.search()&&((FabricCreativeModeInventoryScreen)screen.get()).getSelectedTab().getType()!=net.minecraft.world.item.CreativeModeTab.Type.SEARCH;case CATEGORIES->options.categories();case SORT->options.sorting();case PREVIEW->card!=null;case ITEM_INFO->hovered!=null;default->true;};}
    private boolean inside(double x,double y){if(layout==null)return false;for(var p:InventoryPart.values())if(shown(p)&&layout.get(p).contains(x,y))return true;return card!=null&&card.bounds().contains(x,y);}
    public Cell cellAt(double x,double y){for(var c:cells)if(c.bounds().contains(x,y))return c;return null;}
    private int maxScroll(){return Math.max(0,(results.size()+columns-1)/columns-rows);}
    private int categorySize(){return Math.max(16,(int)Math.round(20*options.iconScale()*(studioActive?studio.panel(InventoryPart.CATEGORIES).scale():1)));}
    private int categoryCount(){var r=layout.get(InventoryPart.CATEGORIES);return Math.max(1,(options.direction()==InventoryOptions.Direction.VERTICAL?r.height()-8:r.width()-8)/categorySize());}
    private Rect categoryRect(int i){var r=layout.get(InventoryPart.CATEGORIES);int n=categorySize();return new Rect(r.x()+4+(options.direction()==InventoryOptions.Direction.HORIZONTAL?i*n:0),r.y()+4+(options.direction()==InventoryOptions.Direction.VERTICAL?i*n:0),n,n);}
    public String inputFailure(boolean press){var k=PresentationLease.keyboard(owner);return !k.isEmpty()?k:PresentationLease.reason(owner,screen.get(),gesture,nativeAreaController.pending(),press);}
    private boolean modeIdle(boolean press){
        var s=screen.get();
        return live() && !owner.preview().ownsKeyboard() && !Minecraft.getInstance().options.keyDebugModifier.isDown()
            && (press || !search.isFocused() && PresentationLease.focusAllowed(s))
            && PresentationLease.idle(owner,s,gesture,nativeAreaController.pending(),press);
    }

    private void switchMode(boolean press){
        if(modeButton==null||!modeButton.visible||!modeIdle(press))return;
        var next=temporaryMode==Mode.EXTENDED||layout!=null&&!ownPresentation ? Mode.TRUE_CUSTOM : ownPresentation?Mode.VANILLA:Mode.EXTENDED;
        if (next == Mode.EXTENDED && !canUseExtended()) return;
        temporaryMode=next;
        var saved=savedSettings();
        temporarySettings=saved==null?new JsonObject():saved.deepCopy();
        temporarySettings.addProperty("inventoryMode",temporaryMode==Mode.VANILLA?"VANILLA":temporaryMode==Mode.TRUE_CUSTOM?"CUSTOM_GRID":"VANILLA_EXTENDED");
        if(temporaryMode==Mode.TRUE_CUSTOM)ContainerPresentationOptions.edit(temporarySettings).addProperty("enabled",true);
        configRevision=-1;
        tick();
    }

    private boolean foreignModeAreaFree(Rect box){
        var preview=owner.preview().card();
        if(preview!=null&&box.intersects(preview.bounds()))return false;
        var frame=owner.preview().frame();
        if(frame!=null&&box.intersects(frame.bounds()))return false;
        for(var child:screen.get().children())if(child!=modeButton){
            if(!(child instanceof AbstractWidget widget)
                || widget.visible&&box.intersects(new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight())))return false;
        }
        return true;
    }

    private boolean safeModeControl(Rect box){
        if(!foreignModeAreaFree(box))return false;
        if(layout!=null)for(var part:InventoryPart.values()){
            if(shown(part)&&box.intersects(layout.get(part)))return false;
        }
        return card==null||!box.intersects(card.bounds());
    }

    private void updateModeControl(Rect reserve){
        if(modeButton==null)return;
        var s=screen.get();
        var tab=((FabricCreativeModeInventoryScreen)s).getSelectedTab().getType();
        boolean available=CreativeNativeAdapter.shape(s);
        var preferences = ContainerPresentationOptions.read(savedSettings());
        var current = ownPresentation&&nativeAreaController.active()?Mode.TRUE_CUSTOM:layout == null ? Mode.VANILLA : studioActive ? Mode.LEGACY_CUSTOM : Mode.EXTENDED;
        var box = available && preferences.switchVisible() ? ModeControlPlacement.findMode(s,reserve,current,preferences.scale(),preferences.x(),preferences.y(),this::safeModeControl) : null;

        var next = current == Mode.VANILLA ? Mode.EXTENDED : current==Mode.EXTENDED?Mode.TRUE_CUSTOM:Mode.VANILLA;
        String failure = next == Mode.EXTENDED && !canUseExtended() ? "safe_area" : "";
        boolean idle = live() && !owner.preview().ownsKeyboard() && !Minecraft.getInstance().options.keyDebugModifier.isDown()
            && PresentationLease.idle(owner,s,gesture,nativeAreaController.pending(),false);
        modeButton.place(box, idle && failure.isEmpty());
        var selected=InventoryOptions.read(settings()).mode();var wanted=temporaryMode!=null?temporaryMode:selected==InventoryOptions.Mode.VANILLA?Mode.VANILLA:selected==InventoryOptions.Mode.VANILLA_EXTENDED?Mode.EXTENDED:ContainerPresentationOptions.read(settings()).enabled()?Mode.TRUE_CUSTOM:Mode.LEGACY_CUSTOM;
        modeButton.requested(wanted,preferences.scale(),box);
        modeButton.describe(current,next,!idle && failure.isEmpty() ? inputFailure(false) : failure);
    }

    public void tick(){
        if(modeButton!=null)modeButton.place(null,false);
        if(modeRevision!=owner.revision("creative")){
            modeRevision=owner.revision("creative");
            temporaryMode=null;
            temporarySettings=null;
        }
        if(!live()){if(nativeAreaController.plan()!=null||nativeAreaController.pending())nativeAreaController.close();if(screen.get()!=null)((CreativeBridge)screen.get()).hudinfo$debugPassthrough(false);cells=List.of();layout=null;search.setFocused(false);return;}
        if(settings()!=null&&settings().has("nativeWidgets")&&!NativeWidgetOptions.valid(settings().get("nativeWidgets"))){nativeAreaController.reject();layout=null;cells=List.of();custom=false;width=-1;focusSearch(false);return;}
        var s=screen.get();var a=(InventoryScreenAccess)s;var reserve=reserved(a.hudinfo$left(),a.hudinfo$top(),a.hudinfo$width(),a.hudinfo$height());var tabType=((FabricCreativeModeInventoryScreen)s).getSelectedTab().getType();boolean advanced=nativeAreaController.requested(settings());if(tabType==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY&&!advanced)reserve=new Rect(reserve.x(),reserve.y(),s.width-reserve.x(),reserve.height());if((tabType==net.minecraft.world.item.CreativeModeTab.Type.CATEGORY||tabType==net.minecraft.world.item.CreativeModeTab.Type.SEARCH)&&!CreativeInputAdapter.supported(s)){((CreativeBridge)s).hudinfo$debugPassthrough(false);layout=null;width=-1;cells=List.of();focusSearch(false);nativeAreaController.close();custom=false;return;}((CreativeBridge)s).hudinfo$debugPassthrough(true);
        if(configRevision!=owner.revision("creative")||options==null||categoryRevision!=owner.categories().revision()){configRevision=owner.revision("creative");categoryRevision=owner.categories().revision();options=CreativeOptions.read(settings());creativeValid=CreativeOptions.valid(settings())&&ContainerPresentationOptions.valid(settings());studio=CreativeOptions.studio(settings());previewOptions=ContainerPreviewOptions.read(ContainerPreviewOptions.section(settings()));categories=owner.categories().all().stream().filter(c->!options.disabledCategories().contains(c.id())).toList();if(categories.stream().noneMatch(c->c.id().equals(category)))category="all";styleRevision=-1;presentationStyle=null;viewChanged();width=-1;}
        if (styleRevision != owner.styleRevision("creative") && (styles.isEmpty() || !gesture && s.getMenu().getCarried().isEmpty())) {
            styleRevision = owner.styleRevision("creative");presentationStyle=null;
            for (var part : InventoryPart.values()) {
                var next = owner.creativeStyle(part);
                var previous = styles.put(part, next);
                if (previous == null || previous.textScale != next.textScale) geometryDirty = true;
            }
            previewEntry = null;
            card = null;
        }
        if (informationRevision != owner.informationRevision("creative")) {
            informationRevision = owner.informationRevision("creative");
            previewOptions = ContainerPreviewOptions.read(ContainerPreviewOptions.section(settings()));
            previewEntry = null;
            card = null;
        }
        ownPresentation=CreativeOptions.presentation(settings());
        if(ownPresentation){
            if(!creativeValid){nativeAreaController.reject();layout=null;return;}
            if(data.update(s,owner.categories())){hovered=null;previewEntry=null;card=null;}
            custom=false;studioActive=false;cells=List.of();results=List.of();search.setFocused(false);
            width=s.width;height=s.height;nativeArea=reserve;
            layout=nativePresentationLayout;
            nativeAreaController.prepare(settings(),studio,layout,owner.revision("creative"));
            if(!nativeAreaController.active())layout=null;
            updateModeControl(nativeAreaController.active()?nativeAreaController.plan().bounds():reserve);
            return;
        }
        // Native inventory gestures own their own state. A changed read-only snapshot must
        // never cancel their pending release/quick-craft sequence.
        if(data.update(s,owner.categories())){viewChanged();if(gesture)cancel();}
        if(width!=s.width||height!=s.height||!reserve.equals(nativeArea)){
            width=s.width;height=s.height;nativeArea=reserve;layoutBuilds++;geometryDirty=true;card=null;previewEntry=null;
            var solved=CreativeLayout.solve(studio,width,height,nativeArea,options);
            studioActive=options.mode()==InventoryOptions.Mode.CUSTOM_GRID&&CreativeOptions.valid(settings())&&solved.valid();
            layout=options.mode()==InventoryOptions.Mode.VANILLA?null:studioActive?solved:extended();nativeCandidate=layout;
        }
        if(advanced)layout=nativeCandidate;
        custom=studioActive&&CreativeInputAdapter.supported(s)&&data.available();
        nativeAreaController.prepare(settings(),studio,layout,owner.revision("creative"));
        if(advanced){custom=false;if(options.mode()==InventoryOptions.Mode.VANILLA||!CreativeOptions.valid(settings())||!studioActive||!data.available()||!nativeAreaController.active()){nativeAreaController.reject();layout=null;cells=List.of();focusSearch(false);updateModeControl(reserve);return;}}
        updateModeControl(reserve);
        if(layout==null||!data.available()){cells=List.of();search.setFocused(false);if(!data.available()){layout=null;width=-1;}return;}
        if(dirty){var query=InventorySearch.parse(options.search()?search.getValue():"");var next=new ArrayList<CreativeData.Entry>();for(var e:data.entries())if((!options.categories()||category.equals("all")||e.description().categories().contains(category))&&query.matches(e.description().searchText()))next.add(e);if(options.sorting())next.sort(InventorySort.described(options.sort(),CreativeData.Entry::description));results=List.copyOf(next);dirty=false;geometryDirty=true;filterRuns++;}
        if(geometryDirty){var r=layout.get(InventoryPart.GRID);var p=studioActive?studio.panel(InventoryPart.GRID):InventoryStudioOptions.defaults(InventoryPart.GRID);int padding=p.padding(),header=lineHeight(InventoryPart.GRID)+4;cellSize=Math.max(18,(int)Math.round(options.grid().cellSize()*p.scale()));gap=(int)Math.round(options.grid().spacing()*p.scale());columns=Math.max(1,Math.min(options.grid().columns(),(r.width()-2*padding+gap)/(cellSize+gap)));rows=Math.max(1,Math.min(192/columns,(r.height()-2*padding-header+gap)/(cellSize+gap)));scroll=Math.clamp(scroll,0,maxScroll());var next=new ArrayList<Cell>();for(int i=0;i<columns*rows&&scroll*columns+i<results.size();i++)next.add(new Cell(results.get(scroll*columns+i),new Rect(r.x()+padding+(i%columns)*(cellSize+gap),r.y()+padding+header+(i/columns)*(cellSize+gap),cellSize,cellSize)));cells=List.copyOf(next);geometryDirty=false;}
        if(shown(InventoryPart.SEARCH)){var r=layout.get(InventoryPart.SEARCH);double scale=studioActive?studio.panel(InventoryPart.SEARCH).scale():1;search.setX(r.x()+4);search.setY(r.y()+4);search.setWidth(Math.max(20,(int)((r.width()-24)/scale)));if(hintWidth!=search.getWidth()){hintWidth=search.getWidth();search.setHint(Component.literal(Minecraft.getInstance().font.plainSubstrByWidth(Component.translatable("hudinfo.creative.search").getString(),Math.max(0,hintWidth-8))));}}else search.setFocused(false);
        var c=Minecraft.getInstance();double x=c.mouseHandler.xpos()*s.width/c.getWindow().getWidth(),y=c.mouseHandler.ypos()*s.height/c.getWindow().getHeight();var cell=cellAt(x,y);hovered=cell==null?null:cell.entry();
        if(((CreativeBridge)s).hudinfo$search()!=null&&((CreativeBridge)s).hudinfo$search().isFocused())search.setFocused(false);
        var previewSource=owner.preview().advanced()?null:previewOptions.trigger()==ContainerPreviewOptions.Trigger.SHIFT_HOVER&&!InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)&&!InputConstants.isKeyDown(InputConstants.KEY_RSHIFT)?null:hovered;
        if(!Objects.equals(previewSource,previewEntry)){previewEntry=previewSource;card=null;if(previewSource!=null&&previewOptions.enabled()&&reader.supports(previewSource.stack(),previewOptions)){
            var snapshot=reader.read(hovered.stack(),previewOptions);if(snapshot!=null){Rect target=cell.bounds();var area=studioActive&&studio.panel(InventoryPart.PREVIEW).visible()?layout.get(InventoryPart.PREVIEW):null;
                var blocked=layout.bounds().entrySet().stream().filter(e->e.getKey()!=InventoryPart.PREVIEW&&e.getKey()!=InventoryPart.PINNED).map(Map.Entry::getValue).toList();
                var presentation=previewOptions.write(null);presentation.addProperty("scale",previewOptions.scale()*(studioActive?studio.panel(InventoryPart.PREVIEW).scale():1));presentation.addProperty("opacity",previewOptions.opacity()*opacity());cardOptions=ContainerPreviewOptions.read(presentation);card=PreviewCard.create(snapshot,cardOptions,styles.get(InventoryPart.PREVIEW),new PreviewTarget(PreviewTarget.Source.INVENTORY_GRID,s.getMenu().containerId,-1,target),nativeArea,blocked,width,height,false,area,studioActive?studio.panel(InventoryPart.PREVIEW).padding():4);
            }
        }}
    }
    private boolean canUseExtended() { return nativeArea.x() >= 78 && height >= 270; }

    private InventoryStudioLayout extended(){
        if (!canUseExtended()) return null;
        int w=Math.min(180,nativeArea.x()-8);
        int x=nativeArea.x()-4-w,y=4;var b=new EnumMap<InventoryPart,Rect>(InventoryPart.class);
        b.put(InventoryPart.COUNTER,new Rect(x,y,w,22));y+=26;b.put(InventoryPart.SEARCH,new Rect(x,y,w,24));y+=28;int categoryHeight=Math.max(28,8+(options.direction()==InventoryOptions.Direction.VERTICAL?2:1)*Math.max(16,(int)Math.round(20*options.iconScale())));b.put(InventoryPart.CATEGORIES,new Rect(x,y,w,categoryHeight));y+=categoryHeight+4;b.put(InventoryPart.SORT,new Rect(x,y,w,20));y+=24;b.put(InventoryPart.GRID,new Rect(x,y,w,height-y-8));return new InventoryStudioLayout(b,true,"");
    }
    public boolean allowClick(MouseButtonEvent e){if(dev.hudinfo.protection.ProtectionControls.press(screen.get(),e))return false;if(owner.preview().ownsPointer(e.x(),e.y()))return true;
        if(!live())return true;tick();
        if(modeButton!=null&&modeButton.visible&&modeButton.isMouseOver(e.x(),e.y())){
            owner.captureModePress(screen.get(),e,
                new Rect(modeButton.getX(),modeButton.getY(),modeButton.getWidth(),modeButton.getHeight()),this::foreignModeAreaFree);
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT)switchMode(true);
            return false;
        }
        if(!inside(e.x(),e.y())){focusSearch(false);return true;}gesture=true;cancel();
        var s=screen.get();var cell=cellAt(e.x(),e.y());
        if(cell!=null){focusSearch(false);if(custom&&options.interactive()){var c=Minecraft.getInstance();ContainerInput action=c.options.keyPickItem.matchesMouse(e)?ContainerInput.CLONE:(e.modifiers()&3)!=0?ContainerInput.QUICK_MOVE:ContainerInput.PICKUP;
            if((e.modifiers()&~(3|0x3000))==0&&(e.button()==InputConstants.MOUSE_BUTTON_LEFT||e.button()==InputConstants.MOUSE_BUTTON_RIGHT||action==ContainerInput.CLONE))input.execute(cell.entry(),data.generation(),action==ContainerInput.CLONE?2:e.button()==InputConstants.MOUSE_BUTTON_LEFT?0:1,action);
        }return false;}
        if(shown(InventoryPart.SEARCH)&&layout.get(InventoryPart.SEARCH).contains(e.x(),e.y())){
            focusSearch(true);
            var r=layout.get(InventoryPart.SEARCH);if(e.x()>r.x()+r.width()-18)search.setValue("");else {double scale=studioActive?studio.panel(InventoryPart.SEARCH).scale():1;search.mouseClicked(new MouseButtonEvent(search.getX()+(e.x()-search.getX())/scale,search.getY()+(e.y()-search.getY())/scale,new MouseButtonInfo(e.button(),e.modifiers())),false);}return false;
        }
        focusSearch(false);
        if(shown(InventoryPart.CATEGORIES))for(int i=0;i<categoryCount();i++)if(categoryRect(i).contains(e.x(),e.y())){if(categoryCount()==1){choose(categories.get((InventoryCategory.index(categories,category)+1)%categories.size()).id());}else if(i==categoryCount()-1&&categories.size()>categoryCount()){categoryOffset=(categoryOffset+Math.max(1,categoryCount()-1))%categories.size();}else choose(categories.get(categoryCount()==1?InventoryCategory.index(categories,category):(categoryOffset+i)%categories.size()).id());return false;}
        if(shown(InventoryPart.SORT)&&layout.get(InventoryPart.SORT).contains(e.x(),e.y()))owner.creativeSorting(InventoryOptions.Sort.values()[(options.sort().ordinal()+1)%InventoryOptions.Sort.values().length]);
        if(shown(InventoryPart.COUNTER)&&layout.get(InventoryPart.COUNTER).contains(e.x(),e.y())){var r=layout.get(InventoryPart.COUNTER);if(e.x()<r.x()+20)changeTab(-1);else if(e.x()>=r.x()+r.width()-20)changeTab(1);}
        return false;
    }
    public void changeTab(int direction){var s=screen.get();if(!live())return;var api=(FabricCreativeModeInventoryScreen)s;var tabs=api.getTabsOnPage(api.getCurrentPage());int index=tabs.indexOf(api.getSelectedTab())+direction;if(index<0){if(api.getCurrentPage()>0){api.switchToPreviousPage();tabs=api.getTabsOnPage(api.getCurrentPage());index=tabs.size()-1;}else index=tabs.size()-1;}else if(index>=tabs.size()){if(api.getCurrentPage()+1<api.getPageCount()){api.switchToNextPage();tabs=api.getTabsOnPage(api.getCurrentPage());}index=0;}if(!tabs.isEmpty())api.setSelectedTab(tabs.get(index));focusSearch(false);cancel();viewChanged();}
    private boolean allowKey(KeyEvent event){if(owner.preview().ownsKeyboard())return true;
        if(!live())return true;var debug=Minecraft.getInstance().options;if(debug.keyDebugModifier.matches(event)||debug.keyDebugModifier.isDown()&&debug.keyDebugReloadResourcePacks.matches(event))return true;
        if(search.isFocused()){if(event.key()==InputConstants.KEY_ESCAPE){focusSearch(false);return false;}search.keyPressed(event);return false;}
        var nativeSearch=((CreativeBridge)screen.get()).hudinfo$search();if(nativeSearch!=null&&nativeSearch.isFocused()&&nativeSearch.canConsumeInput())return true;
        var c=Minecraft.getInstance();var s=screen.get();double x=c.mouseHandler.xpos()*s.width/c.getWindow().getWidth(),y=c.mouseHandler.ypos()*s.height/c.getWindow().getHeight();if(!inside(x,y))return true;
        if(c.options.keyDrop.matches(event)||c.options.keySwapOffhand.matches(event)||c.options.keyPickItem.matches(event)||Arrays.stream(c.options.keyHotbarSlots).anyMatch(k->k.matches(event))){cancel();var cell=cellAt(x,y);if(custom&&options.interactive()&&cell!=null&&(event.modifiers()&~0x3000)==0){for(int i=0;i<9;i++)if(c.options.keyHotbarSlots[i].matches(event)){input.execute(cell.entry(),data.generation(),i,ContainerInput.SWAP);break;}if(c.options.keyPickItem.matches(event))input.execute(cell.entry(),data.generation(),2,ContainerInput.CLONE);}return false;}return true;
    }
    private int lineHeight(InventoryPart part){return (int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(Minecraft.getInstance().font)*styles.get(part).textScale*(studioActive?studio.panel(part).scale():1))+2;}
    public boolean truePresentation(){return ownPresentation;}
    public boolean modeControl(Object child){return child==modeButton;}
    public boolean floatingControl(Object child){return child==modeButton || dev.hudinfo.nearby.NearbyPanel.owns(child) || screen.get()!=null&&owner.preview().browser().knownEntryBounds(screen.get(),child)!=null;}
    public ThemeStyle presentationStyle(){
        if(presentationStyle==null){presentationStyle=ContainerPresentationOptions.style(settings(),styles.getOrDefault(InventoryPart.GRID,owner.creativeStyle(InventoryPart.GRID)));presentationStyle.accent=CreativeOptions.visual(settings(),"resultColor",presentationStyle).getAsString();slotTint=CreativeOptions.visual(settings(),"slotColor",presentationStyle).getAsString();searchTint=CreativeOptions.visual(settings(),"inputColor",presentationStyle).getAsString();tabInset=(int)CreativeOptions.presentationNumber(settings(),"tabPadding",1,0,4);}
        return presentationStyle;
    }
    public void paintNativeBase(GuiGraphicsExtractor g,int x,int y,int w,int h){
        var style=presentationStyle();var font=Minecraft.getInstance().font;
        CreativePresentation.panel(g,font,style,opacity(),x,y,w,h);
        var type=((FabricCreativeModeInventoryScreen)screen.get()).getSelectedTab().getType();
        for(var slot:screen.get().getMenu().slots)if(slot.x>-1000&&slot.y>-1000&&!nativeAreaController.moved(slot))paintWell(g,x+slot.x-1,y+slot.y-1,18,18,type==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY&&slot.index==46);
        if(type!=net.minecraft.world.item.CreativeModeTab.Type.INVENTORY)g.fill(x+175,y+18,x+187,y+130,ThemeStyle.argb(style.border,.35));
        var search=((CreativeBridge)screen.get()).hudinfo$search();if(search!=null&&search.visible){int color=ThemeStyle.argb(searchTint,1);g.fill(x+81,y+5,x+163,y+16,color);g.fill(x+82,y+6,x+162,y+15,ThemeStyle.argb(style.background,1));}
    }
    public void paintWell(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean trash){
        CreativePresentation.well(g,Minecraft.getInstance().font,presentationStyle(),x,y,w,h,trash,slotTint);
    }
    public void paintTab(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean selected){
        CreativePresentation.tab(g,presentationStyle(),opacity(),x,y,w,h,selected,tabInset);
    }

    void decorateNativeSlot(GuiGraphicsExtractor graphics, net.minecraft.world.inventory.Slot slot, boolean hovered) {
        var style = styles.get(InventoryPart.GRID);
        if (style != null && style.borderWidth > 0 && slot.hasItem()) {
            new HudPainter(graphics, Minecraft.getInstance().font, style, opacity())
                .itemWell(slot.getItem(), slot.x, slot.y, hovered, false);
        }
    }

    private double opacity(){var j=settings();if(j==null||!j.has("opacity"))return 1;try{double value=j.get("opacity").getAsDouble();return Double.isFinite(value)?Math.clamp(value,.15,1):1;}catch(RuntimeException ex){return 1;}}
    private void text(GuiGraphicsExtractor g,InventoryPart part,Component text,int inset,int y){var r=layout.get(part);var style=styles.get(part);var font=Minecraft.getInstance().font;double scale=style.textScale*(studioActive?studio.panel(part).scale():1);if(y+dev.hudinfo.theme.NativeTypography.lineHeight(font)*scale>r.y()+r.height()-2)return;g.pose().pushMatrix();try{g.pose().translate(r.x()+inset,y).scale((float)(studioActive?studio.panel(part).scale():1));new HudPainter(g,font,style,opacity()).text(net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(text,Math.max(0,(int)((r.width()-2*inset)/scale)))),0,0,false);}finally{g.pose().popMatrix();}}
    public void render(GuiGraphicsExtractor g,int mx,int my){
        if(!live())return;if(ownPresentation){if(!nativeAreaController.active()){var font=Minecraft.getInstance().font;var label=Component.translatable("hudinfo.creative.fallback");g.fill(2,screen.get().height-dev.hudinfo.theme.NativeTypography.lineHeight(font)-8,Math.min(screen.get().width-2,font.width(label)+10),screen.get().height-2,0xDD111522);g.text(font,font.plainSubstrByWidth(label.getString(),screen.get().width-12),6,screen.get().height-dev.hudinfo.theme.NativeTypography.lineHeight(font)-5,0xFFFFD166,false);}return;}if(layout==null||nativeAreaController.plan()!=null&&!nativeAreaController.active())return;var c=Minecraft.getInstance();
        for(var p:InventoryPart.values())if(shown(p)&&p!=InventoryPart.PREVIEW){var r=layout.get(p);g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());new HudPainter(g,c.font,styles.get(p),opacity()).panel(r.width(),r.height());}finally{g.pose().popMatrix();}}
        var grid=layout.get(InventoryPart.GRID);text(g,InventoryPart.GRID,Component.translatable(custom&&options.interactive()?"hudinfo.creative.catalog":"hudinfo.creative.read_only").append(options.count()?Component.literal(" · ").append(InventoryFilter.resultLabel(results.size(),data.entries().size())):Component.empty()),4,grid.y()+4);
        var itemPainter = new HudPainter(g, c.font, styles.get(InventoryPart.GRID), opacity());
        boolean matched = InventoryFilter.active(category, search.getValue(), options.categories(), options.search());
        for(var cell:cells){var r=cell.bounds();g.fill(r.x(),r.y(),r.x()+r.width()-1,r.y()+r.height()-1,ThemeStyle.argb(styles.get(InventoryPart.GRID).border,.5));var stack=cell.entry().stack();g.pose().pushMatrix();try{g.pose().translate(r.x()+2,r.y()+2).scale((r.width()-4)/16f);itemPainter.presentedItem(stack,0,0,r.contains(mx,my),matched);g.itemDecorations(c.font,stack,0,0);}finally{g.pose().popMatrix();}if(r.contains(mx,my))g.setTooltipForNextFrame(c.font,screen.get().getTooltipFromContainerItem(stack),stack.getTooltipImage(),mx,my);}
        if(shown(InventoryPart.SEARCH)){double scale=studioActive?studio.panel(InventoryPart.SEARCH).scale():1;g.pose().pushMatrix();try{g.pose().translate(search.getX(),search.getY()).scale((float)scale).translate(-search.getX(),-search.getY());search.extractRenderState(g,mx,my,0);}finally{g.pose().popMatrix();}var r=layout.get(InventoryPart.SEARCH);g.text(c.font,"×",r.x()+r.width()-14,r.y()+7,0xFFFFFFFF,false);}
        if(shown(InventoryPart.CATEGORIES))for(int i=0;i<Math.min(categoryCount(),categories.size());i++){var r=categoryRect(i);var cat=categories.get((categoryOffset+i)%categories.size());if(categoryCount()>1&&i==categoryCount()-1&&categories.size()>categoryCount())g.text(c.font,"»",r.x()+4,r.y()+5,0xFFFFFFFF,false);else{if(category.equals(cat.id()))g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),0x6655AACC);g.pose().pushMatrix();try{g.pose().translate(r.x()+2,r.y()+2).scale((r.width()-4)/16f);g.item(new net.minecraft.world.item.ItemStack(cat.icon()),0,0);}finally{g.pose().popMatrix();}if(r.contains(mx,my))g.setTooltipForNextFrame(cat.name(),mx,my);}}
        if(shown(InventoryPart.SORT))text(g,InventoryPart.SORT,Component.translatable("hudinfo.inventory.sort.short",Component.translatable("hudinfo.inventory.value."+options.sort().name().toLowerCase(Locale.ROOT))),4,layout.get(InventoryPart.SORT).y()+4);
        if(shown(InventoryPart.COUNTER)){var r=layout.get(InventoryPart.COUNTER);text(g,InventoryPart.COUNTER,((FabricCreativeModeInventoryScreen)screen.get()).getSelectedTab().getDisplayName(),20,r.y()+4);g.text(c.font,"‹",r.x()+5,r.y()+4,0xFFFFFFFF,false);g.text(c.font,"›",r.x()+r.width()-12,r.y()+4,0xFFFFFFFF,false);if(r.contains(mx,my))g.setTooltipForNextFrame(Component.translatable("hudinfo.creative.results",results.size(),data.entries().size()),mx,my);}
        if(shown(InventoryPart.ITEM_INFO)){var r=layout.get(InventoryPart.ITEM_INFO);text(g,InventoryPart.ITEM_INFO,Component.literal(hovered.description().name()),4,r.y()+4);text(g,InventoryPart.ITEM_INFO,Component.literal(hovered.description().registryId()),4,r.y()+4+lineHeight(InventoryPart.ITEM_INFO));}
        if(card!=null)card.render(g,styles.get(InventoryPart.PREVIEW),cardOptions,false,mx,my);
    }
}
