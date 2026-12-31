package dev.hudinfo.inventory.studio;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.*;
import dev.hudinfo.inventory.recipe.RecipeBookScreenAccess;
import dev.hudinfo.inventory.container.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.mixin.*;
import dev.hudinfo.theme.*;
import java.lang.ref.WeakReference;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.*;

/** Exact Survival owner. Unsupported state leaves the entire original renderer and input together. */
public final class SurvivalPresentation {
    private static WeakReference<SurvivalPresentation> current=new WeakReference<>(null);
    public static final Identifier ARTWORK=Identifier.withDefaultNamespace("textures/gui/container/inventory.png");
    private final WeakReference<InventoryScreen> screen;
    private final InventoryScreenAdapter adapter;
    private final InventoryInfo owner;
    private final PresentationLease lease=new PresentationLease();
    private InventoryOptions extendedOptions = InventoryOptions.read(null);
    private PresentationSwitchButton button;
    private java.util.List<Rect> fixedInformationAreas=java.util.List.of();
    private final java.util.List<ClientSortPresentationBridge> foreign=new java.util.ArrayList<>();
    private SurvivalPresentationLayout plan;
    private dev.hudinfo.inventory.recipe.RecipeBookAdapter.NativeSurface bookSurface;
    private boolean active,ready;private net.minecraft.world.item.ItemStack foodIcon;
    private String failure="checking", saved="";
    private long revision=-1,resources=-1,rejected=-1,builds;
    private int width=-1,height=-1,left,top,signature;
    private JsonObject settings=new JsonObject();
    private InventoryOptions searchOptions=InventoryOptions.read(null);
    private ContainerPresentationOptions presentationOptions=ContainerPresentationOptions.read(null);
    private long optionsRevision=Long.MIN_VALUE, optionsStyleRevision=Long.MIN_VALUE,
        optionsInformationRevision=Long.MIN_VALUE, optionsBuilds;
    /** Parsed preferences follow the existing committed/preview dependency revisions. */
    private void refreshOptions() {
        long geometry=owner.revision(), style=owner.styleRevision(), information=owner.informationRevision("survival");
        if(geometry==optionsRevision&&style==optionsStyleRevision&&information==optionsInformationRevision)return;
        settings=owner.settings().settings;
        searchOptions=InventoryOptions.read(settings);
        extendedOptions=searchOptions.withMode(InventoryOptions.Mode.VANILLA_EXTENDED);
        presentationOptions=ContainerPresentationOptions.read(settings);
        optionsRevision=geometry;optionsStyleRevision=style;optionsInformationRevision=information;optionsBuilds++;
    }
    public long optionsBuilds(){return optionsBuilds;}
    public SurvivalPresentation(InventoryScreen screen,InventoryScreenAdapter adapter,InventoryInfo owner){this.screen=new WeakReference<>(screen);this.adapter=adapter;this.owner=owner;current=new WeakReference<>(this);}
    public static SurvivalPresentation get(Object value){if(value==null)return null;var a=current.get();return a!=null&&a.screen.get()==value&&Minecraft.getInstance().gui.screen()==value?a:null;}
    public boolean active(){return active;}
    public boolean ready(){return ready;}
    public String failure(){return failure;}
    public long builds(){return builds;}
    public SurvivalPresentationLayout plan(){return plan;}
    public boolean vanilla(){refreshOptions();return lease.temporary()==ContainerPresentationController.Mode.VANILLA||lease.temporary()==null&&searchOptions.mode()==InventoryOptions.Mode.VANILLA;}
    public boolean requested(){refreshOptions();return lease.temporary()==ContainerPresentationController.Mode.TRUE_CUSTOM||lease.temporary()==null&&presentationOptions.enabled()&&searchOptions.mode()==InventoryOptions.Mode.CUSTOM_GRID;}
    public boolean engaged(){return requested()||lease.temporary()==ContainerPresentationController.Mode.VANILLA;}
    public void bind(){button=new PresentationSwitchButton(()->owner.style(InventoryPart.GRID),b->toggle(false));Screens.getWidgets(screen.get()).add(button);}
    public static boolean exact(InventoryScreen s){
        var c=Minecraft.getInstance();if(c.player==null||s.getClass()!=InventoryScreen.class||s.getMenu().getClass()!=InventoryMenu.class||s.getMenu()!=c.player.inventoryMenu||s.getMenu()!=c.player.containerMenu||s.getMenu().containerId!=0||s.getMenu().slots.size()!=46)return false;
        if(s.getMenu().getGridWidth()!=2||s.getMenu().getGridHeight()!=2||s.getMenu().getResultSlot()!=s.getMenu().getSlot(0))return false;
        if(!(s.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents title)||!title.getKey().equals("container.crafting")||title.getArgs().length!=0||!s.getTitle().getSiblings().isEmpty())return false;
        var a=(InventoryScreenAccess)s;if(a.hudinfo$width()!=176||a.hudinfo$height()!=166)return false;
        var book=((RecipeBookScreenAccess)s).hudinfo$book();if(book.getClass()!=CraftingRecipeBookComponent.class)return false;
        for(int id=0;id<46;id++){var slot=s.getMenu().getSlot(id);String expected=id==0?ResultSlot.class.getName():id<=4?Slot.class.getName():id<=8?ArmorSlot.class.getName():id==45?"net.minecraft.world.inventory.InventoryMenu$1":Slot.class.getName();
            if(slot.index!=id||!slot.getClass().getName().equals(expected)||!NativeSlotLayout.standardPosition(id,slot.x,slot.y))return false;
            if(id==0&&slot.container.getClass()!=ResultContainer.class)return false;
            if(id>=1&&id<=4&&(slot.container.getClass()!=TransientCraftingContainer.class||slot.container!=s.getMenu().getSlot(1).container||slot.getContainerSlot()!=id-1||slot.container.getContainerSize()!=4))return false;
            if(id>=5){int index=id<=8?39-(id-5):id==45?40:id<=35?id:id-36;if(slot.container!=c.player.getInventory()||slot.getContainerSlot()!=index)return false;}
        }return true;
    }
    private ImageButton recipeButton(){
        var s=screen.get();if(s==null)return null;var a=(InventoryScreenAccess)s;
        ImageButton result=null;for(var child:s.children())if(child.getClass()==ImageButton.class){var b=(ImageButton)child;
            var projected=plan==null?null:plan.nativeLayout().groups().get(NativeSlotOptions.Part.RECIPE_BUTTON);
            boolean nativeBounds=b.getX()==a.hudinfo$left()+104&&b.getY()==s.height/2-22&&b.getWidth()==20&&b.getHeight()==18;
            boolean mapped=projected!=null&&b.getX()==projected.x()&&b.getY()==projected.y()&&b.getWidth()==projected.width()&&b.getHeight()==projected.height();
            if(nativeBounds||mapped){if(result!=null)return null;result=b;}
        }return result;
    }
    public boolean live(){var c=Minecraft.getInstance();return screen.get()!=null&&c.gui.screen()==screen.get()&&c.player!=null&&c.level!=null&&owner.presentationAvailable();}
    public void prepare(){
        refreshOptions();
        var s=screen.get();if(s==null)return;if(Minecraft.getInstance().player==null){ready=false;active=false;if(button!=null)button.visible=false;return;}var a=(InventoryScreenAccess)s;
        bookSurface=owner.recipeBook()==null?null:owner.recipeBook().originalSurface();
        int hash=bookSurface==null?1:bookSurface.signature();for(var child:s.children()){if(child==button||(dev.hudinfo.nearby.NearbyPanel.owns(child)||safeKnownEntry(child)))continue;hash=31*hash+System.identityHashCode(child);if(child instanceof AbstractWidget w){hash=31*hash+w.getX();hash=31*hash+w.getY();hash=31*hash+w.getWidth();hash=31*hash+w.getHeight();}}
        hash=31*hash+(((RecipeBookScreenAccess)s).hudinfo$book().isVisible()?1:0);hash=31*hash+(!Minecraft.getInstance().player.getActiveEffects().isEmpty()?1:0);
        boolean changed=revision!=owner.revision("survival")||resources!=owner.resourceRevision()||width!=s.width||height!=s.height||left!=a.hudinfo$left()||top!=a.hudinfo$top()||signature!=hash;
        if(changed){
            if(left!=a.hudinfo$left()||top!=a.hudinfo$top()){for(var value:foreign)value.restore();foreign.clear();}
            revision=owner.revision("survival");resources=owner.resourceRevision();width=s.width;height=s.height;left=a.hudinfo$left();top=a.hudinfo$top();signature=hash;builds++;

            String next=searchOptions.mode()+":"+presentationOptions.enabled();
            if(!saved.isEmpty()&&!saved.equals(next))lease.clear();saved=next;
            fixedInformationAreas=fixedBrowserAreas();plan=SurvivalPresentationLayout.solve(settings,width,height);if(bookSurface!=null&&bookSurface.known()&&!bookSurface.narrow())plan=plan.beside(bookSurface.bounds(),width,height);failure=validate();ready=failure.isEmpty();
        }
        // Slot identity/geometry is checked on every transition and input preparation, not just by count.
        if(!exact(s)){failure="unknown_menu";ready=false;}
        active=live()&&ready&&requested();
        if(active){int x=plan.bounds().x()+plan.bounds().width()-6;for(var value:foreign){var rect=value.original();x-=rect.width();value.project(new Rect(x,plan.bounds().y()+4,rect.width(),rect.height()));x-=4;}}else for(var value:foreign)value.restore();
        updateButton();
    }
    private boolean safeKnownEntry(Object child){var s=screen.get();if(s==null||plan==null)return false;var r=owner.preview().browser().knownEntryBounds(s,child);return r!=null&&!r.intersects(plan.bounds());}
    private String validate(){
        var s=screen.get();if(!exact(s))return "unknown_menu";
        if(ClientSortPresentationBridge.detachedOverlay())return "external_inventory_overlay";
        // New optional projection is not admitted after a paired native shutdown regression.
        if(net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("inventorysorter").map(m->m.getMetadata().getVersion().getFriendlyString().equals("3.0.1")).orElse(false))return "inventory_sorter_shutdown";
        if(rejected==resources)return "foreign_artwork";
        if(!plan.valid())return plan.error();
        // Preserve a whole native host when custom sections plus the search header cannot fit.
        if(plan.bounds().height()>s.height-8)return "safe_area";
        // Native book pages/search/placement are retained as a whole original state.
        if(((RecipeBookScreenAccess)s).hudinfo$book().isVisible()&&(bookSurface==null||!bookSurface.known()||bookSurface.narrow()))return "recipe_unsupported";
        if(!Minecraft.getInstance().player.getActiveEffects().isEmpty())return "foreign_geometry";
        if(recipeButton()==null)return "foreign_widget";
        // Admission follows the actual native artwork identity, not unrelated resource-pack rule files.
        var book=((RecipeBookScreenAccess)s).hudinfo$book();var recipe=recipeButton();
        var currentChildren=s.children();for(var bridge:foreign)if(currentChildren.stream().noneMatch(bridge::is)||!bridge.unchanged()){for(var value:foreign)value.restore();foreign.clear();return "foreign_geometry";}
        for(var child:currentChildren){
            if(child==button||child==book||child==recipe||(dev.hudinfo.nearby.NearbyPanel.owns(child)||safeKnownEntry(child)))continue;
            if(!ClientSortPresentationBridge.recognized(child))return "foreign_widget";
            if(foreign.stream().noneMatch(v->v.is(child)))return "checking";
        }
        if(foreign.size()>4)return "foreign_geometry";
        return "";
    }
    public ClientSortPresentationBridge.RenderScope beginWidget(Object child){if(active)for(var value:foreign)if(value.is(child))return value.beginRender();return ClientSortPresentationBridge.NONE;}
    public boolean foreignAt(double x,double y){if(active&&bookSurface!=null&&bookSurface.known()&&bookSurface.bounds().contains(x,y))return true;if(active)for(var value:foreign)if(value.target()!=null&&value.target().contains(x,y))return true;return false;}
    /** Capture dynamic foreign bounds only after their original native render pass. */
    public void observeNativeFrame(){var s=screen.get();if(active||s==null||!foreign.isEmpty())return;var captured=new java.util.ArrayList<ClientSortPresentationBridge>();var book=((RecipeBookScreenAccess)s).hudinfo$book();var recipe=recipeButton();for(var child:s.children()){if(child==button||child==book||child==recipe||(dev.hudinfo.nearby.NearbyPanel.owns(child)||safeKnownEntry(child)))continue;if(!ClientSortPresentationBridge.recognized(child))return;var bridge=ClientSortPresentationBridge.capture((AbstractWidget)child,s.width,s.height);if(bridge==null)return;captured.add(bridge);}if(!captured.isEmpty()){foreign.addAll(captured);revision=-1;}}
    public void invalidate(){revision=-1;active=false;for(var value:foreign)value.restore();}
    public void rejectArtwork(){rejected=owner.resourceRevision();ready=false;active=false;failure="foreign_artwork";}
    private ContainerPresentationController.Mode currentMode() {
        if (active) return ContainerPresentationController.Mode.TRUE_CUSTOM;
        if (vanilla() || requested() || !adapter.presentationHasPanel()) return ContainerPresentationController.Mode.VANILLA;
        return lease.temporary() != ContainerPresentationController.Mode.EXTENDED
            && searchOptions.mode() == InventoryOptions.Mode.CUSTOM_GRID
            ? ContainerPresentationController.Mode.LEGACY_CUSTOM : ContainerPresentationController.Mode.EXTENDED;
    }

