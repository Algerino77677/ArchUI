package dev.hudinfo.inventory.preview;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.*;
import dev.hudinfo.inventory.creative.*;
import dev.hudinfo.inventory.container.*;
import dev.hudinfo.inventory.interaction.*;
import dev.hudinfo.inventory.studio.InventoryPart;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.theme.*;
import java.lang.ref.WeakReference;
import java.util.*;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

/** Advanced view controller over the existing reader, card, frame and native action session.
 * No child entry is ever a menu slot. Every retained live source is weak. */
public final class ContainerBrowser {
    private KnownStorageBrowser.ViewState knownView;private WeakReference<net.minecraft.client.multiplayer.ClientLevel> viewWorld=new WeakReference<>(null);private WeakReference<net.minecraft.client.multiplayer.ClientPacketListener> viewConnection=new WeakReference<>(null);
    private void rememberKnown(){
        if(known==null||known.exampleOnly())return;
        var mc=Minecraft.getInstance();
        if(mc.level!=null&&mc.level==viewWorld.get()&&mc.getConnection()==viewConnection.get())
            knownView=known.viewState();
    }
    private void leaveKnownSession(){
        knownView=null;
        known=null;
        knownHost.clear();
        knownChildren=Set.of();
        knownMenu.clear();
        knownWorld.clear();
        viewWorld.clear();
        viewConnection.clear();
        knownShortcut=null;
        knownButtons=0;
        historyOpeningCodepoint=-1;
        physicalShortcut=false;
    }
    private KnownStorageBrowser known;private WeakReference<AbstractWidget> knownEntry=new WeakReference<>(null);private WeakReference<Screen> knownEntryHost=new WeakReference<>(null);private WeakReference<Screen> knownHost=new WeakReference<>(null);private WeakReference<net.minecraft.client.multiplayer.ClientLevel> knownWorld=new WeakReference<>(null);private WeakReference<net.minecraft.world.inventory.AbstractContainerMenu> knownMenu=new WeakReference<>(null);private Set<GuiEventListener> knownChildren=Set.of();private long knownButtons;private net.minecraft.client.KeyMapping knownKey;
    private Integer knownShortcut;
    private int historyOpeningCodepoint=-1;
    private boolean physicalShortcut;
    private void checkShortcut(Minecraft mc){
        if(knownShortcut==null)return;
        // A real key can be released outside the screen event stream.
        if(!configs.current().enabled || mc.level==null || mc.level!=knownWorld.get() ||
           mc.getConnection()!=viewConnection.get() || (mc.gui.screen()==null && physicalShortcut &&
           !InputConstants.isKeyDown(knownShortcut))) knownShortcut=null;
    }
    public void knownKey(net.minecraft.client.KeyMapping value){knownKey=value;}
    public KnownStorageBrowser known(){return known;}
    public void openKnown(Screen parent,HudConfig draft,boolean demo){
        tryOpenKnown(parent,draft,demo);
    }
    private boolean tryOpenKnown(Screen parent,HudConfig draft,boolean demo){
        var mc=Minecraft.getInstance();
        if(!configs.current().enabled)return false;
        if(parent instanceof AbstractContainerScreen<?> host &&
                (mc.gui.screen()!=host || mc.player==null || mc.player.containerMenu!=host.getMenu() ||
                 !(host.getClass()==InventoryScreen.class || host.getClass()==CreativeModeInventoryScreen.class ||
                   ContainerScreenAdapterRegistry.find(host).isPresent())))return false;
        // A declined shortcut must leave the existing preview, selection and gesture intact.
        var next=new KnownStorageBrowser(parent,draft,demo);
        if(!next.allowed())return false;
        if(viewWorld.get()!=mc.level||viewConnection.get()!=mc.getConnection())leaveKnownSession();
        else rememberKnown();
        viewWorld=new WeakReference<>(mc.level);
        viewConnection=new WeakReference<>(mc.getConnection());
        clear();
        knownChildren=Set.of();
        known=next;
        if(parent instanceof AbstractContainerScreen<?> nativeScreen){dev.hudinfo.nearby.NearbyPanel.interruptForHistory(nativeScreen);captureInput();dev.hudinfo.protection.InventoryProtection.cancelGesture(nativeScreen);var mouse=Minecraft.getInstance().mouseHandler;if(mouse.isLeftPressed())knownButtons|=buttonBit(InputConstants.MOUSE_BUTTON_LEFT);if(mouse.isRightPressed())knownButtons|=buttonBit(InputConstants.MOUSE_BUTTON_RIGHT);if(mouse.isMiddlePressed())knownButtons|=buttonBit(InputConstants.MOUSE_BUTTON_MIDDLE);knownHost=new WeakReference<>(parent);knownWorld=new WeakReference<>(Minecraft.getInstance().level);knownMenu=new WeakReference<>(nativeScreen.getMenu());knownChildren=Set.copyOf(parent.children());known.init(parent.width,parent.height);}else Minecraft.getInstance().gui.setScreen(known);if(!demo)known.restore(knownView);
        return true;
    }
    public void openKnownTarget(){var mc=Minecraft.getInstance();ContainerKnowledgeTick();var identity=mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h?dev.hudinfo.interaction.ContainerKnowledge.at(h.getBlockPos()):null;if(identity!=null&&identity.snapshot()!=null&&identity.snapshot().identity()!=null){openKnown(null,null,false);if(known!=null)known.select(KnownStorageBrowser.Key.of(identity.snapshot()));}else if(!(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit&&dev.hudinfo.interaction.ContainerKnowledge.supportsBlock(hit.getBlockPos())))openKnown(null,null,false);}
    private void ContainerKnowledgeTick(){dev.hudinfo.interaction.ContainerKnowledge.tick();}
    public boolean ownsKnownInput(Screen host){return knownActive(host);}
    private boolean knownActive(Screen host){
        if(known==null||knownHost.get()!=host)return false;
        var mc=Minecraft.getInstance();
        if(mc.level!=knownWorld.get()||mc.getConnection()!=viewConnection.get()||mc.player==null||
                mc.player.containerMenu!=knownMenu.get()||mc.gui.screen()!=host||known.closed()||!known.allowed()){
            forgetHost();
            return false;
        }
        boolean resized=host.width!=known.width||host.height!=known.height;
        if(resized && host.width>0 && host.height>0 && sameControlsAfterResize(host)){
            knownChildren=Set.copyOf(host.children());
            known.resizeEmbedded(host.width,host.height);
        }
        for(var child:host.children()){
            if(!knownChildren.contains(child)&&child instanceof AbstractWidget w&&w.visible){
                known.onClose();
                forgetHost();
                return false;
            }
        }
        return true;
    }
    private void forgetHost(){
        rememberKnown();
        known=null;
        knownHost.clear();
        knownChildren=Set.of();
    }
    // A native resize rebuilds individual button instances on the same inventory.
    // Each visible replacement must correspond to one removed control. A new
    // third-party surface still gets its native input, even during a resize.
    private boolean sameControlsAfterResize(Screen host){
        var removed=new ArrayList<>(knownChildren);
        removed.removeAll(host.children());
        for(var child:host.children()){
            if(knownChildren.contains(child)||!(child instanceof AbstractWidget w)||!w.visible)continue;
            boolean matched=false;
            var it=removed.iterator();
            while(it.hasNext()){
                if(it.next() instanceof AbstractWidget prior && prior.getClass()==w.getClass() &&
                        prior.visible && prior.getMessage().equals(w.getMessage())){
                    it.remove();
                    matched=true;
                    break;
                }
            }
            if(!matched)return false;
        }
        return true;
    }
    /** Registered before inventory adapters: a modal read-only surface owns its complete gesture only. */
    public void bindKnown(Screen host){
      if(!(host instanceof AbstractContainerScreen<?>)){knownShortcut=null;return;}
      checkShortcut(Minecraft.getInstance());
      if(!(host instanceof AbstractContainerScreen<?> activeScreen)||activeScreen.getMenu()!=knownMenu.get()||Minecraft.getInstance().level!=knownWorld.get())knownButtons=0;
      ScreenMouseEvents.allowMouseClick(host).register((v,e)->{if(v!=host||Minecraft.getInstance().gui.screen()!=host)return true;knownButtons&=~buttonBit(e.button());if(!knownActive(host)){if(knownButtons!=0){knownButtons|=buttonBit(e.button());return false;}var entry=knownEntry.get();if(configs.current().enabled&&entry!=null&&host.children().contains(entry)&&entry.visible&&entry.active&&entry.isMouseOver(e.x(),e.y())){for(var child:host.children())if(child!=entry&&child instanceof AbstractWidget w&&w.visible&&w.isMouseOver(e.x(),e.y()))return true;knownButtons|=buttonBit(e.button());if(e.button()==InputConstants.MOUSE_BUTTON_LEFT){if(entry instanceof StorageStrip strip)strip.activate(e.x());else openKnown(host,null,false);}return false;}return true;}knownButtons|=buttonBit(e.button());known.mouseClicked(e,false);return false;});
      ScreenMouseEvents.allowMouseRelease(host).register((v,e)->{
          long bit=buttonBit(e.button());
          boolean owned=(knownButtons&bit)!=0;
          knownButtons&=~bit;
          boolean modal=knownActive(host);
          if(!modal&&!owned)return true;
          // This callback consumes the up event before the ordinary preview can see it.
          // Retire only this button on this host. Never forward the abandoned press.
          if(v==host&&v==current()&&(releases&bit)!=0)releases&=~bit;
          if(v==host&&v==Minecraft.getInstance().gui.screen())
              {
                  owner.retireModalModeRelease(host,e);
                  dev.hudinfo.nearby.NearbyPanel.retireHistoryRelease(host,e);
              }
          if(modal)known.mouseReleased(e);
          return false;
      });
      ScreenMouseEvents.allowMouseDrag(host).register((v,e,dx,dy)->{if(!knownActive(host))return (knownButtons&buttonBit(e.button()))==0;known.mouseDragged(e,dx,dy);return false;});
      ScreenMouseEvents.allowMouseScroll(host).register((v,x,y,h,z)->{if(!knownActive(host))return true;known.mouseScrolled(x,y,h,z);return false;});
      // Native traversal and button dispatch stay on the screen. A held
      // selection key must not activate a replacement widget or the modal.
      var selections = new HashSet<Integer>();
      ScreenKeyboardEvents.allowKeyPress(host).register((v,e)->{
          if(v!=host||Minecraft.getInstance().gui.screen()!=host||!configs.current().enabled)return true;
          // Repeats are delivered as additional presses. Ownership lasts through
          // dismissal or a replacement menu in the same connection, until key-up.
          if(knownShortcut!=null&&knownShortcut==e.key()){
              if(physicalShortcut||!InputConstants.isKeyDown(e.key()))return false;
              knownShortcut=null;
          }
          if(selections.contains(e.key()))return false;
          if(knownActive(host)){known.keyPressed(e);return false;}
          if(dev.hudinfo.nearby.NearbyPanel.repairReturnedFocus(host) && e.isSelection()){
              selections.add(e.key());
              return false;
          }
          if(e.isSelection() && host.getFocused() instanceof AbstractWidget w &&
                  w.visible && w.active && w.isFocused() && host.children().contains(w) &&
                  (w==knownEntry.get() || w instanceof PresentationSwitchButton ||
                   dev.hudinfo.nearby.NearbyPanel.owns(w))) {
              selections.add(e.key());
              if(w==knownEntry.get() && w instanceof StorageStrip strip){strip.activate(strip.getX());return false;}
              return true;
          }
          if(knownKey==null||!knownKey.matches(e)||host.getFocused() instanceof EditBox||
                  nativeSearchFocused()||search!=null&&search.isFocused())return true;
          if(!tryOpenKnown(host,null,false))return true;
          knownShortcut=e.key();
          historyOpeningCodepoint=e.keycode();
          // A callback may omit the translated printable key. Use the binding
          // only when its own display name is exactly one character.
          if(historyOpeningCodepoint<32){
              String name=knownKey.getTranslatedKeyMessage().getString();
              historyOpeningCodepoint=name.codePointCount(0,name.length())==1?name.codePointAt(0):-1;
          }
          physicalShortcut=InputConstants.isKeyDown(e.key());
          return false;
      });
      ScreenKeyboardEvents.allowKeyRelease(host).register((v,e)->{
          if(v==host&&knownActive(host)&&known.releaseRecipeKey(e))return false;
            if(v==host && selections.remove(e.key()))return false;
          if(v!=host||knownShortcut==null||knownShortcut!=e.key())return true;
          knownShortcut=null;
          return false;
      });
      ScreenKeyboardEvents.allowCharType(host).register((v,e)->{if(!knownActive(host))return true;
          if(e.codepoint()==' ' && selections.contains(InputConstants.KEY_SPACE))return false;
          if(knownShortcut!=null && historyOpeningCodepoint>=32 &&
             Character.toLowerCase(e.codepoint())==Character.toLowerCase(historyOpeningCodepoint))return false;
          known.charTyped(e);
          return false;
      });
      ScreenEvents.remove(host).register(v->{if(knownHost.get()==host){rememberKnown();known=null;knownHost.clear();knownChildren=Set.of();}});
    }
    public Component knownHint(){return knownKey==null||knownKey.isUnbound()?KnownStorageBrowser.text("bind_hint"):KnownStorageBrowser.text("key_hint",knownKey.getTranslatedKeyMessage());}
    /** Exact own control only; no class-wide exemption for foreign Buttons. */
    public PreviewLayout.Rect knownEntryBounds(Screen host,Object child){var entry=knownEntry.get();if(entry==null||entry!=child||knownEntryHost.get()!=host||!host.children().contains(entry))return null;return new PreviewLayout.Rect(entry.getX(),entry.getY(),entry.getWidth(),entry.getHeight());}
    /** Relocate only the exact owned entry, never an unknown/foreign widget or a native Slot. */
    public boolean placeKnownEntry(Screen host,Object child,List<PreviewLayout.Rect> blocked){
        var current=knownEntryBounds(host,child);if(current==null)return false;
        if(clearKnownEntry(host,child,current,blocked))return true;
        if(knownButtons!=0||knownActive(host))return false;
        int width=current.width(),height=current.height();
        for(var candidate:List.of(new PreviewLayout.Rect(8,5,width,height),new PreviewLayout.Rect(host.width-width-8,5,width,height),new PreviewLayout.Rect((host.width-width)/2,5,width,height),new PreviewLayout.Rect(8,host.height-height-5,width,height),new PreviewLayout.Rect(host.width-width-8,host.height-height-5,width,height)))
            if(clearKnownEntry(host,child,candidate,blocked)){knownEntry.get().setPosition(candidate.x(),candidate.y());return true;}
        for(int y=5;y+height<host.height-5;y+=height+6)for(int x:new int[]{8,host.width-width-8,(host.width-width)/2}){var r=new PreviewLayout.Rect(x,y,width,height);if(clearKnownEntry(host,child,r,blocked)){knownEntry.get().setPosition(x,y);return true;}}
        return false;
    }
    private boolean clearKnownEntry(Screen host,Object child,PreviewLayout.Rect rect,List<PreviewLayout.Rect> blocked){
        if(dev.hudinfo.menu.MenuOwners.foreignUnknown(host)||dev.hudinfo.menu.MenuOwners.foreignAreas(host).stream().anyMatch(rect::intersects))return false;
        var client=dev.hudinfo.HudInfoClient.instance();var container=ContainerScreenAdapter.get(host);if(container!=null&&container.occupiesPanel(rect))return false;if(host.getClass()==InventoryScreen.class){var own=client.inventoryInfo().adapter();if(own!=null&&own.reservedAreas().stream().anyMatch(rect::intersects))return false;}for(var part:dev.hudinfo.vanilla.VanillaPart.values()){var hud=client.vanillaHud().reservedBounds(part,host.width,host.height);if(hud!=null&&rect.x()<hud.x()+hud.width()+3&&rect.x()+rect.width()>hud.x()-3&&rect.y()<hud.y()+hud.height()+3&&rect.y()+rect.height()>hud.y()-3)return false;}
        if(host.getClass()==InventoryScreen.class){var a=client.inventoryInfo().adapter();if(a!=null)for(var label:a.presentation().labelAreas())if(rect.intersects(label))return false;}
        var plan=client.hud().lastPlan();for(var id:plan.visible()){var hud=plan.bounds(id);if(hud!=null&&rect.x()<hud.x()+hud.width()+3&&rect.x()+rect.width()>hud.x()-3&&rect.y()<hud.y()+hud.height()+3&&rect.y()+rect.height()>hud.y()-3)return false;}
        if(host instanceof AbstractContainerScreen<?> nativeScreen){var access=(InventoryScreenAccess)nativeScreen;for(int x=rect.x();x<rect.x()+rect.width();x+=3)for(int y=rect.y();y<rect.y()+rect.height();y+=3)if(access.hudinfo$slotAt(x,y)!=null)return false;}
        if(rect.x()<4||rect.y()<4||rect.x()+rect.width()>host.width-4||rect.y()+rect.height()>host.height-4)return false;
        for(var r:blocked)if(rect.intersects(r))return false;
        // JEI utility buttons also occupy the bottom rail when its ingredient list is hidden.
        if(dev.hudinfo.recipe.RecipeViewer.ready()&&rect.y()+rect.height()>host.height-24)return false;
        // The browser's search/actions share its vertical rail even outside the ingredient grid.
        for(int x:new int[]{rect.x(),rect.x()+rect.width()/2,rect.x()+rect.width()-1})
            for(int y:new int[]{rect.y(),rect.y()+rect.height()-1,Math.min(24,host.height/2),host.height/2})
                if(dev.hudinfo.recipe.RecipeViewer.reserved(x,y))return false;
        for(var other:host.children())if(other!=child&&other instanceof AbstractWidget widget&&widget.visible&&rect.intersects(new PreviewLayout.Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight())))return false;
        return true;
    }
    /** History is a read-only destination; reachable world actions are owned by NearbyPanel. */
    private final class StorageStrip extends AbstractWidget {
        final Screen host;int cell;List<dev.hudinfo.interaction.ContainerKnowledge.View> views=List.of();
        StorageStrip(Screen host,int size){super(8,5,size+8,size+8,KnownStorageBrowser.text("history"));this.host=host;cell=size+6;}
        void sync(){views=dev.hudinfo.interaction.ContainerKnowledge.known();}
        void activate(double x){openKnown(host,null,false);}
        @Override public void onClick(net.minecraft.client.input.MouseButtonEvent e,boolean twice){activate(e.x());}
        @Override protected void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float dt){sync();if(knownActive(host))return;if(isFocused())g.outline(getX()-1,getY()-1,getWidth()+2,getHeight()+2,0xFFFFFFFF);boolean hover=isHoveredOrFocused();NativeSurface.panel(g,getX(),getY(),getWidth(),getHeight(),hover?0xE03B334D:0xC01A1E2A,hover?0xFFBD91FF:0x805B526F,0xFFB58AFF,false);g.pose().pushMatrix();try{g.pose().translate(getX()+3,getY()+3).scale((getWidth()-6)/16f);g.item(new ItemStack(net.minecraft.world.item.Items.CLOCK),0,0);}finally{g.pose().popMatrix();}setTooltip(net.minecraft.client.gui.components.Tooltip.create(KnownStorageBrowser.text("history_hint",views.size())));}
        @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput out){defaultButtonNarrationText(out);}
    }
    public void attachKnownEntry(Screen host){if(!configs.current().enabled||!KnownStorageOptions.read(configs.current().module("inventory_ui").settings).enabled()||dev.hudinfo.nearby.NearbyPanel.availableOn(host))return;if(!(host instanceof AbstractContainerScreen<?>)||!(host.getClass()==InventoryScreen.class||host.getClass()==CreativeModeInventoryScreen.class||ContainerScreenAdapterRegistry.find(host).isPresent()))return;int size=KnownStorageOptions.iconSize(configs.current().module("inventory_ui").settings);var b=new StorageStrip(host,size);var r=new PreviewLayout.Rect(b.getX(),b.getY(),b.getWidth(),b.getHeight());for(var child:host.children())if(child instanceof AbstractWidget w&&w.visible&&r.intersects(new PreviewLayout.Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight())))return;net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(host).add(b);knownEntry=new WeakReference<>(b);knownEntryHost=new WeakReference<>(host);}
