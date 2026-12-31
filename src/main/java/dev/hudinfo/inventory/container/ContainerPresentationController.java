package dev.hudinfo.inventory.container;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.InventoryInfo;
import dev.hudinfo.mixin.InventoryScreenAccess;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import java.lang.ref.WeakReference;
import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;


/** One screen/menu lease. Presentation requests never write config, slots, cursor or packets. */
public final class ContainerPresentationController {
    public enum Mode { VANILLA, EXTENDED, LEGACY_CUSTOM, TRUE_CUSTOM }
    private final ContainerScreenAdapter adapter;private final InventoryInfo owner;
    private final ContainerPresentationDescriptor descriptor;
    private final List<ClientSortPresentationBridge> foreign=new ArrayList<>();
    private final List<WeakReference<Object>> children=new ArrayList<>();
    private final List<WeakReference<Object>> preparedChildren=new ArrayList<>();
    private PresentationSwitchButton button;private final PresentationLease lease=new PresentationLease();private Mode savedDesired=Mode.VANILLA;private long epoch,resources=Long.MIN_VALUE;
    private String savedMode="",failure="checking";private boolean observed,bridgeReady,resourceSafe,active,ready;
    private JsonObject settings=new JsonObject();
    private InventoryStudioOptions studio;private InventoryStudioLayout candidate;
    private String extendedFailure = "checking";
    private List<Rect> preparedStrip=List.of();
    private List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> preparedReservations=List.of(); private ExtendedCheck extendedCheck; private JsonObject preparedBase,effectiveBase,effectiveValue;private int preparedWidth=-1,preparedHeight=-1;private long preparedEpoch=-1,effectiveEpoch=-1,rejectedArtwork=Long.MIN_VALUE;
    public ContainerPresentationController(ContainerScreenAdapter adapter,InventoryInfo owner){this.adapter=adapter;this.owner=owner;descriptor=ContainerPresentationDescriptor.find(adapter.id()).orElse(null);}
    public void restoreSelection(Mode mode,String saved){if(!savedMode.equals(saved))return;lease.select(mode);owner.rememberPresentation(adapter.screen(),mode,savedMode);epoch++;adapter.presentationChanged();}
    public boolean supported(){return descriptor!=null;}public boolean active(){return active;}public boolean ready(){return ready;}
    public String failure(){return failure;}
    public String progressStyle(){var p=settings.get("presentation");return p instanceof JsonObject j&&j.get("progressStyle") instanceof JsonPrimitive v?v.getAsString():"NATIVE";}public long epoch(){return epoch;}public InventoryStudioLayout candidate(){return candidate;}
    // The validated presentation is also the geometry used for the projected
    // controls and native slot hit boxes. Never solve a second version against
    // the old positions of controls which this presentation itself relocates.
    InventoryStudioOptions preparedStudio(){return studio;}
    public Mode desired(){return lease.temporary()!=null?lease.temporary():savedDesired;}
    public boolean requested(){return supported()&&desired()==Mode.TRUE_CUSTOM;}
    public void bind(){if(!hasControl())return;button=new PresentationSwitchButton(adapter::presentationStyle,b->requestToggle(false));Screens.getWidgets(adapter.screen()).add(button);}
    public static boolean supportsControl(String id) {
        return ContainerScreenAdapterRegistry.byId(id).isPresent();
    }

    private boolean hasControl(){return supportsControl(adapter.id());}

    public Mode currentMode() {
        return active ? Mode.TRUE_CUSTOM : adapter.custom() ? Mode.LEGACY_CUSTOM
            : adapter.extended() ? Mode.EXTENDED : Mode.VANILLA;
    }

    private Mode nextMode() {
        var current=currentMode();
        if(current==Mode.VANILLA)return extendedFailure.isEmpty()?Mode.EXTENDED:supported()&&ready?Mode.TRUE_CUSTOM:Mode.EXTENDED;
        if(current==Mode.EXTENDED&&supported()&&ready)return Mode.TRUE_CUSTOM;
        return Mode.VANILLA;
    }

    private String modeFailure(Mode mode) {
        return switch (mode) {
            case VANILLA -> "";
            case EXTENDED -> extendedFailure;
            case TRUE_CUSTOM -> failure;
            case LEGACY_CUSTOM -> "profile_only";
        };
    }