    private ContainerPresentationController.Mode nextMode() {
        var current=currentMode();
        if(current==ContainerPresentationController.Mode.VANILLA)return extendedFailure().isEmpty()?ContainerPresentationController.Mode.EXTENDED:ready?ContainerPresentationController.Mode.TRUE_CUSTOM:ContainerPresentationController.Mode.EXTENDED;
        if(current==ContainerPresentationController.Mode.EXTENDED&&ready)return ContainerPresentationController.Mode.TRUE_CUSTOM;
        return ContainerPresentationController.Mode.VANILLA;
    }

    private String extendedFailure() {
        var s = screen.get();
        if (!exact(s)) return "unknown_menu";
        if (bookSurface != null) return "recipe_unsupported";
        var area = (InventoryScreenAccess) s;
        return adapter.extendedLayout().visible() ? "" : "safe_area";
    }

    private String modeFailure(ContainerPresentationController.Mode target) {
        return switch (target) {
            case TRUE_CUSTOM -> failure;
            case EXTENDED -> extendedFailure();
            default -> "";
        };
    }

    public InventoryOptions effectiveOptions() {
        refreshOptions();
        return lease.temporary() == ContainerPresentationController.Mode.EXTENDED ? extendedOptions : searchOptions;
    }

    public boolean toggle(boolean press) { return toggle(press, false); }