public void renderKnown(Screen host,net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float delta){
    var entry=knownEntry.get();
    if(!configs.current().enabled){
        if(entry!=null&&knownEntryHost.get()==host){entry.visible=false;entry.active=false;}
        return;
    }
    boolean visible=!dev.hudinfo.nearby.NearbyPanel.availableOn(host)
        &&KnownStorageOptions.read(configs.current().module("inventory_ui").settings).enabled();
    if(visible&&(entry==null||!host.children().contains(entry))){
        attachKnownEntry(host);
        entry=knownEntry.get();
    }
    if(entry!=null&&host.children().contains(entry)){
        if(entry instanceof StorageStrip strip)strip.sync();
        if(visible&&!clearKnownEntry(host,entry,new PreviewLayout.Rect(entry.getX(),entry.getY(),entry.getWidth(),entry.getHeight()),List.of()))visible=placeKnownEntry(host,entry,List.of());
        entry.visible=visible;
        entry.active=visible;
    }
    if(knownActive(host)){known.tick();renderOverlay(host,g,mx,my,delta,known);}
}
    public void tickKnown(){
        var mc=Minecraft.getInstance();
        boolean active=mc.level!=null&&configs.current().enabled;
        if(!active||viewWorld.get()!=mc.level||viewConnection.get()!=mc.getConnection()){
            if(known!=null||knownView!=null||knownButtons!=0||knownShortcut!=null)leaveKnownSession();
            if(!active)return;
        }
        checkShortcut(mc);
        if(known!=null&&known.closed())forgetHost();
        if(knownKey!=null)while(knownKey.consumeClick())if(mc.gui.screen()==null)openKnownTarget();
    }

    private static final Set<ContainerActionAdapter.Action> READ_ONLY=Set.of(ContainerActionAdapter.Action.READ);private static final BrowserView EMPTY_VIEW=new BrowserView(List.of(),0);
    private final ConfigStore configs;private final InventoryInfo owner;private final PreviewReader reader;private final PinnedContainerSession session;
    private WeakReference<AbstractContainerScreen<?>> screen=new WeakReference<>(null);
    private WeakReference<ItemStack> sourceIdentity=new WeakReference<>(null);
    private WeakReference<net.minecraft.world.inventory.Slot> slotIdentity=new WeakReference<>(null);
    private WeakReference<net.minecraft.world.inventory.AbstractContainerMenu> menuIdentity=new WeakReference<>(null);
    private record Catalog(String tab,int index,long revision) {}
    private record Located(PreviewTarget target,ItemStack stack,Catalog catalog) {}
    private PreviewTarget target;private Catalog catalog;private Object contents,name,itemName,display;private int sourceCount;
    private PreviewSnapshot snapshot;private PreviewCard card;private PinnedPreviewFrame frame;
    private BrowserView view=EMPTY_VIEW;private final List<Integer> path=new ArrayList<>();
    private ContainerBrowserOptions policy=ContainerBrowserOptions.read(null);private ContainerPreviewOptions options=ContainerPreviewOptions.read(null);
    private ContainerInteractionOptions interaction=ContainerInteractionOptions.read(null);private ContainerBrowserOptions.Geometry geometry;
    private JsonObject settings=new JsonObject();private long revision=-1,styleRevision=-1,builds;private boolean pinned,dirty=true,gesture,keyHeld,refresh=true;
    private int keyboardSelection=-1;private long releases;private long layoutStamp=-1;private boolean bookVisible,effectsVisible;private int scroll,selection=-1,width,height,missed,selectionLimit;private String category="all";private ContainerBrowserOptions.Order order=ContainerBrowserOptions.Order.SLOT;
    private EditBox search;private net.minecraft.client.KeyMapping pinKey;private ThemeStyle style,baseStyle;private ThemeId theme,baseTheme;
    private Set<ContainerActionAdapter.Action> actions=READ_ONLY;
    public ContainerBrowser(ConfigStore configs,InventoryInfo owner,PreviewReader reader,PinnedContainerSession session){this.configs=configs;this.owner=owner;this.reader=reader;this.session=session;}
    private long activationRevision=-1;private boolean active;public boolean enabled(){if(activationRevision!=owner.informationRevision("survival")){activationRevision=owner.informationRevision("survival");active=ContainerBrowserOptions.read(owner.settings().settings).enabled();}return active;}
    public boolean pinned(){return pinned;}public PreviewTarget target(){return target;}public PreviewSnapshot snapshot(){return snapshot;}public PreviewCard card(){return card;}public PinnedPreviewFrame frame(){return frame;}public List<Integer> path(){return List.copyOf(path);}public long builds(){return builds;}
    private String reason="closed";public String reason(){return reason;}private void stop(String value){boolean had=target!=null;clear();if(had)reason=value;}
    public EditBox search(){return search;}public BrowserView view(){return view;}public Set<ContainerActionAdapter.Action> actions(){return session.pending()?READ_ONLY:actions;}public int focused(){return selection;}public int scroll(){return scroll;}
    public void key(net.minecraft.client.KeyMapping key){pinKey=key;}
    private AbstractContainerScreen<?> current(){return screen.get();}
    private boolean live(Screen s){var c=Minecraft.getInstance();return current()!=null&&enabled()&&s==current()&&c.gui.screen()==s&&c.level!=null&&c.player!=null&&c.player.containerMenu==current().getMenu()&&configs.current().enabled&&options.enabled()&&options.opacity()>0;}
    private PreviewLayout.Rect widgetBounds(GuiEventListener child) {
        if (!(child instanceof AbstractWidget widget) || widget == search || !widget.visible
            || widget.getWidth() <= 0 || widget.getHeight() <= 0) return null;
        return new PreviewLayout.Rect(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
    }

    private boolean usableFrame(Screen screen) {
        if (knownActive(screen) || !live(screen) || frame == null) return false;
        var bounds = frame.bounds();
        for (var child : screen.children()) {
            var reserved = widgetBounds(child);
            if (reserved != null && bounds.intersects(reserved)) {
                // Retain the button lease until release, but retire the armed item action.
                cancelGesture();
                hide("visible screen widget overlaps browser");
                return false;
            }
        }
        return true;
    }
    public boolean ownsPointer(double x,double y){var s=current();return s!=null&&Minecraft.getInstance().gui.screen()==s&&(releases!=0||usableFrame(s)&&(gesture||frame.bounds().contains(x,y)));}
    public boolean ownsKeyboard(){if(!usableFrame(current()))return false;var mc=Minecraft.getInstance();return pinned||search!=null&&search.isFocused()||frame.bounds().contains(mc.mouseHandler.xpos()*current().width/Math.max(1,mc.getWindow().getWidth()),mc.mouseHandler.ypos()*current().height/Math.max(1,mc.getWindow().getHeight()));}
    public void invalidate(){refresh=true;dirty=true;cancelGesture();}
    public void clear(){session.clear();sourceIdentity.clear();slotIdentity.clear();menuIdentity.clear();target=null;catalog=null;snapshot=null;card=null;frame=null;view=EMPTY_VIEW;contents=name=itemName=display=null;pinned=false;path.clear();scroll=0;selection=-1;keyboardSelection=-1;category="all";missed=0;gesture=false;dirty=true;refresh=true;actions=READ_ONLY;if(search!=null){search.setFocused(false);search.setValue("");}}
    public void close(){clear();releases=0;screen.clear();keyHeld=false;}
    private void cancelGesture(){session.cancelGesture();gesture=false;keyboardSelection=-1;}
    private void captureInput(){cancelGesture();var s=current();if(s==null)return;
        if(owner.adapter()!=null){owner.adapter().input().cancel();owner.adapter().nativeSlots().cancel();owner.adapter().search().setFocused(false);}
        if(owner.creative()!=null){owner.creative().nativeArea().cancel();owner.creative().search().setFocused(false);}
        if(owner.container()!=null){owner.container().cancel();owner.container().search().setFocused(false);}
        var a=(InventoryScreenAccess)s;a.hudinfo$quickCrafting(false);a.hudinfo$quickCraftSlots().clear();a.hudinfo$doubleclick(false);a.hudinfo$skipRelease(false);a.hudinfo$lastClickSlot(null);
    }
    private boolean nativeSession(){return pinned&&catalog==null&&current()!=null&&current().getClass()==InventoryScreen.class;}
    private boolean interactive(){return nativeSession()&&interaction.actions()&&!interaction.preferVanilla()&&path.isEmpty()&&snapshot!=null&&snapshot.known()&&snapshot.complete();}
    public void pin(){if(target==null||snapshot==null||!snapshot.known()||!snapshot.complete()||!policy.pinned()||!interaction.pinned()||!current().getMenu().getCarried().isEmpty())return;captureInput();pinned=true;if(nativeSession())session.pin((InventoryScreen)current(),target.menuSlotId());dirty=true;}
    public void back(){if(!path.isEmpty()){cancelGesture();path.removeLast();resetView();}}
    private void resetView(){scroll=0;selection=-1;if(search!=null)search.setValue("");category="all";dirty=true;}
    public boolean open(int position){if(!policy.navigation()||session.pending()||snapshot==null)return false;var node=snapshot.at(path);if(node==null)return false;var entry=node.entries().stream().filter(e->e.position()==position).findFirst().orElse(null);if(entry==null||entry.nested()==null||!entry.nested().known()||path.size()>=options.nestedDepth())return false;cancelGesture();path.add(position);resetView();return true;}
    public void choose(String value){category=owner.categories().all().stream().anyMatch(c->c.id().equals(value))?value:"all";scroll=0;selection=-1;cancelGesture();dirty=true;}
    public void order(ContainerBrowserOptions.Order value){order=value;scroll=0;selection=-1;cancelGesture();dirty=true;}
    private PreviewLayout.Rect categoryRect(){var r=frame.bounds();return new PreviewLayout.Rect(r.x()+4,r.y()+36,(r.width()-8)/(r.width()<100?1:2),14);}
    private PreviewLayout.Rect orderRect(){var r=categoryRect();
        if(frame.bounds().width()<100)return new PreviewLayout.Rect(r.x(),r.y()+r.height(),r.width(),r.height());
        return new PreviewLayout.Rect(r.x()+r.width(),r.y(),r.width(),r.height());}
    private boolean backHit(double x,double y){return card.back()&&x>=card.bounds().x()&&x<card.bounds().x()+card.bounds().width()&&y>=card.bounds().y()&&y<card.bounds().y()+4+card.lineHeight()*Math.max(1,card.top().size()-1);}
    public void bind(Screen value){if(!(value instanceof AbstractContainerScreen<?> s)||!(value.getClass()==InventoryScreen.class||value.getClass()==CreativeModeInventoryScreen.class||ContainerScreenAdapterRegistry.find(value).isPresent()))return;
        close();revision=-1;layoutStamp=-1;width=height=0;screen=new WeakReference<>(s);search=new EditBox(Minecraft.getInstance().font,0,0,120,16,Component.translatable("hudinfo.inventory.search"));search.setMaxLength(128);search.setHint(Component.translatable("hudinfo.inventory.search"));search.setResponder(v->{scroll=0;selection=-1;dirty=true;session.cancelGesture();});
        ScreenEvents.remove(s).register(v->{if(v==current())close();});
        ScreenMouseEvents.allowMouseClick(s).register((v,e)->{
            if(v!=current())return true;
            long bit=buttonBit(e.button());
            if((releases&bit)!=0)return false;
            if(!usableFrame(v))return true;
            if(releases!=0){releases|=bit;cancelGesture();return false;}
            if(!frame.bounds().contains(e.x(),e.y())){search.setFocused(false);session.cancelGesture();gesture=false;if(session.pending())clear();return true;}
            captureInput();gesture=true;releases|=buttonBit(e.button());if(frame.close().contains(e.x(),e.y())){clear();return false;}if(session.pending())return false;
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&search.isMouseOver(e.x(),e.y())){dev.hudinfo.inventory.recipe.RecipeBookAdapter.ownSearch(s);if(s instanceof CreativeModeInventoryScreen creative){var nativeSearch=((CreativeBridge)creative).hudinfo$search();nativeSearch.setCanLoseFocus(true);nativeSearch.setFocused(false);}s.setFocused(null);search.setFocused(true);search.mouseClicked(e,false);return false;}
            search.setFocused(false);
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&categoryRect().contains(e.x(),e.y())){var all=owner.categories().all();int i=0;for(;i<all.size();i++)if(all.get(i).id().equals(category))break;choose(all.get((i+1)%all.size()).id());return false;}
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&orderRect().contains(e.x(),e.y())){order(ContainerBrowserOptions.Order.values()[(order.ordinal()+1)%ContainerBrowserOptions.Order.values().length]);return false;}
            if(backHit(e.x(),e.y())){back();return false;}
            if(!pinned&&e.button()==InputConstants.MOUSE_BUTTON_LEFT&&e.y()<frame.bounds().y()+16){pin();return false;}
            for(var cell:card.cells())if(cell.bounds().contains(e.x(),e.y())&&cell.entry()!=null){selection=cell.position();if(e.button()==InputConstants.MOUSE_BUTTON_RIGHT||!pinned){open(cell.position());return false;}break;}
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&ContainerInputPolicy.plain(e.modifiers())){var hit=actionHit(e.x(),e.y());if(hit!=null&&nativeSession()&&(interaction.showActions()||hit.action()==ContainerActionAdapter.Action.SELECT))session.arm(hit.action(),hit.selection(),interactive());}
            return false;
        });
        ScreenMouseEvents.allowMouseRelease(s).register((v,e)->{if(v!=current())return true;boolean owned=(releases&buttonBit(e.button()))!=0;releases&=~buttonBit(e.button());if(!usableFrame(v)){if(owned){cancelGesture();return false;}return true;}if(owned||gesture||frame.bounds().contains(e.x(),e.y())){if(owned&&gesture&&e.button()==InputConstants.MOUSE_BUTTON_LEFT&&ContainerInputPolicy.plain(e.modifiers())&&nativeSession()){var hit=actionHit(e.x(),e.y());if(hit!=null)session.release(hit.action(),hit.selection(),interactive());else session.cancelGesture();}else session.cancelGesture();gesture=false;return false;}return true;});
        ScreenMouseEvents.allowMouseDrag(s).register((v,e,dx,dy)->{if(!usableFrame(v))return v!=current()||(releases&buttonBit(e.button()))==0;if(!ownsPointer(e.x(),e.y()))return true;session.cancelGesture();if(search!=null&&search.isFocused()&&!session.pending())search.mouseDragged(e,dx,dy);return false;});
        ScreenMouseEvents.allowMouseScroll(s).register((v,x,y,h,z)->{if(!usableFrame(v)||!frame.bounds().contains(x,y))return true;if(!session.pending()){session.cancelGesture();scroll=Math.max(0,scroll-(int)Math.signum(z));dirty=true;}return false;});
        ScreenKeyboardEvents.allowCharType(s).register((v,e)->{if(!usableFrame(v)||!search.isFocused())return true;if(!session.pending())search.charTyped(e);return false;});
        ScreenKeyboardEvents.allowKeyPress(s).register((v,e)->{
            if(!live(v)||e.key()==InputConstants.KEY_F3||InputConstants.isKeyDown(InputConstants.KEY_F3))return true;boolean hadFrame=frame!=null;boolean usable=usableFrame(v);if(hadFrame&&!usable)return true;if(pinKey!=null&&pinKey.matches(e)&&ContainerInputPolicy.plain(e.modifiers())&&!nativeSearchFocused()&&!search.isFocused()){if(!keyHeld){keyHeld=true;if(pinned)clear();else pin();}return false;}if(!usable)return true;
            if(e.key()==InputConstants.KEY_ESCAPE){if(search.isFocused()){search.setFocused(false);}else if(!path.isEmpty())back();else clear();return false;}
            if(search.isFocused()){if(!session.pending())search.keyPressed(e);return false;}

            if(!pinned)return !ownsKeyboard()||!itemKey(e);if(session.pending())return false;
            if(e.key()==InputConstants.KEY_BACKSPACE){back();return false;}
            if(e.key()==InputConstants.KEY_RETURN||e.key()==InputConstants.KEY_NUMPADENTER){if(ContainerInputPolicy.plain(e.modifiers())&&selection>=0&&!open(selection)&&nativeSession()&&actions().contains(ContainerActionAdapter.Action.SELECT)&&selection<selectionLimit){session.arm(ContainerActionAdapter.Action.SELECT,selection,interactive());keyboardSelection=selection;}return false;}
            if(e.key()==InputConstants.KEY_TAB){search.setFocused(true);dev.hudinfo.inventory.recipe.RecipeBookAdapter.ownSearch(s);return false;}
            if(e.key()==InputConstants.KEY_UP||e.key()==InputConstants.KEY_DOWN||e.key()==InputConstants.KEY_LEFT||e.key()==InputConstants.KEY_RIGHT){session.cancelGesture();keyboardSelection=-1;selection=view.navigate(selection,columns(),e.key()==InputConstants.KEY_LEFT?-1:e.key()==InputConstants.KEY_RIGHT?1:0,e.key()==InputConstants.KEY_UP?-1:e.key()==InputConstants.KEY_DOWN?1:0);int index=view.indexOf(selection);if(index>=0){int row=index/columns();scroll=Math.clamp(scroll,Math.max(0,row-rows()+1),row);dirty=true;}return false;}
            var mc=Minecraft.getInstance();return !(mc.options.keyDrop.matches(e)||mc.options.keySwapOffhand.matches(e)||mc.options.keyPickItem.matches(e)||Arrays.stream(mc.options.keyHotbarSlots).anyMatch(k->k.matches(e)));
        });
        ScreenKeyboardEvents.allowKeyRelease(s).register((v,e)->{if((e.key()==InputConstants.KEY_RETURN||e.key()==InputConstants.KEY_NUMPADENTER)&&keyboardSelection>=0){int index=keyboardSelection;keyboardSelection=-1;if(usableFrame(v)&&ContainerInputPolicy.plain(e.modifiers())&&nativeSession())session.release(ContainerActionAdapter.Action.SELECT,index,interactive());else session.cancelGesture();return false;}if(enabled()&&pinKey!=null&&pinKey.matches(e)){keyHeld=false;return false;}return true;});
        ScreenEvents.afterForeground(s).register((v,g,mx,my,delta)->{
            if(usableFrame(v))renderOverlay(v,g,mx,my,delta,null);
        });
    }
    private void renderOverlay(Screen v,net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float delta,KnownStorageBrowser history){
// Frame, mouse input and previews use GUI coordinates. Creative scales
// the entire foreground, while workstations only remap its pointer.
var area=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(v);
boolean transformed=area!=null&&area.rendering();
if(transformed)g.pose().pushMatrix();
try{
if(transformed){
area.inverse(g);
mx=area.mouseX();my=area.mouseY();
}else{
var menu=ContainerScreenAdapter.get(v);
if(menu!=null&&menu.widgets().rendering()){
mx=menu.widgets().mouseX();my=menu.widgets().mouseY();
}
}
if(history!=null){
            history.extractRenderStateWithTooltipAndSubtitles(g,mx,my,delta);
            return;
        }
        frame.render(g,style,options,interaction,theme==ThemeId.VANILLA,mx,my,actions(),session.pending(),nativeSession()&&!session.pending()?session.selected():-1,panelTitle,panelHint,session.pending()?-1:selection);if(extraHint!=null&&!session.pending()&&actions().size()==1)g.text(Minecraft.getInstance().font,extraHint,frame.bounds().x()+4,frame.bounds().y()+frame.bounds().height()-16,ThemeStyle.argb(style.text,options.opacity()*style.textOpacity),false);
        search.extractRenderState(g,mx,my,delta);var c=categoryRect();var o=orderRect();int color=ThemeStyle.argb(style.text,options.opacity());var categoryName=owner.categories().all().stream().filter(k->k.id().equals(category)).findFirst().map(InventoryCategory::name).orElse(Component.literal(category));g.text(Minecraft.getInstance().font,net.minecraft.locale.Language.getInstance().getVisualOrder(Minecraft.getInstance().font.substrByWidth(categoryName,c.width()-2)),c.x(),c.y()+2,color,false);g.text(Minecraft.getInstance().font,dev.hudinfo.hud.HudText.fit(Minecraft.getInstance().font,Component.translatable("hudinfo.browser.order."+order.name().toLowerCase(Locale.ROOT)),o.width()-2),o.x(),o.y()+2,color,false);
            if(frame.bounds().width()<100){
                if(c.contains(mx,my))g.setTooltipForNextFrame(categoryName,mx,my);
                if(o.contains(mx,my))g.setTooltipForNextFrame(Component.translatable("hudinfo.browser.order."+order.name().toLowerCase(Locale.ROOT)),mx,my);
                var r=frame.bounds();
                if(r.contains(mx,my)&&!frame.close().contains(mx,my)&&my<r.y()+16)g.setTooltipForNextFrame(fullTitle,mx,my);
                if(r.contains(mx,my)&&my>=r.y()+r.height()-30&&my<r.y()+r.height()-17)g.setTooltipForNextFrame(fullHint,mx,my);
            }
        }finally{if(transformed)g.pose().popMatrix();}
    }
    private static long buttonBit(int button){return button>=0&&button<64?1L<<button:0;}
    private boolean itemKey(net.minecraft.client.input.KeyEvent e){var mc=Minecraft.getInstance();return mc.options.keyDrop.matches(e)||mc.options.keySwapOffhand.matches(e)||mc.options.keyPickItem.matches(e)||Arrays.stream(mc.options.keyHotbarSlots).anyMatch(k->k.matches(e));}
    private PinnedPreviewFrame.Hit actionHit(double x,double y){var hit=frame.hit(x,y,actions);return hit!=null&&hit.action()==ContainerActionAdapter.Action.SELECT&&hit.selection()>=selectionLimit?null:hit;}
    private int columns(){int cell=(int)Math.round(geometry.cellSize()*geometry.scale()),gap=(int)Math.round(geometry.spacing()*geometry.scale());return Math.max(1,Math.min(options.maximumItems(),Math.min(geometry.columns(),(card.bounds().width()-8+gap)/(cell+gap))));}
    private int rows(){int pitch=(int)Math.round(geometry.cellSize()*geometry.scale())+(int)Math.round(geometry.spacing()*geometry.scale());return Math.max(1,Math.min(options.maximumItems()/columns(),(card.bounds().height()-8-card.lineHeight()*(card.top().size()+card.bottom().size())-(card.snapshot().kind()==PreviewSnapshot.Kind.BUNDLE&&card.snapshot().weight()!=null&&options.capacity()?5:0))/pitch));}
    private String context(AbstractContainerScreen<?> screen) {
        if (screen instanceof CreativeModeInventoryScreen) return "creative";
        return ContainerScreenAdapterRegistry.find(screen).map(d -> d.id()).orElse("survival");
    }
    private JsonObject contextualSettings(String context) {
        return InventoryDependencies.informationSettings(owner.settings().settings, context);
    }
    private Located slot(PreviewLayout.Rect rect,int id){var s=current();if(id<0||id>=s.getMenu().slots.size())return null;var slot=s.getMenu().getSlot(id);return slot.isActive()?new Located(new PreviewTarget(PreviewTarget.Source.NATIVE_SLOT,s.getMenu().containerId,id,rect),slot.getItem(),null):null;}
    private Located find(double x,double y){var s=current();var access=(InventoryScreenAccess)s;
        if(s instanceof InventoryScreen){var adapter=owner.adapter();if(adapter!=null){var target=adapter.previewTarget(x,y);if(target!=null)return slot(target.anchor(),target.menuSlotId());}}
        if(s instanceof CreativeModeInventoryScreen creative){var adapter=owner.creative();if(adapter!=null){var cell=adapter.cellAt(x,y);if(cell!=null){if(cell.entry().identity() instanceof CreativeIdentity.Catalog id)return catalog(creative,id.sourceIndex(),cell.bounds());var id=(CreativeIdentity.RealSlot)cell.entry().identity();return slot(cell.bounds(),id.menuSlotId());}}
            var type=((FabricCreativeModeInventoryScreen)creative).getSelectedTab().getType();
            // The first five player-tab entries are hidden crafting slots. The last
            // is trash, not a source. Use the exact same slot as projected input.
            var area=adapter==null?null:adapter.nativeArea();
            boolean projected=area!=null&&area.active();
            var direct=projected?area.slotAt(x,y):null;
            if(projected&&direct==null)return null;
            int start=type==CreativeModeTab.Type.INVENTORY?5:0;
            int end=type==CreativeModeTab.Type.INVENTORY?Math.min(46,s.getMenu().slots.size()):s.getMenu().slots.size();
            for(int i=start;i<end;i++){
                var nativeSlot=s.getMenu().getSlot(i);
                if(!nativeSlot.isActive()||projected&&nativeSlot!=direct)continue;
                var r=creativeBounds(nativeSlot);
                if(projected||r.contains(x,y)){
                    if(type==CreativeModeTab.Type.INVENTORY||i>=45)return slot(r,i);
                // Read the original catalog through a weak identity match in the bounded native list.
                // No display index is ever passed to a menu action.
                var stack=nativeSlot.getItem();if(stack.isEmpty())return null;int found=-1;for(int entry=0;entry<Math.min(CreativeData.MAX_ENTRIES,creative.getMenu().items.size());entry++)if(creative.getMenu().items.get(entry)==stack){if(found>=0)return null;found=entry;}
                return found<0?null:catalog(creative,found,r);
            }}return null;
        }
        var container=owner.container();if(container!=null){var target=container.browserTarget(x,y);if(target!=null)return slot(target.anchor(),target.menuSlotId());}
        for(var slot:s.getMenu().slots){PreviewLayout.Rect r;
            if(s instanceof InventoryScreen&&owner.adapter()!=null)r=owner.adapter().nativeSlots().bounds(slot);
            else if(container!=null&&container.moved(slot)){var c=container.cell(slot);r=c==null?null:new PreviewLayout.Rect(c.x(),c.y(),c.size(),c.size());}
            else r=new PreviewLayout.Rect(access.hudinfo$left()+slot.x,access.hudinfo$top()+slot.y,16,16);
            if(r!=null&&r.contains(x,y))return slot(r,slot.index);
        }return null;
    }
    private PreviewLayout.Rect creativeBounds(net.minecraft.world.inventory.Slot slot){var a=(InventoryScreenAccess)current();var r=new PreviewLayout.Rect(a.hudinfo$left()+slot.x,a.hudinfo$top()+slot.y,16,16);var nativeArea=owner.creative()==null?null:owner.creative().nativeArea();if(nativeArea!=null&&nativeArea.active()){var p=nativeArea.plan();String role=CreativeNativeLayout.role(p.type(),p.type()==CreativeModeTab.Type.INVENTORY?slot.getContainerSlot():slot.index);return p.project(role,r,a.hudinfo$left(),a.hudinfo$top());}return r;}
    private Located catalog(CreativeModeInventoryScreen s,int index,PreviewLayout.Rect rect){if(index<0||index>=s.getMenu().items.size()||s.getMenu().items.size()>CreativeData.MAX_ENTRIES)return null;return new Located(new PreviewTarget(PreviewTarget.Source.CREATIVE_CATALOG,s.getMenu().containerId,-1,rect),s.getMenu().items.get(index),new Catalog(CreativeData.tabId(s),index,((CreativeBridge)s).hudinfo$catalogRevision()));}
    private Located retained(){var s=current();if(target==null||s.getMenu()!=menuIdentity.get())return null;if(catalog!=null){if(!(s instanceof CreativeModeInventoryScreen creative)||!catalog.tab().equals(CreativeData.tabId(creative))||catalog.revision()!=((CreativeBridge)creative).hudinfo$catalogRevision())return null;return catalog(creative,catalog.index(),target.anchor());}if(target.menuSlotId()<0||target.menuSlotId()>=s.getMenu().slots.size()||s.getMenu().getSlot(target.menuSlotId())!=slotIdentity.get())return null;return slot(target.anchor(),target.menuSlotId());}
    /** A changed count in the read-only catalog can remeasure its grid without
     * moving either the native source or the pinned frame. Reuse the normal
     * collision checks with the frozen pre-click snapshot. Never confirm here. */
    private boolean samePendingLayout(AbstractContainerScreen<?> s) {
        if (!nativeSession() || frame == null || target == null || s.width != width || s.height != height) return false;
        var anchor = target.anchor();
        var source = find(anchor.x() + anchor.width() * .5, anchor.y() + anchor.height() * .5);
        if (source == null || !target.equals(source.target()) || retained() == null) return false;
        var original = frame.bounds();
        build();
        return pinned && frame != null && frame.bounds().equals(original);
    }
    public void tick(Minecraft mc){
        if(!enabled()){if(frame!=null)clear();return;}var s=current();if(s==null)return;
        String context = context(s);
        long nextRevision = owner.informationRevision(context);
        if(revision!=nextRevision){clear();revision=nextRevision;settings=contextualSettings(context);policy=ContainerBrowserOptions.read(settings);options=ContainerPreviewOptions.read(ContainerPreviewOptions.section(settings));interaction=ContainerInteractionOptions.read(ContainerInteractionOptions.section(settings));order=policy.order();styleRevision=-1;}
        if(styleRevision!=owner.styleRevision(context)&&!session.pending()&&!gesture){styleRevision=owner.styleRevision(context);settings=contextualSettings(context);dirty=true;var m=new HudConfig.Module();try{m.themeOverride=ThemeId.valueOf(settings.get("themeOverride").getAsString());}catch(RuntimeException ignored){}baseStyle=m.themeOverride==null?owner.resolveStyle(owner.settings()):owner.resolveStyle(m);baseTheme=m.themeOverride==null?(owner.settings().themeOverride==null?configs.current().theme:owner.settings().themeOverride):m.themeOverride;style=baseStyle;theme=baseTheme;}
        boolean trigger=options.trigger()==ContainerPreviewOptions.Trigger.HOVER||InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)||InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        if(!live(s)||!policy.enabled()||!pinned&&!trigger||pinned&&!policy.pinned()||!pinned&&!s.getMenu().getCarried().isEmpty()){clear();return;}
        long nextLayout=(owner.adapter()==null?0:owner.adapter().layoutBuilds())+31*(owner.creative()==null?0:owner.creative().layoutBuilds())+997*(owner.container()==null?0:owner.container().builds())+31L*System.identityHashCode(owner.recipeBook()==null?null:owner.recipeBook().plan());boolean nextBook=s.children().stream().anyMatch(child->child instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book&&book.isVisible()),nextEffects=s instanceof InventoryScreen inv&&dev.hudinfo.inventory.InventoryInfo.effectsVisible(inv);
        if(nextLayout!=layoutStamp||nextBook!=bookVisible||nextEffects!=effectsVisible){
            if(session.pending() && (nextBook!=bookVisible||nextEffects!=effectsVisible||!samePendingLayout(s))){
                stop("layout changed during action");
                return;
            }
            layoutStamp=nextLayout;
            bookVisible=nextBook;
            effectsVisible=nextEffects;
            cancelGesture();
            dirty=!session.pending();
        }
        if(width!=s.width||height!=s.height){if(pinned){stop("size");return;}width=s.width;height=s.height;dirty=true;}
        if(nativeSession()){if(!session.tick(interaction)){var why=session.reason();stop("native session: "+why);return;}if(session.pending())return;if(session.takeChanged())refresh=true;}
        double x=mc.mouseHandler.xpos()*s.width/Math.max(1,mc.getWindow().getWidth()),y=mc.mouseHandler.ypos()*s.height/Math.max(1,mc.getWindow().getHeight());var located=pinned||ownsPointer(x,y)?retained():find(x,y);
        if(located==null){if(pinned||++missed>2)stop("source address unavailable");return;}missed=0;
        if(!reader.supports(located.stack(),options)){stop("source unsupported");return;}var content=reader.content(located.stack());
        boolean same=target!=null&&target.menuSlotId()==located.target().menuSlotId()&&Objects.equals(catalog,located.catalog());
        if(pinned&&!nativeSession()&&(!same||located.stack()!=sourceIdentity.get())){stop("source identity");return;}
        boolean changed=contents!=content.identity()||name!=located.stack().get(DataComponents.CUSTOM_NAME)||itemName!=located.stack().get(DataComponents.ITEM_NAME)||display!=located.stack().get(DataComponents.TOOLTIP_DISPLAY)||sourceCount!=located.stack().getCount();
        if(pinned&&!nativeSession()&&changed&&!refresh&&interaction.closeOnChange()){stop("source contents");return;}
        if(refresh||!same||changed||located.stack()!=sourceIdentity.get()){
            cancelGesture();snapshot=reader.read(located.stack(),options,true);contents=content.identity();name=located.stack().get(DataComponents.CUSTOM_NAME);itemName=located.stack().get(DataComponents.ITEM_NAME);display=located.stack().get(DataComponents.TOOLTIP_DISPLAY);sourceCount=located.stack().getCount();sourceIdentity=new WeakReference<>(located.stack());menuIdentity=new WeakReference<>(s.getMenu());slotIdentity=new WeakReference<>(located.catalog()==null?s.getMenu().getSlot(located.target().menuSlotId()):null);catalog=located.catalog();target=located.target();path.clear();resetView();refresh=false;
        }
        if(!located.target().equals(target)){target=located.target();dirty=true;}
        actions=nativeSession()?session.capabilities(interactive()):READ_ONLY;selectionLimit=actions.contains(ContainerActionAdapter.Action.SELECT)?BundleItem.getNumberOfItemsToShow(located.stack()):0;
        if(!pinned&&!policy.hover()){frame=null;card=null;search.setFocused(false);return;}if(dirty)build();
    }
    private boolean nativeSearchFocused(){var s=current();return s!=null&&(s.getFocused() instanceof EditBox||s instanceof CreativeModeInventoryScreen creative&&((CreativeBridge)creative).hudinfo$search().isFocused()||s.children().stream().anyMatch(child->child instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book&&book.isVisible()&&child instanceof dev.hudinfo.inventory.recipe.RecipeBookAccess access&&access.hudinfo$bookSearch()!=null&&access.hudinfo$bookSearch().isFocused()))||owner.adapter()!=null&&owner.adapter().search().isFocused()||owner.creative()!=null&&owner.creative().search().isFocused()||owner.container()!=null&&owner.container().search().isFocused();}
    private int browserSafeArea(){var root=owner.settings().settings;if(current() instanceof CreativeModeInventoryScreen)return CreativeOptions.studio(CreativeOptions.section(root)).safeArea();if(current()!=null&&current().getClass()!=InventoryScreen.class){var descriptor=ContainerScreenAdapterRegistry.find(current()).orElse(null);if(descriptor!=null)return ContainerScreenOptions.studio(ContainerScreenOptions.effective(root,descriptor.id()),descriptor.id()).safeArea();}return InventoryStudioOptions.read(InventoryStudioOptions.section(root)).safeArea();}
    private void hide(String value){frame=null;card=null;dirty=false;reason=value;search.setFocused(false);if(pinned){pinned=false;session.clear();}}
    private Component panelTitle, panelHint, extraHint;

    private Component fullHint,fullTitle;
    private void browserLabels(PreviewSnapshot node, int width) {
        var font=Minecraft.getInstance().font;
        var title=Component.translatable(pinned?"hudinfo.browser.pinned":"hudinfo.browser.title");
        var kind=Component.translatable(actions().size()>1?"hudinfo.browser.interactive":"hudinfo.browser.view");
        panelTitle=Component.translatable("hudinfo.browser.header",title,kind);
        fullTitle=panelTitle;
        if(width<100)panelTitle=Component.translatable("hudinfo.browser.small."+(actions().size()>1?"actions":pinned?"pinned":"view"));
        else if(font.width(panelTitle)>width-24)panelTitle=pinned&&actions().size()==1?title:kind;
        boolean canOpen=policy.navigation()&&path.size()<options.nestedDepth()&&node.entries().stream()
            .anyMatch(e->e.nested()!=null&&e.nested().known());
        boolean canPin=!pinned&&policy.pinned()&&interaction.pinned()&&node.known()&&node.complete()
            &&pinKey!=null&&!pinKey.isUnbound();
        var action=Component.translatable("hudinfo.browser.open_child");
        if(!path.isEmpty())panelHint=Component.translatable("hudinfo.browser.go_back");
        else if(canPin)panelHint=Component.translatable("hudinfo.browser.pin_key",pinKey.getTranslatedKeyMessage());
        else panelHint=Component.translatable("hudinfo.browser.close_key");
        fullHint=panelHint;
        extraHint=null;
        if(width<100){
            if(canPin&&path.isEmpty())panelHint=Component.translatable("hudinfo.browser.small.pin",pinKey.getTranslatedKeyMessage());
            else panelHint=Component.literal(path.isEmpty()?"Esc ×":"Esc ←");
            action=Component.translatable("hudinfo.browser.small.open");
        }
        if(canOpen){
            var both=panelHint.copy().append(" · ").append(action);
            if(font.width(both)<=width-8)panelHint=both;
            else if(actions().size()==1)extraHint=dev.hudinfo.hud.HudText.fit(font,action,width-8);
        }
        panelHint=dev.hudinfo.hud.HudText.fit(font,panelHint,width-8);
    }

    private void build(){var s=current();var node=snapshot==null?null:snapshot.at(path);if(node==null){stop("navigation unavailable");return;}String role=pinned?ContainerBrowserOptions.PINNED:ContainerBrowserOptions.HOVER;geometry=ContainerBrowserOptions.layout(settings,role);
        var a=(InventoryScreenAccess)s;var menu=s instanceof CreativeModeInventoryScreen?CreativeScreenAdapter.reserved(a.hudinfo$left(),a.hudinfo$top(),a.hudinfo$width(),a.hudinfo$height()):new PreviewLayout.Rect(a.hudinfo$left(),a.hudinfo$top(),a.hudinfo$width(),a.hudinfo$height());var blocked=new ArrayList<PreviewLayout.Rect>();
        if(owner.adapter()!=null)blocked.addAll(owner.adapter().reservedAreas());if(owner.creative()!=null&&owner.creative().layout()!=null)for(var p:InventoryPart.values())if(p!=InventoryPart.PREVIEW&&p!=InventoryPart.PINNED&&owner.creative().layout().bounds().containsKey(p))blocked.add(owner.creative().layout().get(p));
        if(owner.creative()!=null&&owner.creative().nativeArea().active()){var nativePlan=owner.creative().nativeArea().plan();blocked.add(nativePlan.bounds());for(var pane:nativePlan.panes().values())blocked.add(pane.bounds());}
        if(owner.container()!=null)blocked.addAll(owner.container().browserReserved());
        if(s instanceof InventoryScreen inv&&dev.hudinfo.inventory.InventoryInfo.effectsVisible(inv))blocked.add(new PreviewLayout.Rect(menu.x()+menu.width(),menu.y(),Math.max(0,s.width-menu.x()-menu.width()),Math.max(0,s.height-menu.y())));
        for (var child : s.children()) {
            var reserved = widgetBounds(child);
            if (reserved != null) blocked.add(reserved);
            if (child instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book && book.isVisible()) {
                var nativeBook = owner.recipeBook();
                if (nativeBook == null || !nativeBook.active() || nativeBook.plan() == null) {
                    hide("native recipe book");
                    return;
                }
                blocked.add(nativeBook.plan().reserve());
            }
        }
        int safe=browserSafeArea();var r=geometry.enabled()?geometry.bounds(s.width,s.height,safe):null;
        if(r!=null&&(r.x()<safe||r.y()<safe||r.x()+r.width()>s.width-safe||r.y()+r.height()>s.height-safe||r.intersects(menu)||blocked.stream().anyMatch(r::intersects))){hide("fixed browser overlaps reserved area");return;}
        if(r==null){
            int preferredW=Math.max(100,(int)Math.ceil(geometry.width()*geometry.scale()));
            int preferredH=Math.max(140,(int)Math.ceil(geometry.height()*geometry.scale()));
            int height=Math.min(s.height-8,preferredH);
            // A centered inventory at GUI width 427 leaves 117 or 118 px between
            // the menu and the edge margins. Fit the whole sidebar before giving up.
            int left=menu.x()-8, right=s.width-menu.x()-menu.width()-8;
            int previous=Integer.MAX_VALUE;
            for(int w:new int[]{preferredW,150,120,Math.max(left,right),Math.min(left,right),100}){
                if(w>=previous || w<100)continue;
                previous=w;
                r=PreviewLayout.fit(s.width,s.height,target.anchor(),menu,blocked,w,height);
                if(r!=null)break;
            }
            // Below 100 px the filters stack. Keep the same exclusions as the full panel.
            if(r==null){
                int cell=(int)Math.round(geometry.cellSize()*geometry.scale());
                int minWidth=Math.max(56,cell+8);
                int maxWidth=Math.min(99,Math.max(left,right));
                outer:for(int w:new int[]{maxWidth,Math.min(left,right),minWidth}){
                    if(w<minWidth||w>maxWidth)continue;
                    for(int h:new int[]{height,200,182}){
                        if(h>height)continue;
                        r=PreviewLayout.fit(s.width,s.height,target.anchor(),menu,blocked,w,h);
                        if(r!=null)break outer;
                    }
                }
            }
        }
        if(r==null){hide("no browser space");return;}
        style=baseStyle;theme=baseTheme;try{var panel=settings.getAsJsonObject("panelThemes").get(role);if(panel!=null){var m=new HudConfig.Module();m.themeOverride=ThemeId.valueOf(panel.getAsString());style=owner.resolveStyle(m);theme=m.themeOverride;}}catch(RuntimeException ignored){}
        view=BrowserView.create(node,search.getValue(),category,order);boolean compact=r.width()<100;
        int top=compact?66:52;
        var area=new PreviewLayout.Rect(r.x(),r.y()+top,r.width(),r.height()-top-32);var crumbs=new StringBuilder("0");for(int id:path)crumbs.append(" › ").append(id+1);
        List<Component> trail=List.of(compact?Component.literal("↳ "+path.size()+"/"+options.nestedDepth()):Component.translatable("hudinfo.browser.depth",path.size(),options.nestedDepth(),crumbs.toString()));
        card=PreviewCard.browser(node,options,style,view,scroll,geometry,area,trail,!path.isEmpty(),s.width,s.height);
        int adjusted=Math.clamp(scroll,0,view.maxScroll(columns(),rows()));
        if(scroll!=adjusted){
            scroll=adjusted;
            card=PreviewCard.browser(node,options,style,view,scroll,geometry,area,trail,!path.isEmpty(),s.width,s.height);
        }
        if(compact&&(!view.rows().isEmpty()&&card.cells().isEmpty()||8+card.lineHeight()*(card.top().size()+card.bottom().size())>area.height())){
            hide("no browser row");return;
        }
        frame=new PinnedPreviewFrame(r,card,new PreviewLayout.Rect(r.x()+r.width()-15,r.y(),15,16),new PreviewLayout.Rect(r.x()+3,r.y()+r.height()-16,r.width()/2-4,14),new PreviewLayout.Rect(r.x()+r.width()/2,r.y()+r.height()-16,r.width()/2-3,14));search.setPosition(r.x()+4,r.y()+18);search.setWidth(r.width()-8);browserLabels(node,r.width());dirty=false;builds++;
    }
}
