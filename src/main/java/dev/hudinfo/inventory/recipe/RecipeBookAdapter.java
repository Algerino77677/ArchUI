package dev.hudinfo.inventory.recipe;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.InventoryInfo;
import dev.hudinfo.inventory.container.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import dev.hudinfo.mixin.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.gui.screens.recipebook.*;
import net.minecraft.client.input.*;
import net.minecraft.world.inventory.*;

/** A transient coordinate owner, never a recipe catalog or a replacement widget. */
public final class RecipeBookAdapter {
    private static WeakReference<RecipeBookAdapter> current=new WeakReference<>(null);
    private final WeakReference<AbstractRecipeBookScreen<?>> screen;
    private final InventoryInfo owner;private final String context;
    private RecipeBookLayout plan;private Rect nativeArtwork;private JsonObject settings;private NativeWidgetOptions.Placement placement;
    private List<Rect> blocked=List.of();private long revision=-1,builds,epoch,gestureEpoch,bookRevision;
    private int settingsWidth=-1,settingsHeight=-1;
    private int width=-1,height,left,top,signature,menuState,page;
    private boolean autoPlacement,requested,nativeRequested,pending,cancelled,dispatch,visited,rendering,tooltip;
    private int mx,my;private RecipeBookLayout gesturePlan;
    public RecipeBookAdapter(AbstractRecipeBookScreen<?> s,InventoryInfo owner,String context){screen=new WeakReference<>(s);this.owner=owner;this.context=context;current=new WeakReference<>(this);readSettings();}
    public static boolean supportedContext(String id){return id==null||List.of("crafting","furnace","blast_furnace","smoker").contains(id);}
    public static RecipeBookAdapter get(Object s){var a=current.get();return a!=null&&a.screen.get()==s&&Minecraft.getInstance().gui.screen()==s?a:null;}
    public static RecipeBookAdapter component(Object book){var a=current.get();var s=a==null?null:a.screen.get();return s!=null&&Minecraft.getInstance().gui.screen()==s&&((RecipeBookScreenAccess)s).hudinfo$book()==book?a:null;}
    public static boolean allowsCustom(Object s){var a=get(s);return a!=null&&a.planned();}
    public RecipeBookLayout plan(){return plan;}public long builds(){return builds;}public boolean pending(){return pending;}
    private boolean planned(){var s=screen.get();return live()&&plan!=null&&plan.valid()&&revision==owner.revision(context == null ? "survival" : context)&&((RecipeBookScreenAccess)s).hudinfo$book().isVisible();}
    private boolean legacyReady(){return context==null?owner.adapter()!=null&&owner.adapter().custom()&&(!nativeRequested||owner.adapter().nativeSlots().active()):owner.container()!=null&&owner.container().custom();}
    public boolean active(){return planned()&&legacyReady();}
    public boolean rendering(){return rendering&&active();}public boolean tooltip(){return tooltip&&active();}
    public int mouseX(){return mx;}public int mouseY(){return my;}
    private boolean live(){var s=screen.get();var mc=Minecraft.getInstance();return s!=null&&mc.gui.screen()==s&&mc.level!=null&&mc.player!=null&&mc.player.containerMenu==s.getMenu()&&(context==null?owner.available():owner.containersAvailable());}
    private void readSettings(){var viewport=screen.get();settingsWidth=viewport==null?-1:viewport.width;settingsHeight=viewport==null?-1:viewport.height;revision=owner.revision(context == null ? "survival" : context);settings=context==null?owner.settings().settings:ContainerScreenOptions.effective(owner.settings().settings,context);autoPlacement=context!=null&&screen.get()!=null&&screen.get().width>=800&&ContainerScreenOptions.presentationActive(settings,context)&&(NativeWidgetOptions.section(settings)==null||!NativeWidgetOptions.section(settings).has(RecipeBookLayout.ROLE));if(autoPlacement){settings=settings.deepCopy();var auto=NativeWidgetOptions.edit(settings,RecipeBookLayout.ROLE);auto.addProperty("enabled",true);auto.addProperty("anchor","TOP_LEFT");auto.addProperty("relative","SCREEN");auto.addProperty("x",0);auto.addProperty("y",0);auto.addProperty("scale",1);}placement=NativeWidgetOptions.read(settings,RecipeBookLayout.ROLE);requested=placement.enabled();nativeRequested=context==null&&NativeSlotOptions.read(NativeSlotOptions.section(settings)).requested();}
    private RecipeBookAccess book(){return (RecipeBookAccess)((RecipeBookScreenAccess)screen.get()).hudinfo$book();}
    private RecipeBookPageAccess page(){return (RecipeBookPageAccess)book().hudinfo$bookPage();}
    public void prepare(){
        if(context==null&&owner.adapter()!=null&&owner.adapter().presentation().engaged()){if(plan!=null||pending){cancel();pending=false;gesturePlan=null;plan=null;blocked=List.of();width=-1;}return;}
        if(!live()){if(plan!=null||pending){cancel();pending=false;gesturePlan=null;plan=null;blocked=List.of();width=-1;}return;}
        boolean changed=revision!=owner.revision(context == null ? "survival" : context)||context!=null&&(screen.get().width!=settingsWidth||screen.get().height!=settingsHeight);if(changed)readSettings();
        var s=screen.get();var b=((RecipeBookScreenAccess)s).hudinfo$book();
        if(!requested||!b.isVisible()){if(plan!=null||pending){cancel();pending=false;gesturePlan=null;plan=null;blocked=List.of();width=-1;}return;}
        var access=(InventoryScreenAccess)s;int hash=geometryHash(s,book());
        if(changed||width!=s.width||height!=s.height||left!=access.hudinfo$left()||top!=access.hudinfo$top()||signature!=hash){
            cancel();epoch++;builds++;width=s.width;height=s.height;left=access.hudinfo$left();top=access.hudinfo$top();signature=hash;compute(s);
        }
        if(pending&&!safe())cancel();
    }
    private void prepareLegacy(){if(owner.adapter()!=null)owner.adapter().prepareNative();if(owner.container()!=null)owner.container().prepareInput();}
    public void beforeInput(){prepare();prepareLegacy();verify();}
    /** The existing adapters are the final authority for their complete layout contracts. */
    public void verify(){if(!planned()||legacyReady())return;cancel();epoch++;plan=new RecipeBookLayout(plan.source(),plan.bounds(),plan.reserve(),plan.scale(),false,"recipe_unsupported");prepareLegacy();}
    private static int widgetHash(int hash,AbstractWidget w){return 31*(31*(31*(31*(31*(31*hash+w.getX())+w.getY())+w.getWidth())+w.getHeight())+(w.visible?1:0))+w.getClass().getName().hashCode();}
    private int geometryHash(AbstractRecipeBookScreen<?> s,RecipeBookAccess b){
        int hash=31*b.hudinfo$bookX()+b.hudinfo$bookY();hash=31*hash+(b.hudinfo$narrow()?1:0);hash=31*hash+s.getMenu().slots.size();
        var area=(InventoryScreenAccess)s;hash=31*(31*hash+area.hudinfo$width())+area.hudinfo$height();
        hash=31*hash+((RecipeBookScreenAccess)s).hudinfo$book().getClass().getName().hashCode();hash=31*hash+System.identityHashCode(b.hudinfo$bookMenu());
        if(s.getMenu().slots.size()<=128)for(var slot:s.getMenu().slots){hash=31*(31*(31*(31*hash+slot.index)+slot.x)+slot.y)+slot.getClass().getName().hashCode();}
        var tabs=b.hudinfo$bookTabs();hash=31*hash+tabs.size();if(tabs.size()<=64)for(var tab:tabs)hash=widgetHash(hash,tab);
        var p=(RecipeBookPageAccess)b.hudinfo$bookPage();hash=31*hash+b.hudinfo$bookPage().getClass().getName().hashCode();hash=31*hash+p.hudinfo$recipes().size();if(p.hudinfo$recipes().size()<=64)for(var button:p.hudinfo$recipes())hash=widgetHash(hash,button);if(p.hudinfo$forward()!=null)hash=widgetHash(hash,p.hudinfo$forward());if(p.hudinfo$back()!=null)hash=widgetHash(hash,p.hudinfo$back());var overlay=p.hudinfo$overlay();hash=31*hash+overlay.getClass().getName().hashCode();hash=31*hash+(overlay.isVisible()?1:0);
        if(overlay.isVisible()){var o=(RecipeBookOverlayAccess)overlay;hash=31*(31*hash+o.hudinfo$overlayX())+o.hudinfo$overlayY();hash=31*hash+o.hudinfo$overlayButtons().size();if(o.hudinfo$overlayButtons().size()<=512)for(var button:o.hudinfo$overlayButtons())hash=widgetHash(hash,button);}
        if(b.hudinfo$bookSearch()!=null)hash=widgetHash(hash,b.hudinfo$bookSearch());if(b.hudinfo$bookFilter()!=null)hash=widgetHash(hash,b.hudinfo$bookFilter());
        hash=31*hash+s.children().size();if(s.children().size()<=32)for(var c:s.children())if(c instanceof AbstractWidget w)hash=widgetHash(hash,w);
        return hash;
    }
    public record NativeSurface(Rect bounds,boolean known,boolean narrow,int signature){}
    private static Rect originalArtwork(RecipeBookAccess b){
        int bx=b.hudinfo$bookX(),by=b.hudinfo$bookY();var artwork=RecipeBookLayout.source(bx,by);
        if(b.hudinfo$bookTabs().size()<=64)for(var tab:b.hudinfo$bookTabs())if(tab.visible)artwork=RecipeBookLayout.union(artwork,new Rect(tab.getX()-3,tab.getY()-3,tab.getWidth()+6,tab.getHeight()+6));
        var overlay=((RecipeBookPageAccess)b.hudinfo$bookPage()).hudinfo$overlay();if(overlay.isVisible()){var o=(RecipeBookOverlayAccess)overlay;int count=o.hudinfo$overlayButtons().size(),cols=count<=16?4:5;artwork=RecipeBookLayout.union(artwork,new Rect(o.hudinfo$overlayX()-2,o.hudinfo$overlayY()-2,Math.min(cols,count)*25+12,((count+cols-1)/cols)*25+12));}
        return artwork;
    }
    /** Read the native Survival book even when inventory styling is off. Never bind an input adapter. */
    public static Rect visibleBook(AbstractContainerScreen<?> menu, RecipeBookComponent<?> shown) {
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() != menu || mc.player == null || mc.player.containerMenu != menu.getMenu()
                || !(menu instanceof RecipeBookScreenAccess access) || access.hudinfo$book() != shown
                || !shown.isVisible()) return null;
        var adapter = get(menu);
        if (adapter != null && adapter.active() && adapter.plan() != null) return adapter.plan().reserve();
        if (adapter == null && menu.getClass() != InventoryScreen.class) return null;
        try {
            var book = (RecipeBookAccess)shown;
            String type = adapter == null ? null : adapter.context;
            return menu instanceof AbstractRecipeBookScreen<?> screen && shape(screen,book,type)
                    ? originalArtwork(book) : null;
        } catch (RuntimeException unknown) {
            return null;
        }
    }
    /** Original, unmoved surface contract; usable independently of the requested presentation mode. */
    public NativeSurface originalSurface(){var s=screen.get();var mc=Minecraft.getInstance();if(s==null||mc.gui.screen()!=s||mc.player==null||mc.player.containerMenu!=s.getMenu()||!((RecipeBookScreenAccess)s).hudinfo$book().isVisible())return null;try{var b=book();if(!shape(s,b))return new NativeSurface(new Rect(0,0,s.width,s.height),false,true,0);return new NativeSurface(originalArtwork(b),true,((RecipeBookScreenAccess)s).hudinfo$bookNarrow()||b.hudinfo$narrow(),geometryHash(s,b));}catch(RuntimeException unknown){return new NativeSurface(new Rect(0,0,s.width,s.height),false,true,0);}}
    public boolean nativeSearchFocused(){var s=screen.get();if(s==null||!((RecipeBookScreenAccess)s).hudinfo$book().isVisible())return false;try{var search=book().hudinfo$bookSearch();return search==null||search.isFocused();}catch(RuntimeException unknown){return true;}}
    private void compute(AbstractRecipeBookScreen<?> s){
        var b=book();int bx=b.hudinfo$bookX(),by=b.hudinfo$bookY();boolean known=shape(s,b);var artwork=originalArtwork(b);
        var studio=context==null?InventoryStudioOptions.read(InventoryStudioOptions.section(settings)):ContainerScreenOptions.studio(settings,context);
        boolean own=context!=null&&ContainerScreenOptions.presentationActive(settings,context);if(own)studio=ContainerLayout.recommended(studio,width,height,settings,context,dev.hudinfo.recipe.RecipeViewer.reservedAreas());
        var options=context==null?InventoryOptions.read(settings):ContainerScreenOptions.read(settings);var original=new Rect(left,top,176,166);boolean movedSurface=context!=null&&(own||NativeWidgetOptions.read(settings,"surface").enabled());var all=new ArrayList<Rect>();if(!movedSurface)all.add(original);
        if(s instanceof InventoryScreen inv&&dev.hudinfo.inventory.InventoryInfo.effectsVisible(inv))all.add(new Rect(left+176,top,Math.max(0,width-left-176),Math.max(0,height-top)));
        var effects=s instanceof InventoryScreen inv&&dev.hudinfo.inventory.InventoryInfo.effectsVisible(inv)?List.of(all.getLast()):List.<Rect>of();var panels=context==null?InventoryStudioLayout.solve(studio,width,height,original,effects,options):own?ContainerLayout.presentation(studio,width,height,options,settings,context):ContainerLayout.solve(studio,width,height,movedSurface?new Rect(0,0,0,0):original,options);
        known&=options.mode()==InventoryOptions.Mode.CUSTOM_GRID&&panels.valid()&&CreativeOptions.valid(settings);
        if(context==null){known&=studio.enabled()&&NativeSlotOptions.valid(settings.get("nativeSlots"));var slots=NativeSlotOptions.read(NativeSlotOptions.section(settings));if(slots.requested()){var occupied=new ArrayList<Rect>(effects);for(var part:panels.ordered(studio))occupied.add(panels.get(part));var projected=NativeSlotLayout.solve(slots,width,height,original,occupied,studio.safeArea());known&=projected.valid();all.addAll(projected.groups().values());}}
        NativeWidgetLayout nativeWidgets=null;
        if(context!=null){var descriptor=ContainerScreenAdapterRegistry.byId(context).orElseThrow();known&=descriptor.matches(s);nativeWidgets=NativeWidgetLayout.solve(descriptor,settings,width,height,original,studio,panels,NativeWidgetRegistry.geometry(descriptor));if(nativeWidgets!=null){known&=nativeWidgets.valid();all.add(nativeWidgets.surface());for(var box:nativeWidgets.slots().values()){var r=box.rect();int pad=(int)Math.ceil(box.scale()*3);all.add(new Rect(r.x()-pad,r.y()-pad,r.width()+2*pad,r.height()+2*pad));}}}
        for(var part:panels.ordered(studio))all.add(panels.get(part));
        for(var child:s.children())if(child instanceof AbstractWidget w&&w.visible){var r=new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight());if(nativeWidgets!=null&&!dev.hudinfo.nearby.NearbyPanel.owns(child)&&!(child instanceof PresentationSwitchButton)&&owner.preview().browser().knownEntryBounds(s,child)==null){int x=nativeWidgets.x(r.x(),left),y=nativeWidgets.y(r.y(),top);r=new Rect(x,y,nativeWidgets.x(r.x()+r.width(),left)-x,nativeWidgets.y(r.y()+r.height(),top)-y);}all.add(r);}
        JsonObject planned=settings;if(autoPlacement){int px=width,py=height;for(var part:panels.ordered(studio)){var box=panels.get(part);px=Math.min(px,box.x());py=Math.min(py,box.y());}var safe=InventoryStudioLayout.safe(width,height,studio.safeArea());planned=settings.deepCopy();var auto=NativeWidgetOptions.edit(planned,RecipeBookLayout.ROLE);auto.addProperty("x",Math.max(0,px-219-safe.x())/(double)safe.width());auto.addProperty("y",Math.max(0,py-safe.y())/(double)safe.height());}nativeArtwork=artwork;blocked=List.copyOf(all);plan=RecipeBookLayout.solve(planned,width,height,bx,by,artwork,studio.safeArea(),blocked,((RecipeBookScreenAccess)s).hudinfo$bookNarrow()||b.hudinfo$narrow(),known);
    }
    private boolean shape(AbstractRecipeBookScreen<?> s,RecipeBookAccess b){return shape(s,b,context);}
    private static boolean shape(AbstractRecipeBookScreen<?> s,RecipeBookAccess b,String context){
        var area=(InventoryScreenAccess)s;if(area.hudinfo$width()!=176||area.hudinfo$height()!=166)return false;
        var component=((RecipeBookScreenAccess)s).hudinfo$book();if(!supportedContext(context)||component.getClass()!=(context==null||context.equals("crafting")?CraftingRecipeBookComponent.class:FurnaceRecipeBookComponent.class)||b.hudinfo$bookMenu()!=s.getMenu()||b.hudinfo$bookPage().getClass()!=RecipeBookPage.class)return false;
        if(context==null){if(s.getClass()!=InventoryScreen.class||s.getMenu().getClass()!=InventoryMenu.class||s.getMenu().slots.size()!=46)return false;for(int i=0;i<46;i++){var slot=s.getMenu().getSlot(i);if(slot.index!=i||!NativeSlotLayout.standardPosition(i,slot.x,slot.y))return false;}}else if(!ContainerScreenAdapterRegistry.byId(context).orElseThrow().matches(s))return false;
        int x=b.hudinfo$bookX(),y=b.hudinfo$bookY();var search=b.hudinfo$bookSearch();var filter=b.hudinfo$bookFilter();if(search==null||filter==null||search.getClass()!=EditBox.class||filter.getClass()!=CycleButton.class||search.getX()!=x+25||search.getY()!=y+13||search.getWidth()!=81||search.getHeight()!=14||filter.getX()!=x+110||filter.getY()!=y+12||filter.getWidth()!=26||filter.getHeight()!=16)return false;
        if(b.hudinfo$bookTabs().size()>64||s.children().size()>32)return false;int visible=0;for(var tab:b.hudinfo$bookTabs()){if(tab.getClass()!=RecipeBookTabButton.class||tab.getWidth()!=35||tab.getHeight()!=27)return false;if(tab.visible&&(tab.getX()!=x-30||tab.getY()!=y+3+27*visible++))return false;}
        var p=(RecipeBookPageAccess)b.hudinfo$bookPage();if(p.hudinfo$recipes().size()!=20||p.hudinfo$overlay().getClass()!=OverlayRecipeComponent.class)return false;for(int i=0;i<20;i++){var button=p.hudinfo$recipes().get(i);if(button.getClass()!=RecipeButton.class||button.getX()!=x+11+25*(i%5)||button.getY()!=y+31+25*(i/5)||button.getWidth()!=25||button.getHeight()!=25)return false;}
        var forward=p.hudinfo$forward();var back=p.hudinfo$back();if(forward==null||back==null||forward.getClass()!=ImageButton.class||back.getClass()!=ImageButton.class||forward.getX()!=x+93||back.getX()!=x+38||forward.getY()!=y+137||back.getY()!=y+137||forward.getWidth()!=12||back.getWidth()!=12||forward.getHeight()!=17||back.getHeight()!=17)return false;
        if(p.hudinfo$overlay().isVisible()){var overlay=(RecipeBookOverlayAccess)p.hudinfo$overlay();var buttons=overlay.hudinfo$overlayButtons();if(buttons.size()>512)return false;int columns=buttons.size()<=16?4:5;for(int i=0;i<buttons.size();i++){var button=buttons.get(i);String expected="net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent$"+(context==null||context.equals("crafting")?"OverlayCraftingRecipeButton":"OverlaySmeltingRecipeButton");if(!button.getClass().getName().equals(expected)||button.getX()!=overlay.hudinfo$overlayX()+4+25*(i%columns)||button.getY()!=overlay.hudinfo$overlayY()+5+25*(i/columns)||button.getWidth()!=24||button.getHeight()!=24)return false;}}
        for(var child:s.children())if(child!=component&&!(child instanceof AbstractButton))return false;
        return true;
    }
    public double actualX(double x){var a=owner.container();return a!=null&&a.widgets().rendering()?a.widgets().mouseX():x;}
    public double actualY(double y){var a=owner.container();return a!=null&&a.widgets().rendering()?a.widgets().mouseY():y;}
    public void beginRender(int x,int y,boolean tooltip){mx=(int)actualX(x);my=(int)actualY(y);rendering=!tooltip;this.tooltip=tooltip;}
    public void endRender(){rendering=false;tooltip=false;}
    public void transform(GuiGraphicsExtractor g){g.pose().translate(plan.bounds().x(),plan.bounds().y()).scale((float)plan.scale()).translate(-plan.source().x(),-plan.source().y());}
    public int nativeX(double x){return (int)Math.floor(plan.nativeX(x));}public int nativeY(double y){return (int)Math.floor(plan.nativeY(y));}
    public boolean contains(double x,double y){return active()&&plan.reserve().contains(x,y);}
    public boolean ownSearchFocused(){return owner.adapter()!=null&&owner.adapter().search().isFocused()||owner.container()!=null&&owner.container().search().isFocused();}
    public static void ownSearch(Object screen){var a=get(screen);if(a!=null&&a.active()){a.cancel();a.book().hudinfo$bookSearch().setFocused(false);}}
    private void takeFocus(){if(owner.adapter()!=null){owner.adapter().search().setFocused(false);owner.adapter().input().cancel();owner.adapter().nativeSlots().cancel();}if(owner.container()!=null){owner.container().search().setFocused(false);owner.container().cancel();}}
    public void newPress(){pending=false;cancelled=false;gesturePlan=null;}
    public void beginDispatch(){beforeInput();dispatch=true;visited=false;}public void endDispatch(){dispatch=false;visited=false;}
    private boolean visit(){if(dispatch&&visited)return false;if(dispatch)visited=true;return true;}
    private MouseButtonEvent mapped(MouseButtonEvent e){return new MouseButtonEvent(plan.nativeX(e.x()),plan.nativeY(e.y()),new MouseButtonInfo(e.button(),e.modifiers()));}
    private boolean retired(double x,double y){if(nativeArtwork==null||!nativeArtwork.contains(x,y)||contains(x,y))return false;for(var r:blocked)if(r.contains(x,y))return false;return true;}
    public boolean click(MouseButtonEvent e,boolean twice,BiFunction<MouseButtonEvent,Boolean,Boolean> original){
        if(!active())return original.apply(e,twice);if(!visit())return false;
        boolean hit=contains(e.x(),e.y());if(hit)takeFocus();boolean result=original.apply(mapped(e),twice);
        if(hit||result||retired(e.x(),e.y())){pending=true;cancelled=false;gestureEpoch=epoch;gesturePlan=plan;bookRevision=book().hudinfo$bookRevision();menuState=screen.get().getMenu().getStateId();page=page().hudinfo$pageIndex();((RecipeBookScreenAccess)screen.get()).hudinfo$bookCancelRelease(false);beforeInput();return true;}
        return false;
    }
    public boolean safe(){return !pending||!cancelled&&active()&&gestureEpoch==epoch&&gesturePlan==plan&&bookRevision==book().hudinfo$bookRevision()&&menuState==screen.get().getMenu().getStateId()&&page==page().hudinfo$pageIndex();}
    public boolean drag(MouseButtonEvent e,double dx,double dy,Drag original){if(!active())return pending||original.run(e,dx,dy);if(!visit())return false;if(pending&&!safe()){cancel();return true;}if(!pending)return false;original.run(mapped(e),dx/plan.scale(),dy/plan.scale());return true;}
    public boolean release(){var s=screen.get();boolean skip=s!=null&&((RecipeBookScreenAccess)s).hudinfo$bookConsumeRelease();if(!pending)return skip;pending=false;cancelled=false;gesturePlan=null;if(s!=null)s.setDragging(false);return true;}
    public boolean scroll(double x,double y){if(pending){cancel();return true;}return contains(x,y);}
    public void cancel(){if(!pending||cancelled)return;cancelled=true;var s=screen.get();if(s!=null){((RecipeBookScreenAccess)s).hudinfo$bookCancelRelease(true);s.setDragging(false);}}
    public void invalidate(){cancel();width=-1;}
    public void close(){cancel();pending=false;gesturePlan=null;blocked=List.of();plan=null;nativeArtwork=null;settings=null;screen.clear();if(current.get()==this)current.clear();}
    @FunctionalInterface public interface Drag{boolean run(MouseButtonEvent e,double dx,double dy);}
}




