package dev.hudinfo.inventory.preview;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.InventoryInfo;
import dev.hudinfo.inventory.studio.InventoryPart;
import dev.hudinfo.inventory.interaction.*;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.theme.*;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Hover and pinned navigation share bounded snapshots; native operations have a separate guarded session. */
public final class ContainerPreview {
    private final ConfigStore configs;private final InventoryInfo owner;private final ThemeManager themes;private final BooleanSupplier healthy;
    private final PreviewReader reader=new PreviewReader();
    private WeakReference<InventoryScreen> screen=new WeakReference<>(null);
    private PreviewTarget target;private PreviewSnapshot snapshot;private PreviewCard card;
    private final PinnedContainerSession session=new PinnedContainerSession();
    private final ContainerBrowser browser;
    private PinnedPreviewFrame frame;private boolean pinned,keyHeld;
    private ContainerInteractionOptions interaction=ContainerInteractionOptions.read(null);
    private KeyMapping pinKey;
    private InputConstants.Key configuredPin;
    private long pinRevision = -1;
    private Set<ContainerActionAdapter.Action> availableActions=Set.of(ContainerActionAdapter.Action.READ);
    private final List<Integer> path=new ArrayList<>();
    private ContainerPreviewOptions options=ContainerPreviewOptions.read(null);
    private Object identity,name,itemName,display,item;private int count,missed,width,height;private long configRevision=-1,geometryRevision=-1,previewStyleRevision=-1,builds;
    private boolean gesture,dirty=true,refresh=true,effectsVisible;
    private PreviewSnapshot.Status sourceStatus;
    public ContainerPreview(ConfigStore configs,InventoryInfo owner,ThemeManager themes,BooleanSupplier healthy){this.configs=configs;this.owner=owner;this.themes=themes;this.healthy=healthy;browser=new ContainerBrowser(configs,owner,reader,session);}
    public ContainerBrowser browser(){return browser;}
    public boolean advanced(){return browser.enabled();}
    public boolean ownsPointer(double x,double y){return browser.ownsPointer(x,y);}
    public boolean ownsKeyboard(){return advanced()&&browser.ownsKeyboard();}
    public PreviewReader reader(){return reader;}
    public PreviewSnapshot snapshot(){return advanced()?browser.snapshot():snapshot;}
    public PreviewCard card(){return advanced()?browser.card():card;}
    public PreviewTarget target(){return advanced()?browser.target():target;}
    public List<Integer> path(){return advanced()?browser.path():List.copyOf(path);}
    public long builds(){return builds+browser.builds();}
    public boolean pinned(){return advanced()?browser.pinned():pinned;}
    public PinnedContainerSession session(){return session;}
    public PinnedPreviewFrame frame(){return advanced()?browser.frame():frame;}
    public void key(KeyMapping value){pinKey=value;browser.key(value);}
    public net.minecraft.network.chat.Component pinLabel() {
        return pinKey == null ? net.minecraft.network.chat.Component.translatable("key.hudinfo.pinPreview")
            : pinKey.getTranslatedKeyMessage();
    }
    private boolean interactive(){return !owner.vanilla() && interaction.actions()&&!interaction.preferVanilla()&&path.isEmpty()&&snapshot!=null&&snapshot.known()&&snapshot.complete();}
    private Set<ContainerActionAdapter.Action> actions(){return session.pending()?Set.of(ContainerActionAdapter.Action.READ):availableActions;}
    private PinnedPreviewFrame.Hit hit(double x,double y){var hit=frame==null?null:frame.hit(x,y,actions());return hit!=null&&!interaction.showActions()&&hit.action()!=ContainerActionAdapter.Action.SELECT?null:hit;}
    private boolean enabled(){return healthy.getAsBoolean() && configs.current().enabled && options.enabled() && options.opacity()>0;}
    private boolean trigger(){return options.trigger()==ContainerPreviewOptions.Trigger.HOVER || InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);}
    public void invalidate(){resetHover();refresh=true;dirty=true;browser.invalidate();}
    public void clear(){browser.clear();session.clear();pinned=false;frame=null;target=null;snapshot=null;card=null;identity=null;name=null;itemName=null;display=null;item=null;path.clear();missed=0;dirty=true;refresh=true;}
    public void close(){resetHover();clear();browser.close();gesture=false;keyHeld=false;screen.clear();}
    private boolean live(Screen current){return !advanced() && enabled() && current==screen.get() && Minecraft.getInstance().gui.screen()==current;}
    private boolean over(double x,double y){return frame!=null?frame.bounds().contains(x,y):card!=null && card.bounds().contains(x,y);}
    private void cancelNative(){var s=screen.get();if(s==null)return;var a=(InventoryScreenAccess)s;a.hudinfo$quickCrafting(false);a.hudinfo$quickCraftSlots().clear();a.hudinfo$doubleclick(false);a.hudinfo$skipRelease(false);a.hudinfo$lastClickSlot(null);}
    public void bind(Screen current){
        close();browser.bind(current);if(current.getClass()!=InventoryScreen.class)return;screen=new WeakReference<>((InventoryScreen)current);
        ScreenEvents.remove(current).register(s->{if(s==screen.get())close();});
        ScreenMouseEvents.allowMouseClick(current).register((s,e)->{
            if(pinned && live(s) && !over(e.x(),e.y())){session.cancelGesture();if(session.pending())clear();gesture=false;return true;}
            if(!live(s) || !over(e.x(),e.y())){gesture=false;return true;}
            gesture=true;cancelNative();
            if(frame!=null){
                if(frame.close().contains(e.x(),e.y())){clear();return false;}
                if(session.pending())return false;
                var hit=hit(e.x(),e.y());
                if(e.button()==InputConstants.MOUSE_BUTTON_LEFT && ContainerInputPolicy.plain(e.modifiers()) && hit!=null){session.arm(hit.action(),hit.selection(),interactive());return false;}
            }
            if((e.button()==InputConstants.MOUSE_BUTTON_LEFT || pinned&&e.button()==InputConstants.MOUSE_BUTTON_RIGHT) && card!=null){
                if(card.back() && e.y()<card.bounds().y()+4+card.lineHeight()){if(!path.isEmpty())path.removeLast();dirty=true;}
                else for(var cell:card.cells())if(cell.bounds().contains(e.x(),e.y()) && cell.entry()!=null && cell.entry().nested()!=null && cell.entry().nested().known()){path.add(cell.position());dirty=true;break;}
            }
            return false;
        });
        ScreenMouseEvents.allowMouseRelease(current).register((s,e)->{if(s!=screen.get())return true;if(gesture || live(s)&&over(e.x(),e.y())){if(gesture&&frame!=null&&e.button()==InputConstants.MOUSE_BUTTON_LEFT&&ContainerInputPolicy.plain(e.modifiers())){var hit=hit(e.x(),e.y());if(hit!=null)session.release(hit.action(),hit.selection(),interactive());else session.cancelGesture();}else session.cancelGesture();gesture=false;cancelNative();return false;}return true;});
        ScreenMouseEvents.allowMouseDrag(current).register((s,e,dx,dy)->{if(s!=screen.get())return true;if(gesture || live(s)&&over(e.x(),e.y())){session.cancelGesture();gesture=true;cancelNative();return false;}return true;});
        ScreenMouseEvents.allowMouseScroll(current).register((s,x,y,h,v)->{if(!live(s))return true;if(over(x,y))return false;if(pinned){var hovered=find((InventoryScreen)s,x,y);if(hovered!=null&&target!=null&&hovered.menuSlotId()==target.menuSlotId())clear();}return true;});
        ScreenKeyboardEvents.allowKeyPress(current).register((s,e)->{
            if(!live(s) || e.key()==InputConstants.KEY_F3 || InputConstants.isKeyDown(InputConstants.KEY_F3))return true;
            if(pinKey!=null&&pinKey.matches(e)&&ContainerInputPolicy.plain(e.modifiers()) && !(s.getFocused() instanceof net.minecraft.client.gui.components.EditBox)){
                if(!keyHeld){keyHeld=true;if(pinned)clear();else if(interaction.pinned()&&target!=null&&snapshot!=null&&snapshot.known()&&snapshot.complete()&&Minecraft.getInstance().player.containerMenu.getCarried().isEmpty()){session.pin((InventoryScreen)s,target.menuSlotId());pinned=true;dirty=true;}}
                return false;
            }
            if(pinned&&e.key()==InputConstants.KEY_ESCAPE){clear();return false;}
            var c=Minecraft.getInstance();var xy=mouse(c,s);if(!over(xy[0],xy[1]))return true;
            boolean action=c.options.keyDrop.matches(e)||c.options.keySwapOffhand.matches(e)||c.options.keyPickItem.matches(e)||Arrays.stream(c.options.keyHotbarSlots).anyMatch(k->k.matches(e));
            if(action){cancelNative();return false;}return true;
        });
        ScreenKeyboardEvents.allowKeyRelease(current).register((s,e)->{if(advanced())return true;if(pinKey!=null&&pinKey.matches(e)){keyHeld=false;return false;}return true;});
        ScreenEvents.afterForeground(current).register((s,g,mx,my,delta)->{
            if(!live(s) || card==null)return;var config=configs.current();var m=owner.settings();var part=pinned?InventoryPart.PINNED:InventoryPart.PREVIEW;var theme=owner.theme(part);
            if(frame!=null)frame.render(g,owner.style(part),options,interaction,theme==ThemeId.VANILLA,mx,my,actions(),session.pending(),session.pending()?-1:session.selected());
            else card.render(g,owner.style(part),options,theme==ThemeId.VANILLA,mx,my);
        });
    }
    private double[] mouse(Minecraft c,Screen s){return new double[]{c.mouseHandler.xpos()*s.width/Math.max(1,c.getWindow().getWidth()),c.mouseHandler.ypos()*s.height/Math.max(1,c.getWindow().getHeight())};}
    private PreviewTarget find(InventoryScreen s,double x,double y){
        var a=owner.adapter();if(a!=null){var found=a.previewTarget(x,y);if(found!=null)return found;}
        var access=(InventoryScreenAccess)s;
        for(var slot:s.getMenu().slots){var r=a==null?new PreviewLayout.Rect(access.hudinfo$left()+slot.x,access.hudinfo$top()+slot.y,16,16):a.nativeSlots().bounds(slot);if(slot.isActive()&&r!=null&&r.contains(x,y))return new PreviewTarget(PreviewTarget.Source.NATIVE_SLOT,s.getMenu().containerId,slot.index,r);}
        return null;
    }
    private ItemStack stack(InventoryScreen s,PreviewTarget source){return source!=null && source.menuId()==s.getMenu().containerId && source.menuSlotId()>=0 && source.menuSlotId()<s.getMenu().slots.size()?s.getMenu().getSlot(source.menuSlotId()).getItem():ItemStack.EMPTY;}
    /** One binding sync for both surfaces. An unrelated config revision does not override Controls. */
    public void syncPinBinding() {
        if (pinKey == null || !healthy.getAsBoolean()) return;

        long revision = configs.revision();
        if (pinRevision != revision) {
            pinRevision = revision;
            int requested = ContainerInteractionOptions.pinKey(ContainerInteractionOptions.section(owner.settings().settings));
            var requestedKey = requested == ContainerInteractionOptions.UNBOUND_PIN
                ? InputConstants.UNKNOWN : InputConstants.Type.KEYBOARD.getOrCreate(requested);
            if (!requestedKey.equals(configuredPin)) {
                configuredPin = requestedKey;
                applyConfiguredPin();
                return;
            }
        }
        if (matchesConfiguredPin()) return;

        var bound = InputConstants.getKey(pinKey.saveString());
        int code = bound.getValue();
        if (bound == InputConstants.UNKNOWN || (bound.getType() == InputConstants.Type.KEYBOARD && code >= 4 && code <= 512)) {
            try {
                var draft = ConfigStore.copy(configs.current());
                ContainerBrowserOptions.editObject(draft.module(InventoryInfo.ID).settings, "containerInteraction")
                    .addProperty("pinKey", bound == InputConstants.UNKNOWN ? ContainerInteractionOptions.UNBOUND_PIN : code);
                configs.save(draft);
                configuredPin = bound;
                pinRevision = configs.revision();
                return;
            } catch (IOException ex) {
                dev.hudinfo.HudInfoClient.LOG.warn("Could not persist preview key", ex);
            }
        }
        applyConfiguredPin();
    }

    private boolean matchesConfiguredPin() {
        return configuredPin == InputConstants.UNKNOWN ? pinKey.isUnbound() : pinKey.matches(configuredPin);
    }

    private void applyConfiguredPin() {
        if (matchesConfiguredPin()) return;
        pinKey.setKey(configuredPin);
        KeyMapping.resetMapping();
    }

    public void suspend() {
        resetHover();
        if (target != null || browser.target() != null || gesture || keyHeld) {
            clear();
            gesture = false;
            keyHeld = false;
        }
    }

    /** Use the native tooltip for ordinary shulker hovers. Pinning still owns its separate panel. */
    private static final boolean OTHER_SHULKER_VIEW = net.fabricmc.loader.api.FabricLoader.getInstance()
            .isModLoaded("shulkerboxtooltip");
    private PreviewSnapshot inline;
    private Object inlineData;
    private net.minecraft.world.inventory.Slot inlineSlot;
    private Screen inlineScreen;
    private ContainerPreviewOptions inlineOptions;
    private void resetHover(){
        inline=null;inlineData=null;inlineSlot=null;inlineScreen=null;inlineOptions=null;
    }
    private boolean inlineAllowed(ContainerPreviewOptions o){
        return !OTHER_SHULKER_VIEW && o.enabled() && o.shulker() && o.tooltip() && o.opacity()>0
                && owner.available() && !InventoryOptions.nativeItemTooltips(owner.settings().settings)
                && !dev.hudinfo.tooltip.TooltipPresentation.nativeInformation()
                && !dev.hudinfo.tooltip.TooltipPresentation.foreignScroll();
    }
    public PreviewSnapshot hoverSnapshot(Screen host,net.minecraft.world.inventory.Slot slot,ItemStack stack){
        if(inline==null || slot==null || slot!=inlineSlot || host!=inlineScreen || pinned() || !healthy.getAsBoolean()
                || !inlineAllowed(inlineOptions) || !ItemStack.matches(slot.getItem(),stack))return null;
        var contents=reader.content(stack);
        return contents!=null && contents.kind()==PreviewSnapshot.Kind.SHULKER
                && contents.status()==PreviewSnapshot.Status.AVAILABLE && contents.identity()==inlineData?inline:null;
    }
    public ContainerPreviewOptions hoverOptions(){return inlineOptions;}
    private boolean grid(PreviewSnapshot s){
        return s!=null && s.kind()==PreviewSnapshot.Kind.SHULKER && s.known() && s.complete()
                && s.capacity()==27 && s.entries().stream().allMatch(e->e.position()>=0&&e.position()<27);
    }
    private void updateHover(Minecraft c){
        if(advanced() || pinned || !healthy.getAsBoolean() || OTHER_SHULKER_VIEW || c.level==null || c.player==null
                || !(c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> host)
                || !owner.supports(host) || c.player.containerMenu!=host.getMenu()
                || !host.getMenu().getCarried().isEmpty()){resetHover();return;}
        var slot=((InventoryScreenAccess)host).hudinfo$hoveredSlot();
        if(slot==null || !slot.isActive() || !(slot.getItem().getItem() instanceof net.minecraft.world.item.BlockItem block)
                || !(block.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock)){resetHover();return;}
        var o=host==screen.get()?options:ContainerPreviewOptions.read(ContainerPreviewOptions.section(owner.settings().settings));
        if(!inlineAllowed(o) || (o.trigger()!=ContainerPreviewOptions.Trigger.HOVER
                && !InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) && !InputConstants.isKeyDown(InputConstants.KEY_RSHIFT))){
            resetHover();return;
        }
        var stack=slot.getItem();
        var contents=reader.content(stack);
        if(contents==null || contents.kind()!=PreviewSnapshot.Kind.SHULKER || contents.status()!=PreviewSnapshot.Status.AVAILABLE
                || contents.identity()==null){resetHover();return;}
        if(slot==inlineSlot && inlineScreen==host && inlineData==contents.identity() && o.equals(inlineOptions))return;
        resetHover();
        var data=host==screen.get() && contents.identity()==identity && target!=null && target.menuSlotId()==slot.index
                ?snapshot:reader.read(stack,o);
        if(!grid(data))return;
        inline=data;inlineData=contents.identity();inlineScreen=host;inlineSlot=slot;inlineOptions=o;
    }
    public void tick(Minecraft c){
        tickPreview(c);
        updateHover(c);
    }

    private void tickPreview(Minecraft c){
        if(!healthy.getAsBoolean()){browser.clear();clear();return;}browser.tick(c);if(advanced())return;
        var geometry = owner.revision("survival");
        if (geometryRevision != geometry) {
            geometryRevision = geometry;
            if (pinned) clear();
            dirty = true;
        }
        var style = owner.styleRevision("survival");
        if (previewStyleRevision != style) {
            previewStyleRevision = style;
            dirty = true;
        }
        var s=screen.get();var next=ContainerPreviewOptions.read(ContainerPreviewOptions.section(owner.settings().settings));
        var nextInteraction=ContainerInteractionOptions.read(ContainerInteractionOptions.section(owner.settings().settings));
        if(!nextInteraction.equals(interaction)||configRevision!=owner.informationRevision("survival")){
            if(pinned)clear();interaction=nextInteraction;
        }
        if(!next.equals(options) || configRevision!=owner.informationRevision("survival")){options=next;configRevision=owner.informationRevision("survival");invalidate();}
        if(s==null || c.gui.screen()!=s || c.level==null || c.player==null || !enabled() || !pinned&&!trigger() || c.player.containerMenu!=s.getMenu() || !pinned&&!s.getMenu().getCarried().isEmpty() || s.children().stream().anyMatch(v->v instanceof RecipeBookComponent<?> r&&r.isVisible())){clear();return;}
        var activeAdapter=owner.adapter();var selectedPart=pinned?InventoryPart.PINNED:InventoryPart.PREVIEW;if(activeAdapter!=null&&activeAdapter.studio()&&activeAdapter.studioBounds(selectedPart)==null){clear();return;}
        if(pinned){if(!session.tick(interaction)||width!=s.width||height!=s.height){clear();return;}if(session.pending())return;if(session.takeChanged())invalidate();}
        var xy=mouse(c,s);var hovered=pinned||over(xy[0],xy[1])?target:find(s,xy[0],xy[1]);
        if(hovered==null){if(++missed>2)clear();return;}missed=0;
        var stack=stack(s,hovered);if(!reader.supports(stack,options)){clear();return;}
        var content=reader.content(stack);Object key=content.identity(),newName=stack.get(DataComponents.CUSTOM_NAME),newItemName=stack.get(DataComponents.ITEM_NAME),newDisplay=stack.get(DataComponents.TOOLTIP_DISPLAY);
        if(refresh || target==null || target.menuSlotId()!=hovered.menuSlotId() || identity!=key || name!=newName || itemName!=newItemName || display!=newDisplay || item!=stack.getItem() || count!=stack.getCount() || sourceStatus!=content.status()){
            sourceStatus=content.status();
            snapshot=reader.read(stack,options);identity=key;name=newName;itemName=newItemName;display=newDisplay;item=stack.getItem();count=stack.getCount();path.clear();dirty=true;refresh=false;
        }
        if(!hovered.equals(target)){target=hovered;dirty=true;}if(width!=s.width || height!=s.height){width=s.width;height=s.height;dirty=true;}
        if(effectsVisible!=dev.hudinfo.inventory.InventoryInfo.effectsVisible(s)){effectsVisible=dev.hudinfo.inventory.InventoryInfo.effectsVisible(s);dirty=true;}
        availableActions=session.capabilities(interactive());
        if(!pinned && target.source()==PreviewTarget.Source.NATIVE_SLOT && grid(snapshot) && inlineAllowed(options)){
            card=null;frame=null;return;
        }
        if(dirty){
            var access=(InventoryScreenAccess)s;var menu=new PreviewLayout.Rect(access.hudinfo$left(),access.hudinfo$top(),access.hudinfo$width(),access.hudinfo$height());var blocked=new ArrayList<PreviewLayout.Rect>();
            var adapter=owner.adapter();if(adapter!=null&&owner.settings().layout.opacity>0)blocked.addAll(adapter.reservedAreas());
            // Native and third-party controls keep their own foreground/input area.
            for(var child:s.children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.visible)
                blocked.add(new PreviewLayout.Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight()));
            if(dev.hudinfo.inventory.InventoryInfo.effectsVisible(s))blocked.add(new PreviewLayout.Rect(menu.x()+menu.width(),menu.y(),Math.max(0,s.width-menu.x()-menu.width()),Math.max(0,s.height-menu.y())));
            PreviewLayout.Rect area=!path.isEmpty() && card!=null?card.bounds():null;
            if(area!=null && (area.x()+area.width()>s.width || area.y()+area.height()>s.height || area.intersects(menu) || blocked.stream().anyMatch(area::intersects)))area=null;
            var node=snapshot==null?null:snapshot.at(path);
            var part=pinned?InventoryPart.PINNED:InventoryPart.PREVIEW;var fixed=adapter!=null&&adapter.studio()?adapter.studioBounds(part):null;
            if(fixed!=null){var p=adapter.studioOptions().panel(part);var scaled=new ContainerPreviewOptions(options.enabled(),options.shulker(),options.bundle(),options.other(),options.mode(),options.counts(),options.capacity(),options.emptySlots(),options.totalCount(),options.tooltip(),options.maximumItems(),options.nestedDepth(),p.scale(),options.opacity(),options.trigger());if(pinned){var settings=new ContainerInteractionOptions(interaction.pinned(),interaction.pinKey(),interaction.actions(),interaction.preferVanilla(),interaction.closeOnChange(),interaction.showActions(),p.scale(),interaction.x(),interaction.y());frame=PinnedPreviewFrame.createAt(node,scaled,settings,owner.style(part),target,menu,blocked,s.width,s.height,!path.isEmpty(),fixed,p.padding());card=frame==null?null:frame.card();}else card=PreviewCard.create(node,scaled,owner.style(part),target,menu,blocked,s.width,s.height,!path.isEmpty(),fixed,p.padding());if(card==null){clear();return;}dirty=false;builds++;return;}
            if(pinned){frame=PinnedPreviewFrame.create(node,options,interaction,owner.style(part),target,menu,blocked,s.width,s.height,!path.isEmpty());card=frame==null?null:frame.card();if(frame==null){clear();return;}}
            else card=PreviewCard.create(node,options,owner.style(part),target,menu,blocked,s.width,s.height,!path.isEmpty(),area);
            dirty=false;builds++;
        }
    }
    /** Standard tooltip augmentation is cached text only; never walks contents in the render callback. */
    public void tooltip(ItemStack stack,List<Component> lines){if(advanced())return;
        if(!enabled() || !trigger() || !options.tooltip() || snapshot==null || target==null || stack.isEmpty())return;
        var content=reader.content(stack);if(content==null || content.identity()!=identity || stack.getItem()!=item || stack.get(DataComponents.CUSTOM_NAME)!=name || stack.get(DataComponents.TOOLTIP_DISPLAY)!=display)return;
        if(grid(snapshot) && inlineAllowed(options))return;
        if(lines.stream().anyMatch(c->c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("hudinfo.preview.header")))return;
        lines.add(Component.translatable("hudinfo.preview.header"));lines.addAll(PreviewCard.summary(snapshot,options));
    }
}