    private List<Object> foreignChildren(){var s=adapter.screen();if(s==null)return List.of();return s.children().stream().filter(v->v!=button).filter(v->!nativeChild(v)).map(v->(Object)v).toList();}
    private boolean nativeChild(Object child){
        if(dev.hudinfo.nearby.NearbyPanel.owns(child))return true;
        var ownEntry=owner.preview().browser().knownEntryBounds(adapter.screen(),child);if(ownEntry!=null){if(candidate!=null&&studio!=null)return owner.preview().browser().placeKnownEntry(adapter.screen(),child,candidate.ordered(studio).stream().map(candidate::get).toList());var a=(InventoryScreenAccess)adapter.screen();return !ownEntry.intersects(new Rect(a.hudinfo$left(),a.hudinfo$top(),a.hudinfo$width(),a.hudinfo$height()));}
        if(descriptor==null||!descriptor.station())return false;
        var screen=adapter.screen();var bounds=(InventoryScreenAccess)screen;
        if(NativeWidgetRegistry.craftingWidget(child,screen,bounds.hudinfo$left(),bounds.hudinfo$top()))return true;
        return child instanceof RecipeBookComponent<?>||child.getClass()==ImageButton.class||descriptor.id().equals("anvil")&&child.getClass()==EditBox.class;
    }
    private boolean sameChildren(List<Object> values){if(values.size()!=children.size())return false;for(int i=0;i<values.size();i++)if(children.get(i).get()!=values.get(i))return false;return true;}
    private boolean preparedChildrenUnchanged(){
        var screen=adapter.screen();if(screen==null)return preparedChildren.isEmpty();
        int i=0;for(var child:screen.children())if(child!=button&&!nativeChild(child)){
            if(i>=preparedChildren.size()||preparedChildren.get(i++).get()!=child)return false;
        }
        return i==preparedChildren.size();
    }
    private boolean bridgesUnchanged(){for(var bridge:foreign)if(!bridge.unchanged())return false;return true;}

    private boolean samePreparedChildren(List<Object> values){if(values.size()!=preparedChildren.size())return false;for(int i=0;i<values.size();i++)if(preparedChildren.get(i).get()!=values.get(i))return false;return true;}
    public void invalidate(){restore();observed=false;bridgeReady=false;ready=false;extendedCheck=null;resources=Long.MIN_VALUE;epoch++;updateButton();}
    public void rejectArtwork(){rejectedArtwork=owner.resourceRevision();fail("foreign_artwork");adapter.nativeFallback();}
    public void close(){restore();foreign.clear();children.clear();preparedChildren.clear();if(button!=null&&adapter.screen()!=null)Screens.getWidgets(adapter.screen()).remove(button);button=null;lease.clear();candidate=null;}
    private void restore(){for(var value:foreign)value.restore();active=false;}
    public void suspend(){restore();}
    private void fail(String reason){failure=reason;ready=false;restore();updateButton();}
    public JsonObject effective(JsonObject base){if(lease.temporary()==null)return base;if(effectiveBase==base&&effectiveEpoch==epoch)return effectiveValue;var result=base.deepCopy();if(lease.temporary()==Mode.VANILLA)result.addProperty("inventoryMode","VANILLA");else if(lease.temporary()==Mode.EXTENDED)result.addProperty("inventoryMode","VANILLA_EXTENDED");else if(lease.temporary()==Mode.LEGACY_CUSTOM)result.addProperty("inventoryMode","CUSTOM_GRID");else if(lease.temporary()==Mode.TRUE_CUSTOM){result.addProperty("inventoryMode","CUSTOM_GRID");ContainerPresentationOptions.edit(result).addProperty("enabled",true);}effectiveBase=base;effectiveEpoch=epoch;return effectiveValue=result;}
    private record ExtendedCheck(JsonObject base, int width, int height, int left, int top, String failure) {}

    private void prepareExtended(JsonObject base) {
        var screen = adapter.screen();
        var bounds = (InventoryScreenAccess) screen;
        int left = bounds.hudinfo$left(), top = bounds.hudinfo$top();
        if (extendedCheck == null || extendedCheck.base() != base || extendedCheck.width() != screen.width
                || extendedCheck.height() != screen.height || extendedCheck.left() != left || extendedCheck.top() != top) {
            extendedCheck = new ExtendedCheck(base, screen.width, screen.height, left, top, adapter.extendedFailure(base));
        }
        extendedFailure = adapter.extendedBookBlocked() ? "recipe_unsupported" : extendedCheck.failure();
    }