    private boolean toggle(boolean press, boolean alternate) {
        prepare();
        var s = screen.get();
        var target = alternate ? ContainerPresentationController.Mode.EXTENDED : nextMode();
        boolean safe = live() && target != currentMode() && modeFailure(target).isEmpty()
            && !owner.preview().ownsKeyboard() && PresentationLease.idle(owner,s,adapter.input().holding()||adapter.nativeSlots().holding(),owner.recipeBook()!=null&&owner.recipeBook().pending(),press)
            && !Minecraft.getInstance().options.keyDebugModifier.isDown()
            && (press || !adapter.search().isFocused() && PresentationLease.focusAllowed(s)
                && (owner.recipeBook()==null || !owner.recipeBook().nativeSearchFocused()));
        if (!safe) return false;
        lease.select(target);
        active = false;
        adapter.presentationChanged();
        prepare();
        return true;
    }
    private boolean foreignOverlap(Rect box){var s=screen.get();for(var child:s.children())if(child!=button){if(child==((RecipeBookScreenAccess)s).hudinfo$book()){if(((RecipeBookScreenAccess)s).hudinfo$book().isVisible()&&(bookSurface==null||!bookSurface.known()||box.intersects(bookSurface.bounds())))return true;continue;}if(!(child instanceof AbstractWidget w)||w.visible&&box.intersects(new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight())))return true;}return false;}
    public Rect bookBounds(){return bookSurface!=null&&bookSurface.known()?bookSurface.bounds():null;}
    public Rect searchArea() {
        if (!active) return null;
        var options = inventoryOptions();
        if (options.categories() || options.sorting() || options.search() || options.count()) {
            boolean reserveContents=screen.get().height<400&&ContainerPreviewOptions.read(ContainerPreviewOptions.section(settings)).enabled();
            for (int height : reserveContents?new int[]{136,82}:new int[]{208,136,82}) {
                var area = ModeControlPlacement.find(screen.get(), plan.bounds(), 152, height, 0, 0, this::safeSearchArea);
                if (area != null) return area;
            }
        }
        if(!options.search())return null;
        var beside=ModeControlPlacement.find(screen.get(),plan.bounds(),128,31,0,0,this::safeSearchArea);
        if(beside!=null)return beside;
        var b=plan.bounds();double scale=plan.scale();
        var inline=new Rect(b.x()+(int)Math.round(122*scale),b.y()+(int)Math.round(3*scale),(int)Math.round(134*scale),(int)Math.round(18*scale));
        return safeSearchArea(inline)?inline:null;
    }
    public InventoryOptions inventoryOptions() { refreshOptions(); return searchOptions; }
    public boolean safeSearchArea(Rect area) {
        var control = controlBounds();
        if(!active||control!=null&&area.intersects(control)||overlapsPreview(area)||foreignOverlap(area))return false;
        for(var fixed:fixedInformationAreas)if(area.intersects(fixed))return false;
        var b=plan.bounds();double scale=plan.scale();
        boolean header=area.x()>=b.x()+Math.round(120*scale)&&area.x()+area.width()<=b.x()+Math.round(258*scale)
            &&area.y()>=b.y()+2&&area.y()+area.height()<=b.y()+Math.round(23*scale);
        return header||controlSafe(area);
    }
    public boolean searchFocusAllowed() {
        var value = screen.get();
        return PresentationLease.idle(owner, value, adapter.input().holding() || adapter.nativeSlots().holding(),
            owner.recipeBook() != null && owner.recipeBook().pending(), true);
    }
    public Rect controlBounds(){return button!=null&&button.visible?new Rect(button.getX(),button.getY(),button.getWidth(),button.getHeight()):null;}
    public boolean controlAt(double x,double y){return button!=null&&button.visible&&x>=button.getX()&&y>=button.getY()&&x<button.getX()+button.getWidth()&&y<button.getY()+button.getHeight();}
    public boolean click(MouseButtonEvent e){
        prepare();if(button!=null&&button.visible&&!controlSafe(new Rect(button.getX(),button.getY(),button.getWidth(),button.getHeight())))button.place(null,false);
        if(!controlAt(e.x(),e.y()))return false;owner.captureModePress(screen.get(),e,new Rect(button.getX(),button.getY(),button.getWidth(),button.getHeight()),
            box->!foreignOverlap(box)&&!overlapsPreview(box));
        if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)
            toggle(true, e.hasShiftDown());
        return true;
    }
    public Rect nativeEffectsBounds(){var s=screen.get();var player=Minecraft.getInstance().player;if(s==null||player==null||player.getActiveEffects().isEmpty())return null;var a=(InventoryScreenAccess)s;return new Rect(a.hudinfo$left()+a.hudinfo$width(),a.hudinfo$top(),Math.max(0,s.width-a.hudinfo$left()-a.hudinfo$width()),Math.max(0,s.height-a.hudinfo$top()));}
    /** Existing fixed information cards own their configured space before this optional control. */
    private java.util.List<Rect> fixedBrowserAreas(){
        var preview=ContainerPreviewOptions.read(ContainerPreviewOptions.section(settings));
        var browser=ContainerBrowserOptions.read(settings);
        if(!preview.enabled()||!browser.enabled())return java.util.List.of();
        int safe=InventoryStudioOptions.read(InventoryStudioOptions.section(settings)).safeArea();
        var result=new java.util.ArrayList<Rect>(2);
        for(String role:java.util.List.of(ContainerBrowserOptions.HOVER,ContainerBrowserOptions.PINNED)){
            if(role.equals(ContainerBrowserOptions.HOVER)&&!browser.hover()||role.equals(ContainerBrowserOptions.PINNED)&&(!browser.pinned()||!ContainerInteractionOptions.read(ContainerInteractionOptions.section(settings)).pinned()))continue;
            var geometry=ContainerBrowserOptions.layout(settings,role);
            if(geometry.enabled())result.add(geometry.bounds(width,height,safe));
        }
        return java.util.List.copyOf(result);
    }
    private boolean overlapsPreview(Rect box){
        var frame=owner.preview().frame();
        var card=owner.preview().card();
        return frame!=null&&box.intersects(frame.bounds())||card!=null&&box.intersects(card.bounds());
    }
    private boolean controlSafe(Rect box){var s=screen.get();for(var area:dev.hudinfo.recipe.RecipeViewer.reservedAreas())if(area.intersects(box))return false;if(overlapsPreview(box))return false;for(var area:fixedInformationAreas)if(box.intersects(area))return false;if(!engaged()){for(var area:adapter.panelAreas())if(box.intersects(area))return false;for(var area:adapter.nativeSlots().reserved())if(box.intersects(area))return false;var hover=adapter.studioBounds(InventoryPart.PREVIEW);if(hover!=null&&box.intersects(hover))return false;var pinned=adapter.studioBounds(InventoryPart.PINNED);if(pinned!=null&&box.intersects(pinned))return false;}var effects=nativeEffectsBounds();if(effects!=null&&box.intersects(effects))return false;if(box.x()<4||box.y()<4||box.x()+box.width()>s.width-4||box.y()+box.height()>s.height-4||foreignOverlap(box))return false;if(!active){var a=(InventoryScreenAccess)s;return !box.intersects(new Rect(a.hudinfo$left(),a.hudinfo$top(),a.hudinfo$width(),a.hudinfo$height()));}if(!box.intersects(plan.bounds()))return true;
        var style=owner.style(InventoryPart.GRID);var title=Component.translatable("container.inventory");int textEnd=plan.bounds().x()+(int)Math.ceil((18+dev.hudinfo.theme.NativeTypography.font().width(title)*style.textScale)*plan.scale());if(box.x()<textEnd||box.x()+box.width()>plan.bounds().x()+plan.bounds().width()-4||box.y()<plan.bounds().y()+2||box.y()+box.height()>plan.bounds().y()+Math.floor(24*plan.scale()))return false;
        for(var slot:plan.nativeLayout().slots().values())if(box.intersects(slot.rect()))return false;for(var bridge:foreign)if(bridge.target()!=null&&box.intersects(bridge.target()))return false;return true;
    }
    public String inputFailure(boolean press){var k=PresentationLease.keyboard(owner);return !k.isEmpty()?k:PresentationLease.reason(owner,screen.get(),adapter.input().holding()||adapter.nativeSlots().holding(),owner.recipeBook()!=null&&owner.recipeBook().pending(),press);}
    private void updateButton(){
        if (button == null || plan == null) return;
        var s = screen.get();
        var options = presentationOptions;
        var nativeBounds = (InventoryScreenAccess)s;
        var surface = active ? plan.bounds() : new Rect(nativeBounds.hudinfo$left(), nativeBounds.hudinfo$top(),
            nativeBounds.hudinfo$width(), nativeBounds.hudinfo$height());
        var box = options.switchVisible() && exact(s)
            ? ModeControlPlacement.findMode(s,surface,currentMode(),options.scale(),options.x(),options.y(),this::controlSafe)
            : null;
        var current = currentMode();
        var next = nextMode();
        var problem = modeFailure(next);
        boolean alternate = next != ContainerPresentationController.Mode.EXTENDED && current != ContainerPresentationController.Mode.EXTENDED;
        String extended = alternate ? extendedFailure() : "";
        boolean idle = PresentationLease.idle(owner,s,adapter.input().holding()||adapter.nativeSlots().holding(),
            owner.recipeBook()!=null&&owner.recipeBook().pending(),false)
            && !Minecraft.getInstance().options.keyDebugModifier.isDown() && !owner.preview().ownsKeyboard();
        button.place(box, idle && (problem.isEmpty() || alternate && extended.isEmpty()));
        var wanted=lease.temporary()!=null?lease.temporary():switch(searchOptions.mode()){case VANILLA->ContainerPresentationController.Mode.VANILLA;case VANILLA_EXTENDED->ContainerPresentationController.Mode.EXTENDED;case CUSTOM_GRID->presentationOptions.enabled()?ContainerPresentationController.Mode.TRUE_CUSTOM:ContainerPresentationController.Mode.LEGACY_CUSTOM;};
        button.requested(wanted,options.scale(),box);
        button.describe(current, next, !idle && problem.isEmpty() ? inputFailure(false) : problem, alternate, extended,
            !ready && next != ContainerPresentationController.Mode.TRUE_CUSTOM ? failure : "");
    }
    public boolean recipeControl(Object child){return child==recipeButton();}
    public int modelBackground(){var style=owner.style(InventoryPart.GRID);return ThemeStyle.argb(style.background,owner.settings().layout.opacity*style.backgroundOpacity);}
    /** Owned labels are input obstacles for small contextual controls; slots retain their original projection. */
    public java.util.List<Rect> labelAreas(){if(!active||plan==null)return java.util.List.of();var r=plan.bounds();double s=plan.scale();return java.util.List.of(new Rect(r.x()+(int)(8*s),r.y()+(int)(24*s),(int)(132*s),(int)Math.ceil(82*s)),new Rect(r.x(),r.y(),r.width(),(int)Math.ceil(23*s)),new Rect(r.x()+(int)(140*s),r.y()+(int)(24*s),(int)(100*s),(int)Math.ceil(15*s)),new Rect(r.x()+(int)(8*s),r.y()+(int)(108*s),(int)(232*s),(int)Math.ceil(15*s)),new Rect(r.x()+(int)(8*s),r.y()+(int)(190*s),(int)(232*s),(int)Math.ceil(14*s)));}
    public void background(GuiGraphicsExtractor g){
        if(!active)return;var r=plan.bounds();var style=owner.style(InventoryPart.GRID);double alpha=owner.settings().layout.opacity;
        g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y()).scale((float)plan.scale());
            NativeSurface.panel(g,0,0,SurvivalPresentationLayout.WIDTH,SurvivalPresentationLayout.HEIGHT,ThemeStyle.argb(style.background,alpha*style.backgroundOpacity),ThemeStyle.argb(style.border,alpha*.5),ThemeStyle.argb(style.accent,alpha),true);
            NativeSurface.panel(g,8,26,124,79,ThemeStyle.argb(style.background,alpha*.65),0,0,false);
            NativeSurface.panel(g,140,26,100,79,ThemeStyle.argb(style.background,alpha*.65),0,0,false);
            g.fill(12,104,236,105,ThemeStyle.argb(style.border,alpha*.22));
            label(g,style,Component.translatable("container.inventory"),12,7,145,12,false);
            label(g,style,Component.translatable("container.crafting"),148,28,86,9,false);
            label(g,style,Component.literal("→"),196,52,14,14,true);
            label(g,style,Component.translatable("hudinfo.inventory.items_section"),16,108,216,8,false);
            label(g,style,Component.translatable("hudinfo.inventory.hotbar"),16,195,216,8,false);
            var player=Minecraft.getInstance().player;if(player!=null){label(g,style,Component.literal("\u2665 "+(int)Math.ceil(player.getHealth())),177,82,30,8,false);if(foodIcon==null)foodIcon=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_BEEF);g.pose().pushMatrix();try{g.pose().translate(210,82).scale(.5f);g.item(foodIcon,0,0);}finally{g.pose().popMatrix();}label(g,style,Component.literal(Integer.toString(player.getFoodData().getFoodLevel())),222,82,15,8,false);label(g,style,Component.literal("XP "+player.experienceLevel),177,94,60,7,true);g.fill(177,102,236,104,ThemeStyle.argb(style.border,alpha*.35));g.fill(177,102,177+(int)(59*player.experienceProgress),104,ThemeStyle.argb(style.accent,alpha));}
        }finally{g.pose().popMatrix();}
    }
    private void label(GuiGraphicsExtractor g,ThemeStyle style,Component text,int x,int y,int width,int height,boolean accent){var font=dev.hudinfo.theme.NativeTypography.font();double fit=Math.min(style.textScale,height/(double)dev.hudinfo.theme.NativeTypography.lineHeight(font));var clipped=font.substrByWidth(text,Math.max(0,(int)(width/fit)));g.pose().pushMatrix();try{g.pose().translate(x,y).scale((float)(fit/style.textScale));new HudPainter(g,font,style,owner.settings().layout.opacity).text(net.minecraft.locale.Language.getInstance().getVisualOrder(clipped),0,0,accent);}finally{g.pose().popMatrix();}}
    public void well(GuiGraphicsExtractor g, Slot slot, boolean hovered) {
        var style = owner.style(InventoryPart.GRID);
        double opacity = owner.settings().layout.opacity;
        NativeSurface.well(g,slot.x-1,slot.y-1,18,18,ThemeStyle.argb(style.background,opacity*.95),ThemeStyle.argb(style.border,opacity*.7),ThemeStyle.argb(style.accent,opacity),hovered,slot.index==0);
        if (slot.hasItem()) {
            new HudPainter(g, dev.hudinfo.theme.NativeTypography.font(), style, opacity)
                .itemWell(slot.getItem(), slot.x, slot.y, hovered, adapter.survivalSearchMatches(slot.index));
        }
    }
    public void close(){for(var value:foreign)value.restore();foreign.clear();if(button!=null&&screen.get()!=null)Screens.getWidgets(screen.get()).remove(button);button=null;lease.clear();active=false;screen.clear();}
}