    public void prepare(JsonObject base){
        if(!hasControl())return;
        var s=adapter.screen();
        // The adapter supplies a new effective snapshot on config or context changes.
        // Missing protocol settings mean Vanilla, independently of the Survival inventory.
        if (settings != base) {
            settings = base;
            var mode = ContainerScreenOptions.read(base, adapter.id()).mode();
            boolean own = supported() && ContainerPresentationOptions.read(base).enabled();
            String next = supported() ? mode.name() + ":" + own : mode.name();
            if (!savedMode.isEmpty() && !savedMode.equals(next)) {
                lease.clear();
                owner.forgetPresentation(s);
                epoch++;
            }
            savedMode = next;
            savedDesired = switch (mode) {
                case VANILLA -> Mode.VANILLA;
                case VANILLA_EXTENDED -> Mode.EXTENDED;
                case CUSTOM_GRID -> own ? Mode.TRUE_CUSTOM : Mode.LEGACY_CUSTOM;
            };
        }
        if(ClientSortPresentationBridge.detachedOverlay()){
            lease.clear();owner.forgetPresentation(s);preparedBase=null;extendedFailure="external_inventory_overlay";fail("external_inventory_overlay");return;
        }
        prepareExtended(base);
        if(!supported()){
            ready=extendedFailure.isEmpty();
            failure=extendedFailure;
            updateButton();
            return;
        }
        if(adapter.extendedBookBlocked()){preparedBase=null;fail("recipe_unsupported");return;}
        boolean nativeGeometryChanged=descriptor.station()&&adapter.widgets().childrenChanged(s);
        var reservations=dev.hudinfo.recipe.RecipeViewer.reservedAreas();
        var strip=dev.hudinfo.menu.MenuOwners.foreignAreas(s);
        if(dev.hudinfo.menu.MenuOwners.foreignUnknown(s)){preparedBase=null;fail("foreign_geometry");return;}
        boolean same=preparedStrip.equals(strip)&&preparedReservations.equals(reservations)&&!nativeGeometryChanged&&preparedChildrenUnchanged()&&bridgesUnchanged();
        if(preparedBase==base&&preparedEpoch==epoch&&preparedWidth==s.width&&preparedHeight==s.height&&resources==owner.resourceRevision()&&same){updateButton();return;}
        var liveChildren=foreignChildren();
        preparedStrip=strip;
        preparedReservations=reservations;preparedBase=base;preparedEpoch=epoch;preparedWidth=s.width;preparedHeight=s.height;
        preparedChildren.clear();for(int i=0;i<Math.min(9,liveChildren.size());i++)preparedChildren.add(new WeakReference<>(liveChildren.get(i)));
        if(!descriptor.matches(s)){fail("unknown_menu");return;}
        if(adapter.extendedBookBlocked()){fail("recipe_unsupported");return;}
        if(descriptor.station()&&!adapter.widgets().compatible(s,((InventoryScreenAccess)s).hudinfo$left(),((InventoryScreenAccess)s).hudinfo$top())){fail("foreign_widget");return;}
        if(rejectedArtwork==owner.resourceRevision()){fail("foreign_artwork");return;}
        var values=foreignChildren();if(!sameChildren(values)||foreign.stream().anyMatch(v->!v.unchanged())){restore();foreign.clear();children.clear();observed=false;bridgeReady=false;}
        if(values.size()>8||values.stream().anyMatch(v->!ClientSortPresentationBridge.recognized(v))){fail("foreign_widget");return;}
        if(values.isEmpty()){observed=true;bridgeReady=true;}
        if(resources!=owner.resourceRevision()){
            resources=owner.resourceRevision();resourceSafe=true; // The actual background callback remains identity-guarded.
        }
        if(!resourceSafe){fail("resource_rules");return;}
        if(!observed||!bridgeReady){fail(observed?"foreign_geometry":"checking");return;}
        var proposed=base.deepCopy();proposed.addProperty("inventoryMode","CUSTOM_GRID");ContainerPresentationOptions.edit(proposed).addProperty("enabled",true);
        if(!ContainerPresentationOptions.valid(proposed)||!ContainerScreenOptions.read(proposed,adapter.id()).interactive()){fail("interactive_permission");return;}
        if(!strip.isEmpty()){
            reservations=new ArrayList<>(reservations);
            reservations.addAll(strip);
        }
        studio=ContainerLayout.recommended(ContainerScreenOptions.studio(proposed,adapter.id()),s.width,s.height,proposed,adapter.id(),reservations);candidate=ContainerLayout.presentation(studio,s.width,s.height,ContainerScreenOptions.read(proposed,adapter.id()),proposed,adapter.id());
        for(var area:strip)for(var part:candidate.ordered(studio))
            if(area.intersects(candidate.get(part))){fail("foreign_geometry");return;}
        String error=descriptor.layoutFailure(studio,candidate,ContainerScreenOptions.read(proposed,adapter.id()));if(!error.isEmpty()){fail(error);return;}
        ready=true;failure="";if(!requested())restore();updateButton();
    }
    /** Called after an original native pass; dynamic ClientSort bounds are now trustworthy. */
    public void observeNativeFrame(){if(!supported()||active||observed||adapter.screen()==null)return;var values=foreignChildren();if(values.size()>8)return;
        var captured=new ArrayList<ClientSortPresentationBridge>();for(var child:values){if(!(child instanceof AbstractWidget widget))return;var bridge=ClientSortPresentationBridge.capture(widget,adapter.screen().width,adapter.screen().height);if(bridge==null){observed=true;bridgeReady=false;return;}captured.add(bridge);}
        foreign.clear();foreign.addAll(captured);children.clear();for(var value:values)children.add(new WeakReference<>(value));observed=true;bridgeReady=true;epoch++;
    }
    public boolean commit(Map<Integer,dev.hudinfo.inventory.SlotViewModel.Cell> cells){if(!requested()||!ready){restore();return false;}
        if(cells.size()!=descriptor.slots()){fail("slot_coverage");return false;}var unique=new HashSet<Rect>();for(int i=0;i<descriptor.slots();i++){var cell=cells.get(i);if(cell==null||cell.menuSlotId()!=i||!unique.add(new Rect(cell.x(),cell.y(),cell.size(),cell.size()))){fail("slot_coverage");return false;}}
        var title=candidate.get(InventoryPart.COUNTER);int x=title.x()+title.width()-4;for(var value:foreign){var rect=value.original();x-=rect.width();value.project(new Rect(x,title.y()+Math.max(1,(title.height()-rect.height())/2),rect.width(),rect.height()));x-=4;}
        active=true;updateButton();return true;
    }
    public ClientSortPresentationBridge.RenderScope beginWidget(Object widget){if(active)for(var value:foreign)if(value.is(widget))return value.beginRender();return ClientSortPresentationBridge.NONE;}
    public boolean widgetAt(double x,double y){if(button!=null&&button.visible&&button.isMouseOver(x,y))return true;if(active)for(var value:foreign)if(value.target()!=null&&value.target().contains(x,y))return true;return false;}
    public int titleReserved(){return foreign.stream().mapToInt(v->v.original().width()+4).sum()+8;}
    public boolean foreignAt(double x,double y){if(active)for(var value:foreign)if(value.target()!=null&&value.target().contains(x,y))return true;return false;}
    public boolean ownControlAt(double x,double y){return button!=null&&button.visible&&x>=button.getX()&&y>=button.getY()&&x<button.getX()+button.getWidth()&&y<button.getY()+button.getHeight();}
    public boolean handleClick(MouseButtonEvent event){if(button!=null&&button.visible&&!safeControl(new Rect(button.getX(),button.getY(),button.getWidth(),button.getHeight())))button.place(null,false);if(!ownControlAt(event.x(),event.y()))return false;
        // Every intercepted press owns its release, including secondary/disabled clicks.
        // Keep independent bits: a second button must not retire the first one's lease.
        owner.captureModePress(adapter.screen(),event,new Rect(button.getX(),button.getY(),button.getWidth(),button.getHeight()),
            box->!foreignInputOverlap(box)&&!overlapsPreview(box));
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            boolean alternate = supported() && event.hasShiftDown();
            requestMode(true, alternate ? Mode.EXTENDED : nextMode());
        }
        return true;
    }
    public boolean mouseHeld(){return PresentationLease.held();}
    public String inputFailure(boolean press){var k=PresentationLease.keyboard(owner);return !k.isEmpty()?k:PresentationLease.reason(owner,adapter.screen(),adapter.holding(),adapter.widgets().gesture(),press);}
    public boolean idle(boolean buttonPress){return inputFailure(buttonPress).isEmpty();}
    public boolean requestToggle(boolean buttonPress) { return requestMode(buttonPress, nextMode()); }

    private boolean requestMode(boolean buttonPress, Mode mode) {
        if (!hasControl() || !adapter.live() || mode == currentMode() || !modeFailure(mode).isEmpty()
                || owner.preview().ownsKeyboard() || !idle(buttonPress)
                || Minecraft.getInstance().options.keyDebugModifier.isDown()
                || !buttonPress && (adapter.search().isFocused() || !PresentationLease.focusAllowed(adapter.screen()))) return false;
        lease.select(mode);
        owner.rememberPresentation(adapter.screen(),mode,savedMode);
        restore();
        epoch++;
        adapter.presentationChanged();
        return true;
    }
    boolean foreignOwnsPointer(double x, double y) {
        return foreignInputOverlap(new Rect((int)Math.floor(x), (int)Math.floor(y), 1, 1));
    }

    private boolean foreignInputOverlap(Rect box){
        var s=adapter.screen();
        if(s==null)return true;
        for(var child:s.children())if(child!=button){
            if(child instanceof RecipeBookComponent<?> book){
                if (!book.isVisible()) continue;
                var surface = owner.recipeBook() == null ? null : owner.recipeBook().originalSurface();
                if (surface == null || !surface.known() || box.intersects(surface.bounds())) return true;
                continue;
            }
            if(!(child instanceof AbstractWidget widget)
                || widget.visible&&box.intersects(new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight())))return true;
        }
        return false;
    }

    private boolean overlapsPreview(Rect box){
        var preview=owner.preview().card();
        var frame=owner.preview().frame();
        return preview!=null&&box.intersects(preview.bounds())||frame!=null&&box.intersects(frame.bounds());
    }

    private boolean safeControl(Rect box){
        for(var area:preparedReservations)if(area.intersects(box))return false;
        if(foreignInputOverlap(box)||adapter.occupiesPanel(box)||adapter.occupiesSlot(box))return false;
        if(overlapsPreview(box))return false;
        for(var value:foreign){
            var bounds=active?value.target():value.original();
            if(bounds!=null&&bounds.intersects(box))return false;
        }
        return true;
    }

    private void updateButton(){
        if(button==null||adapter.screen()==null)return;
        var s=adapter.screen();
        var options=ContainerPresentationOptions.read(settings);
        var access=(InventoryScreenAccess)s;
        var surface=active&&candidate!=null ? candidate.get(InventoryPart.GRID)
            : new Rect(access.hudinfo$left(),access.hudinfo$top(),access.hudinfo$width(),access.hudinfo$height());
        Rect box=null;
        if(options.switchVisible()&&adapter.exactScreen()){
            // A grid is only one part of True Custom. Prefer the outside of the
            // completed surface, then use a free internal gap on small screens.
            var full=adapter.compositionBounds();
            if(active&&full!=null&&options.x()==0&&options.y()==0&&!full.equals(surface))
                box=ModeControlPlacement.findMode(s,full,currentMode(),options.scale(),0,0,this::safeControl);
            if(box==null)box=ModeControlPlacement.findMode(s,surface,currentMode(),options.scale(),options.x(),options.y(),this::safeControl);
        }
        var next = nextMode();
        String problem = modeFailure(next);
        boolean idle = idle(false) && !Minecraft.getInstance().options.keyDebugModifier.isDown()
            && !owner.preview().ownsKeyboard();
        boolean extendedAlternate = supported() && next != Mode.EXTENDED && currentMode() != Mode.EXTENDED && extendedFailure.isEmpty();
        button.place(box, idle && (problem.isEmpty() || extendedAlternate));
        button.requested(desired(),options.scale(),box);
        button.describe(currentMode(), next, !idle && problem.isEmpty() ? inputFailure(false) : problem,
            supported() && next != Mode.EXTENDED && currentMode() != Mode.EXTENDED, extendedFailure,
            supported() && !ready && next != Mode.TRUE_CUSTOM ? failure : "",lease.temporary()!=null);
    }
}
