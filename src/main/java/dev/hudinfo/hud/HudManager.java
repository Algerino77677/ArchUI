package dev.hudinfo.hud;

import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.widget.CustomWidget;
import dev.hudinfo.equipment.EquipmentHudElement;
import dev.hudinfo.equipment.EquipmentHudElement.HandFields;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.module.ModuleRegistry;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeManager;
import dev.hudinfo.theme.ThemeStyle;
import dev.hudinfo.studio.*;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudManager {
    /** Debounce a safe return after a short-lived obstruction. Only geometry
     * survives across frames. Data, visibility and critical notices never wait. */
    private static final class PanelDwell {
        private static final long DWELL_NS = 250_000_000L;
        private record Hold(HudGeometry.Bounds requested, HudGeometry.Bounds safe,
                            HudLayoutPlan.Reason reason, long clearSince) {}
        private final Map<String,Hold> held = new LinkedHashMap<>();
        private int width, height;

        void clear() { held.clear(); }

        HudLayoutPlan apply(HudLayoutPlan next, List<PanelPolicy.Panel> panels, int w, int h) {
            if (width != w || height != h) {
                clear();
                width=w;
                height=h;
            }
            if (!held.isEmpty()) held.keySet().retainAll(next.visible());
            if (held.isEmpty() && next.diagnostics().isEmpty()) return next;
            long now=System.nanoTime();
            Map<String,HudGeometry.Bounds> boxes=null;
            Map<String,HudLayoutPlan.Reason> reasons=null;
            for (var panel : panels) {
                String id=panel.id();
                if (!next.visible().contains(id)) continue;
                var priority=panel.context().priority();
                if (priority==ContextRule.Priority.CRITICAL_DURABILITY || priority==ContextRule.Priority.CRITICAL_HEALTH) {
                    held.remove(id);
                    continue;
                }
                var box=next.bounds(id);
                var old=held.get(id);
                if (old!=null && old.requested.equals(panel.bounds()) && !old.safe.equals(box)
                        && (old.clearSince==0 || now-old.clearSince<DWELL_NS)
                        && clearFor(id,old.safe,next,boxes==null?next.positions():boxes)) {
                    if (old.clearSince==0) held.put(id,new Hold(old.requested,old.safe,old.reason,now));
                    if (boxes==null) {
                        boxes=new LinkedHashMap<>(next.positions());
                        reasons=new LinkedHashMap<>(next.diagnostics());
                    }
                    boxes.put(id,old.safe);
                    reasons.put(id,old.reason);
                } else if (!box.equals(panel.bounds()) && next.diagnostics().containsKey(id)) {
                    // An obstacle that makes the previous box unsafe always wins immediately.
                    if (old==null || !old.safe.equals(box) || !old.requested.equals(panel.bounds()) || old.clearSince!=0)
                        held.put(id,new Hold(panel.bounds(),box,next.diagnostics().get(id),0));
                } else if (old!=null) held.remove(id);
            }
            return boxes==null ? next : new HudLayoutPlan(next.order(),boxes,next.nativeRegions(),next.visible(),reasons);
        }

        private static boolean clearFor(String id,HudGeometry.Bounds box,HudLayoutPlan next,
                                        Map<String,HudGeometry.Bounds> positions) {
            if (HudLayoutPlan.touchesNative(box,next.nativeRegions())) return false;
            for (String peer:next.visible())
                if (!id.equals(peer) && HudLayoutPlan.touchesNative(box,positions.get(peer))) return false;
            return true;
        }
    }


    private static final java.util.Set<String> UI_FONT_MODULES=java.util.Set.of("entity_info","crop_info","block_info","environment_info","effect_info","interaction_info","equipment_main_hand","equipment_off_hand","equipment_armor","equipment_info","external_providers");

    private final ModuleRegistry registry;
    private final ThemeManager themes;
    private final ConfigStore configs;
    private java.util.function.Supplier<dev.hudinfo.config.PreviewSession.Effective> runtime;
    private final dev.hudinfo.vanilla.VanillaHud nativeHud;
    private static final dev.hudinfo.vanilla.VanillaPart[] NATIVE_RESERVED = dev.hudinfo.vanilla.VanillaPart.values();
    private final List<HudElement> ordered = new ArrayList<>();
    private Map<String,Integer> orderedLayers = Map.of();
    private long orderBuilds;
    public long orderBuilds() { return orderBuilds; }
    private long orderedTopology=-1;
    private long orderedRevision = -1;
    private long orderedPreviewRevision;
    private record Presentation(JsonObject global,JsonObject local,JsonObject globalLayout,JsonObject localLayout,JsonObject context,IndicatorStyle style,ContextRule rule,int explicitColors){}
    private final Map<String,Presentation> presentations=new LinkedHashMap<>();
    private record Placement(HudGeometry.Size size,Anchor anchor,double x,double y,double scale,boolean fit,int width,int height,HudGeometry.Bounds box){}
    private final Map<String,Placement> placements=new LinkedHashMap<>();
    private long geometryBuilds;
    private static final HudLayoutPlan EMPTY_PLAN = HudLayoutPlan.editor(List.of(), Map.of());
    private HudLayoutPlan lastPlan = EMPTY_PLAN;
    private final PanelDwell dwell=new PanelDwell(), widgetDwell=new PanelDwell();
    private java.lang.ref.WeakReference<net.minecraft.client.player.LocalPlayer> dwellPlayer=new java.lang.ref.WeakReference<>(null);
    private void clearDwell(){dwell.clear();widgetDwell.clear();}
    public HudLayoutPlan lastPlan() { return lastPlan; }
    public Map<String,HudLayoutPlan.Reason> diagnostics() { return lastPlan.diagnostics(); }
    private List<String> environmentBlockers = List.of();
    public List<String> environmentBlockers() { return environmentBlockers; }
    public Set<String> lastDrawn() { return lastPlan.visible(); }
    public long geometryBuilds(){return geometryBuilds;}
    public int cachedPlacements(){return placements.size();}
    private static JsonObject copy(JsonObject j){return j==null?null:j.deepCopy();}
    private Presentation presentation(HudConfig c,HudElement e){var m=c.module(e.id());var p=presentations.get(e.id());
        if(p==null||!Objects.equals(p.global,c.indicatorTheme)||!Objects.equals(p.local,m.indicatorTheme)||!Objects.equals(p.globalLayout,c.indicatorLayout)||!Objects.equals(p.localLayout,m.indicatorLayout)||!Objects.equals(p.context,m.context)){
            p=new Presentation(copy(c.indicatorTheme),copy(m.indicatorTheme),copy(c.indicatorLayout),copy(m.indicatorLayout),copy(m.context),IndicatorStyle.resolve(c,e.id()),ContextRule.read(m.context,e.id()),IndicatorStyle.explicitColors(c.indicatorTheme,m.indicatorTheme));presentations.put(e.id(),p);
        }e.configureIndicator(p.style,p.explicitColors);return p;
    }

    public HudManager(ModuleRegistry registry, ThemeManager themes, ConfigStore configs) {
        this(registry, themes, configs, null);
    }

    public HudManager(ModuleRegistry registry, ThemeManager themes, ConfigStore configs, dev.hudinfo.vanilla.VanillaHud nativeHud) {
        this.nativeHud = nativeHud;
        this.registry = registry;
        this.themes = themes;
        this.configs = configs;
        runtime = () -> new dev.hudinfo.config.PreviewSession.Effective(configs.current(), configs.revision(), 0);
    }
    public void runtimeConfig(java.util.function.Supplier<dev.hudinfo.config.PreviewSession.Effective> runtime) {
        this.runtime = runtime;
    }

    public List<HudElement> elements() { return registry.hud(); }
    public List<HudElement> editorElements(HudConfig config) { dev.hudinfo.HudInfoClient.instance().customWidgets().synchronize(config);return elements().stream().filter(e -> e.showInEditor(config)).toList(); }
    public void sample(GuiGraphicsExtractor graphics, HudConfig config, int x, int y, int width, int height) {
        if (elements().isEmpty()) return;
        HudElement element = elements().getFirst();
        registry.guard(element, "theme preview", () -> {
            // The palette preview always reflects the global theme, independent of local overrides.
            ThemeStyle style = themes.resolve(config, new HudConfig.Module());
            element.configure(config, true);
            presentation(config,element);
            var size = element.measure(Minecraft.getInstance(), style, true);
            float scale = (float) Math.min(1, Math.min(width / size.width(), height / size.height()));
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(x, y).scale(scale);
                element.render(new HudPainter(graphics, (UI_FONT_MODULES.contains(element.id())?dev.hudinfo.theme.NativeTypography.font():Minecraft.getInstance().font), style, 1), true);
            } finally { graphics.pose().popMatrix(); }
        });
    }
    public HudGeometry.Bounds bounds(HudElement element, HudConfig config, int width, int height, boolean preview) {
        HudConfig.Module settings = config.module(element.id());
        element.configure(config, preview);
        presentation(config,element);
        var size=element.measure(Minecraft.getInstance(), themes.resolve(config, settings), preview);var l=settings.layout;var position=dev.hudinfo.config.SharedTargetPlacement.position(config,element.id());
        if (!preview && sectionOwners.contains(element.id()) && targetSection != null) {
            var extra = targetSection.size(Minecraft.getInstance(), themes.resolve(config, settings), false);
            double density=element instanceof dev.hudinfo.entity.EntityInfo e?e.presentationScale():element instanceof dev.hudinfo.block.BlockInfo block?block.presentationScale():1;size = new HudGeometry.Size(Math.max(size.width(), extra.width()*density), size.height() + extra.height()*density);
        }
        String key=element.id()+(preview?"/preview":"/live");var p=placements.get(key);
        if(p!=null&&p.size.equals(size)&&p.anchor==position.anchor&&p.x==position.x&&p.y==position.y&&p.scale==l.scale&&p.fit==l.fitSmallScreens&&p.width==width&&p.height==height)return element instanceof dev.hudinfo.menu.MenuPreview menu?menu.constrainBounds(p.box,width,height):p.box;
        var box=HudGeometry.resolve(l,position,size,width,height);placements.put(key,new Placement(size,position.anchor,position.x,position.y,l.scale,l.fitSmallScreens,width,height,box));geometryBuilds++;return element instanceof dev.hudinfo.menu.MenuPreview menu?menu.constrainBounds(box,width,height):box;
    }
    public void clearRuntime() {
        HudLayoutPlan.clearCache();
        clearDwell();dwellPlayer.clear();
        deferredFrame.clear();deferredConfig=null;
        targetSection=null;sectionOwners.clear();ordered.clear();orderedLayers=Map.of();orderedTopology=-1;
        lastPlan = EMPTY_PLAN;
        environmentBlockers = List.of();
        if (!placements.isEmpty()) placements.clear();
        if (!presentations.isEmpty()) presentations.clear();
    }
    public void render(GuiGraphicsExtractor graphics) {
        render(graphics,false,List.of());
    }
    private dev.hudinfo.interaction.InteractionInfo interaction;
    private dev.hudinfo.interaction.InteractionInfo.Card targetSection;
    private final java.util.Set<String> sectionOwners = new java.util.HashSet<>(2);
    public void interactionInfo(dev.hudinfo.interaction.InteractionInfo module) { interaction = module; }

    public void renderInventory(GuiGraphicsExtractor graphics,List<HudGeometry.Bounds> blocked){render(graphics,true,blocked);}
    public boolean contextAllows(HudElement element,HudConfig config,boolean inventory){
        var c=Minecraft.getInstance();var p=c.player;if(p==null||c.level==null)return false;
        var rule = element instanceof CustomWidget widget ? widget.rule() : presentation(config, element).rule;
        var kind = rule.rule();
        if (inventory || kind == ContextRule.Rule.INVENTORY_OPEN) {
            return inventory && kind == ContextRule.Rule.INVENTORY_OPEN;
        }
        if (kind == ContextRule.Rule.ALWAYS) return true;
        if(element instanceof dev.hudinfo.widget.CustomWidget widget)return widget.permits(rule);

        boolean holding = kind == ContextRule.Rule.HOLDING_ITEM
            && (!p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty());
        boolean entity = kind == ContextRule.Rule.TARGET_ENTITY
            && element instanceof dev.hudinfo.entity.EntityInfo info && info.snapshot() != null && !info.stale();
        boolean crop = kind == ContextRule.Rule.TARGET_CROP
            && element instanceof dev.hudinfo.crop.CropInfo info && info.snapshot() != null && !info.stale();
        boolean effect = kind == ContextRule.Rule.EFFECT_ACTIVE
            && element instanceof dev.hudinfo.effect.EffectInfo info && info.hasDisplayEffects(c);
        double maximumHealth = kind == ContextRule.Rule.HEALTH_BELOW ? p.getMaxHealth() : 0;
        Double health = maximumHealth > 0 ? 100.0 * p.getHealth() / maximumHealth : null;
        Double durability = kind == ContextRule.Rule.DURABILITY_BELOW ? element.durabilityPercent() : null;
        return rule.allows(new ContextRule.Facts(holding, entity, crop, effect, health, durability, false));
    }
    private void render(GuiGraphicsExtractor graphics,boolean inventory,List<HudGeometry.Bounds> blocked) {
        lastPlan = EMPTY_PLAN;
        Minecraft client = Minecraft.getInstance();
        var effective = runtime.get();
        HudConfig config = effective.config();
        if (!config.enabled || client.level == null || client.player == null || client.gui.hud.isHidden()) {clearDwell();if(client.level==null){placements.clear();presentations.clear();}return;}
        if(inventory||client.gui.screen()!=null||dwellPlayer.get()!=client.player){
            clearDwell();
            if(!inventory&&client.gui.screen()!=null)return;
            if(dwellPlayer.get()!=client.player)dwellPlayer=new java.lang.ref.WeakReference<>(client.player);
        }
        if (orderedTopology!=registry.topologyRevision()||orderedRevision != effective.committedRevision() || orderedPreviewRevision != effective.previewRevision()) {
            clearDwell();
            boolean topologyChanged=orderedTopology!=registry.topologyRevision();
            orderedTopology=registry.topologyRevision();
            presentations.keySet().removeIf(id->dev.hudinfo.widget.WidgetOptions.custom(id)&&!dev.hudinfo.widget.WidgetOptions.valid(id,config.modules.get(id)));
            placements.keySet().removeIf(key->{int split=key.indexOf('/');String id=split<0?key:key.substring(0,split);return dev.hudinfo.widget.WidgetOptions.custom(id)&&!dev.hudinfo.widget.WidgetOptions.valid(id,config.modules.get(id));});
            var layers = new LinkedHashMap<String,Integer>();
            for (var element : elements()) if(!dev.hudinfo.widget.WidgetOptions.custom(element.id())||dev.hudinfo.widget.WidgetOptions.valid(element.id(),config.modules.get(element.id())))layers.put(element.id(), config.module(element.id()).layout.zIndex);
            if (topologyChanged || !layers.equals(orderedLayers)) {
                orderedLayers = Map.copyOf(layers);
                ordered.clear();
                ordered.addAll(elements().stream().filter(e->layers.containsKey(e.id())).toList());
                ordered.sort(Comparator.comparingInt(e -> layers.get(e.id())));
                orderBuilds++;
            }
            orderedRevision = effective.committedRevision();
            orderedPreviewRevision = effective.previewRevision();
        }
        var panels=new ArrayList<PanelPolicy.Panel>();
        targetSection = null;
        sectionOwners.clear();
        if (!inventory && interaction != null && registry.active(interaction)
                && config.module(interaction.id()).layout.opacity > 0 && contextAllows(interaction, config, false)) {
            targetSection = interaction.target(client);
            if (targetSection != null) {
                boolean breaking = targetSection.destroyStage() >= 0;
                for (var id : breaking ? List.of("crop_info", "block_info") : List.of("entity_info")) {
                    var owner = ordered.stream().filter(e -> id.equals(e.id())).findFirst().orElse(null);
                    if (owner == null || !registry.active(owner) || config.module(id).layout.opacity<=0) continue;
                    owner.configure(config, false);
                    if (owner.visible(client) && contextAllows(owner, config, false) && currentTarget(owner, client)) {
                        sectionOwners.add(id);
                    }
                }
            }
        }
        // Only live gameplay competes with fading chat. Never bake this temporary exclusion
        // into Studio, the inventory projection, or the persisted module positions.
        var chat = inventory ? null : dev.hudinfo.chat.ChatPresentation.reservedBounds();
        var toasts = inventory ? List.<HudGeometry.Bounds>of() : dev.hudinfo.notification.NativeNotifications.gameplayReservations(graphics.guiWidth());
        var nativeRegions = inventory ? List.<HudGeometry.Bounds>of() : nativeRegions(graphics.guiWidth(), graphics.guiHeight(), chat);
        if (!toasts.isEmpty() && nativeHud!=null) nativeRegions.addAll(toasts);
        for (HudElement element : ordered) {
            // TooltipPreview is an editor adapter. Native tooltips own gameplay extraction.
            if(element instanceof CustomWidget||element instanceof dev.hudinfo.tooltip.TooltipPreview)continue;
            if(element instanceof dev.hudinfo.equipment.EquipmentHudElement equipment&&nativeHud!=null)equipment.offhandOwned(nativeHud.panels().context().offhandOwns(config));
            if (element == interaction && (!sectionOwners.isEmpty() || targetSection == null)) continue;
            if (targetSection != null && (element instanceof dev.hudinfo.entity.EntityInfo
                    || element instanceof dev.hudinfo.crop.CropInfo) && !currentTarget(element, client)) continue;
            if (registry.active(element) && config.module(element.id()).layout.opacity>0) registry.guard(element, "HUD render", () -> {
                element.configure(config, false);
                if(!inventory&&dev.hudinfo.config.SharedTargetPlacement.active(config,element.id())&&element instanceof dev.hudinfo.entity.EntityInfo&&client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit&&hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)return;
                if ((inventory?element.visibleInInventory(client):element.visible(client))&&contextAllows(element,config,inventory)){
                    var b=bounds(element,config,graphics.guiWidth(),graphics.guiHeight(),false);
                    if(blocked.stream().noneMatch(o->PanelPolicy.overlaps(b,o)))panels.add(new PanelPolicy.Panel(element.id(),b,presentation(config,element).rule));
                }
            });
        }
        var resolved = resolvePanels(panels, nativeRegions, graphics.guiWidth(), graphics.guiHeight(), ordered, chat, config, toasts);
        var settled = inventory ? resolved.plan() : dwell.apply(resolved.plan(),panels,graphics.guiWidth(),graphics.guiHeight());
        var plan = withWidgets(settled,config,graphics.guiWidth(),graphics.guiHeight(),ordered,inventory,blocked,null);
        environmentBlockers = resolved.environmentBlockers();
        if(!inventory&&dev.hudinfo.external.ContextProviders.deferred()){dev.hudinfo.external.ContextProviders.claim(graphics,plan.visible().stream().filter(id->ordered.stream().anyMatch(e->e.id().equals(id)&&currentTarget(e,client))).collect(java.util.stream.Collectors.toSet()));deferredFrame=new java.lang.ref.WeakReference<>(graphics);deferredConfig=config;}
        for (var element : ordered) if (plan.visible().contains(element.id())&&(inventory||!dev.hudinfo.external.ContextProviders.deferred()||!dev.hudinfo.external.ContextProviders.CONTEXT.contains(element.id())))
            registry.guard(element, "HUD draw", () -> draw(graphics, element, config, false, plan.bounds(element.id())));
        lastPlan = plan;
        if(!inventory&&dev.hudinfo.external.ContextProviders.deferred())return;
        targetSection = null;
        sectionOwners.clear();
    }

    private java.lang.ref.WeakReference<GuiGraphicsExtractor> deferredFrame=new java.lang.ref.WeakReference<>(null);private HudConfig deferredConfig;
    /** Late public Fabric HUD layer runs after providers; independent HUD/effect ownership stays in its original layer. */
    public void renderDeferred(GuiGraphicsExtractor g){if(deferredFrame.get()!=g||deferredConfig==null)return;deferredFrame.clear();var config=deferredConfig;deferredConfig=null;var old=lastPlan;var reserved=new ArrayList<HudGeometry.Bounds>(old.nativeRegions());var panels=new ArrayList<PanelPolicy.Panel>();for(var id:old.visible())if(!dev.hudinfo.external.ContextProviders.CONTEXT.contains(id))reserved.add(old.bounds(id));reserved.addAll(dev.hudinfo.external.ContextProviders.reservations(g));for(var element:ordered)if(old.visible().contains(element.id())&&dev.hudinfo.external.ContextProviders.CONTEXT.contains(element.id())&&!(currentTarget(element,Minecraft.getInstance())&&dev.hudinfo.external.ContextProviders.suppress(element.id(),g)))panels.add(new PanelPolicy.Panel(element.id(),dev.hudinfo.external.ContextProviders.place(old.bounds(element.id()),g),presentation(config,element).rule));var late=HudLayoutPlan.gameplay(panels,reserved,g.guiWidth(),g.guiHeight());for(var element:ordered)if(late.visible().contains(element.id()))registry.guard(element,"contextual HUD draw",()->draw(g,element,config,false,late.bounds(element.id())));var visible=new java.util.LinkedHashSet<String>(old.visible());visible.removeAll(dev.hudinfo.external.ContextProviders.CONTEXT);visible.addAll(late.visible());var positions=new LinkedHashMap<>(old.positions());positions.putAll(late.positions());var reasons=new LinkedHashMap<>(old.diagnostics());reasons.putAll(late.diagnostics());for(var id:old.visible())if(dev.hudinfo.external.ContextProviders.suppress(id,g))reasons.put(id,HudLayoutPlan.Reason.TARGET_OWNED);lastPlan=new HudLayoutPlan(old.order(),positions,old.nativeRegions(),visible,reasons);targetSection=null;sectionOwners.clear();}

    private static boolean currentTarget(HudElement element, Minecraft client) {
        if (element instanceof dev.hudinfo.entity.EntityInfo entity) {
            return !entity.stale() && entity.snapshot() != null
                && client.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                && hit.getEntity().getUUID().equals(entity.snapshot().uuid());
        }
        if (element instanceof dev.hudinfo.crop.CropInfo crop) {
            return !crop.stale() && crop.snapshot() != null
                && client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && hit.getBlockPos().asLong() == crop.snapshot().position();
        }
        return true;
    }

    // Decide native and first-party ownership once. A custom card may use the remaining
    // area, but cannot change the outcome that determined its own contents.
    private HudLayoutPlan withWidgets(HudLayoutPlan base,HudConfig config,int width,int height,
            List<HudElement> elements,boolean inventory,List<HudGeometry.Bounds> blocked,
            Map<String,HudGeometry.Bounds> editor){
        if(dev.hudinfo.HudInfoClient.instance().customWidgets().instanceCount()==0)return base;
        HandFields fields=HandFields.NONE;
        if(base.visible().contains("equipment_main_hand")){
            for(var e:elements)if(e instanceof EquipmentHudElement equipment&&e.id().equals("equipment_main_hand")){
                var m=config.module(e.id());
                if(m.layout.opacity>0)fields=equipment.handFields(Math.round(255*m.layout.opacity*themes.resolve(config,m).textOpacity)>0);
                break;
            }
        }
        final HandFields available=fields;
        var custom=new ArrayList<PanelPolicy.Panel>();
        var client=Minecraft.getInstance();
        for(var e:elements)if(e instanceof CustomWidget widget&&(editor!=null||registry.active(e))){
            registry.guard(widget,"widget layout",()->{
                widget.configure(config,false);
                widget.owner(available);
                boolean eligible=widget.enabled(config)&&config.module(e.id()).layout.opacity>0&&
                        (inventory?widget.visibleInInventory(client):widget.visible(client));
                if(!eligible&&editor==null)return;
                var box=bounds(widget,config,width,height,!eligible);
                if(editor!=null)editor.put(widget.id(),box);
                if(eligible&&blocked.stream().noneMatch(b->PanelPolicy.overlaps(box,b)))
                    custom.add(new PanelPolicy.Panel(widget.id(),box,widget.rule()));
            });
        }
        if(custom.isEmpty()){if(editor==null)widgetDwell.clear();return base;}
        var reserved=new ArrayList<>(base.nativeRegions());
        reserved.addAll(blocked);
        for(String id:base.visible())if(base.bounds(id)!=null)reserved.add(base.bounds(id));
        var widgets=HudLayoutPlan.gameplay(custom,reserved,width,height);
        if(!inventory&&editor==null)widgets=widgetDwell.apply(widgets,custom,width,height);
        var positions=new LinkedHashMap<>(base.positions());positions.putAll(widgets.positions());
        var reasons=new LinkedHashMap<>(base.diagnostics());reasons.putAll(widgets.diagnostics());
        var visible=new java.util.LinkedHashSet<>(base.visible());visible.addAll(widgets.visible());
        return new HudLayoutPlan(base.order(),positions,base.nativeRegions(),visible,reasons);
    }

    private record ResolvedPanels(HudLayoutPlan plan, List<String> environmentBlockers) {}

    private ResolvedPanels resolvePanels(List<PanelPolicy.Panel> panels, List<HudGeometry.Bounds> nativeRegions,
                                         int width, int height, List<HudElement> layers, HudGeometry.Bounds chat, HudConfig config, List<HudGeometry.Bounds> toasts) {
        var main=config.modules.get("equipment_main_hand");
        var off=config.modules.get("equipment_off_hand");
        // Opposite screen anchors can converge as the window or GUI scale changes.
        // Preserve same-anchor compositions and the authored coordinates in Demo.
        boolean opposingHands=main!=null&&off!=null&&Math.abs(main.layout.anchor.x-off.layout.anchor.x)==1;
        // Environment is ambient: existing panels keep their layout and priority decisions.
        var environment = panels.stream().filter(panel -> panel.id().equals("environment_info")).findFirst().orElse(null);
        if (environment != null) panels.remove(environment);
        PanelPolicy.Panel coveredBlock = null;
        boolean cropCandidate = panels.stream().anyMatch(panel -> panel.id().equals("crop_info"));
        if (cropCandidate) {
            for (var element : layers) {
                if (element instanceof dev.hudinfo.block.BlockInfo block && block.cropOwnsTarget()) {
                    var withoutBlock = panels.stream().filter(panel -> !panel.id().equals(block.id())).toList();
                    if (HudLayoutPlan.gameplay(withoutBlock, nativeRegions, width, height, opposingHands).visible().contains("crop_info")) {
                        coveredBlock = panels.stream().filter(panel -> panel.id().equals(block.id())).findFirst().orElse(null);
                        if (coveredBlock != null) panels.remove(coveredBlock);
                    }
                    break;
                }
            }
        }
        var plan = HudLayoutPlan.gameplay(panels, nativeRegions, width, height, opposingHands);
        var reasons = new LinkedHashMap<>(plan.diagnostics());
        var visible = new java.util.LinkedHashSet<>(plan.visible());
        var positions = new LinkedHashMap<>(plan.positions());
        if (coveredBlock != null) {
            positions.put(coveredBlock.id(), coveredBlock.bounds());
            reasons.put(coveredBlock.id(), HudLayoutPlan.Reason.TARGET_OWNED);
        }
        List<String> blockers = List.of();
        if (environment != null) {
            var nativeBlockers = nativeBlockers(environment.bounds(), width, height, chat, toasts);
            blockers = nativeBlockers.isEmpty() ? panels.stream()
                .filter(panel -> visible.contains(panel.id()) && PanelPolicy.overlaps(environment.bounds(), plan.bounds(panel.id())))
                .map(PanelPolicy.Panel::id).toList() : nativeBlockers;
            positions.put(environment.id(), environment.bounds());
            if (!HudLayoutPlan.inside(environment.bounds(), width, height))
                reasons.put(environment.id(), HudLayoutPlan.Reason.OUTSIDE_VIEWPORT);
            else if (blockers.isEmpty()) visible.add(environment.id());
            else reasons.put(environment.id(), nativeBlockers.isEmpty()
                ? HudLayoutPlan.Reason.PRIORITY_COLLISION : HudLayoutPlan.Reason.NATIVE_COLLISION);
        }
        return new ResolvedPanels(new HudLayoutPlan(plan.order(), positions, nativeRegions, visible, reasons), blockers);
    }
    private List<HudGeometry.Bounds> nativeRegions(int width, int height, HudGeometry.Bounds chat) {
        if (nativeHud == null) return List.of();
        var regions = new ArrayList<HudGeometry.Bounds>();
        for (var part : NATIVE_RESERVED) {
            var bounds = nativeHud.reservedBounds(part, width, height);
            if (bounds != null) regions.add(bounds);
        }
        var crosshair = crosshairRegion(width, height);
        if (crosshair != null) regions.add(crosshair);
        if (chat != null) regions.add(chat);
        return regions;
    }

    private static HudGeometry.Bounds crosshairRegion(int width, int height) {
        var client = Minecraft.getInstance();
        if (!client.options.getCameraType().isFirstPerson() || client.player == null) return null;
        var app=dev.hudinfo.HudInfoClient.instance();
        return CrosshairGeometry.exclusion(width,height,app==null?null:app.pointer(dev.hudinfo.config.PointerOptions.CROSSHAIR));
    }

    private List<String> nativeBlockers(HudGeometry.Bounds bounds, int width, int height, HudGeometry.Bounds chat, List<HudGeometry.Bounds> toasts) {
        if (nativeHud == null) return List.of();
        var blockers = new ArrayList<String>();
        for (var part : NATIVE_RESERVED) {
            var reserved = nativeHud.reservedBounds(part, width, height);
            if (reserved != null && HudLayoutPlan.touchesNative(bounds, reserved)) blockers.add("native." + part.id);
        }
        var crosshair = crosshairRegion(width, height);
        if (crosshair != null && HudLayoutPlan.touchesNative(bounds, crosshair)) blockers.add("native.crosshair");
        if (chat != null && HudLayoutPlan.touchesNative(bounds, chat)) blockers.add("native.chat");
        if (HudLayoutPlan.touchesNative(bounds, toasts)) blockers.add("native.notifications");
        return List.copyOf(blockers);
    }

    public void preview(GuiGraphicsExtractor graphics, HudConfig draft, String selected, boolean outlines) {
        preview(graphics,draft,selected,outlines,DemoContext.ALL);
    }
    public void preview(GuiGraphicsExtractor graphics, HudConfig draft, String selected, boolean outlines,DemoContext context) {
        var plan = editorPlan(draft, graphics.guiWidth(), graphics.guiHeight(), context);
        drawEditorPlan(graphics, draft, selected, outlines, plan, true);
    }
    public void drawEditorPlan(GuiGraphicsExtractor graphics, HudConfig draft, String selected, boolean outlines,
                               HudLayoutPlan plan, boolean demo) {
        drawEditorPlan(graphics,draft,selected,outlines,plan,demo,1);
    }
    public void drawEditorPlan(GuiGraphicsExtractor graphics,HudConfig draft,String selected,boolean outlines,HudLayoutPlan plan,boolean demo,double otherOpacity){
        List<HudElement> previewOrder = plan.order();
        for (HudElement element : previewOrder) registry.guard(element, "editor preview", () -> {
            if (plan.visible().contains(element.id())) draw(graphics, element, draft, demo, plan.bounds(element.id()),element.id().equals(selected)?1:otherOpacity);
            if (outlines && plan.visible().contains(element.id()) && (selected==null || selected.equals(element.id()))) {
                HudGeometry.Bounds box = plan.bounds(element.id());
                int color = element.id().equals(selected) ? 0xFF67E8C1 : draft.module(element.id()).enabled ? 0xFFABB7C7 : 0xFFFFA070;
                graphics.outline((int) box.x(), (int) box.y(), (int) Math.ceil(box.width()), (int) Math.ceil(box.height()), color);
            }
        });
    }
    public HudLayoutPlan editorPlan(HudConfig draft, int width, int height, DemoContext context) {
        var elements = new ArrayList<>(editorElements(draft));
        elements.removeIf(e -> !context.includes(e.id()) || registry.failed(e.id()));
        elements.sort(Comparator.comparingInt(e -> draft.module(e.id()).layout.zIndex));
        var positions = new LinkedHashMap<String, HudGeometry.Bounds>();
        for (var element : elements) {
            registry.guard(element, "editor geometry", () -> positions.put(element.id(), bounds(element, draft, width, height, true)));
        }
        elements.removeIf(e -> !positions.containsKey(e.id()));
        return HudLayoutPlan.editor(elements, positions);
    }

    private String studioAvailability(HudConfig draft, HudElement element, Minecraft client) {
        String id = element.id();
        if (registry.failed(id)) return "error";
        // The provider summary reports installed and inactive integrations too.
        if (id.equals("external_providers") && client.level!=null && client.player!=null) return "visible";
        var module = draft.module(id);
        if (element instanceof EquipmentHudElement equipment) {
            if(nativeHud!=null)equipment.offhandOwned(nativeHud.panels().context().offhandOwns(draft));
            var reason=equipment.disabledReason(draft);
            if(reason!=null)return reason;
        } else if (!draft.enabled || !element.enabled(draft)) return "disabled";
        if (module.layout.opacity<=0 && !(element instanceof dev.hudinfo.menu.MenuPreview)) return "transparent";
        if (id.equals("effect_info") && dev.hudinfo.vanilla.PresentationVisibility.hidden(draft,dev.hudinfo.vanilla.VanillaPart.EFFECTS))
            return "hidden";
        if (client.player == null || client.level == null) return "no_data";
        if (id.equals("block_info") && dev.hudinfo.config.BlockInfoOptions.read(module.settings) == dev.hudinfo.config.BlockInfoOptions.HIDDEN
                || id.equals("environment_info") && dev.hudinfo.config.EnvironmentOptions.read(module.settings).mode() == dev.hudinfo.config.EnvironmentOptions.Mode.HIDDEN
                || id.startsWith("food_") && dev.hudinfo.config.FoodOptions.read(draft.module("food_info").settings).worldMode() == dev.hudinfo.config.FoodOptions.WorldMode.HIDDEN)
            return "hidden";
        element.configure(draft, false);
        if (!contextAllows(element, draft, false)) return "rule";
        if (!element.visibleInStudio(client)) return id.equals("block_info") || id.equals("crop_info") || id.equals("entity_info") ? "no_target" : "no_data";
        return "visible";
    }

    public String studioVisibility(HudConfig draft, String id, int width, int height, HudLayoutPlan plan) {
        var element = elements().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElse(null);
        if (element == null) return "no_data";
        String availability = studioAvailability(draft, element, Minecraft.getInstance());
        if (!availability.equals("visible")) return availability;
        var box = plan.bounds(id);
        var layout = dev.hudinfo.config.SharedTargetPlacement.position(draft,id);
        if (box != null && plan.visible().contains(id)) {
            double x = layout.anchor.x * (width - box.width()) + layout.x * width;
            double y = layout.anchor.y * (height - box.height()) + layout.y * height;
            if (x < -.001 || y < -.001 || x + box.width() > width + .001 || y + box.height() > height + .001)
                return "off_screen_clamped";
        }
        var reason = plan.diagnostics().get(id);
        if (reason == HudLayoutPlan.Reason.OUTSIDE_VIEWPORT) return "off_screen";
        if (reason == HudLayoutPlan.Reason.NATIVE_COLLISION)
            return plan.visible().contains(id) ? "native_adjusted" : "native_reserved";
        if (reason == HudLayoutPlan.Reason.TARGET_OWNED) return "target_owned";
        if (reason == HudLayoutPlan.Reason.PRIORITY_COLLISION) return plan.visible().contains(id) ? "peer_adjusted" : "priority_collision";
        return plan.visible().contains(id) ? "visible" : "no_data";
    }

    public HudLayoutPlan studioPlan(HudConfig draft, int width, int height, DemoContext context, boolean demo) {
        return studioPlan(draft,width,height,context,demo,false);
    }

    public HudLayoutPlan studioPlan(HudConfig draft, int width, int height, DemoContext context, boolean demo, boolean presetSample) {
        return studioPlan(draft,width,height,context,demo,presetSample,false);
    }
    public HudLayoutPlan studioPlan(HudConfig draft,int width,int height,DemoContext context,boolean demo,boolean presetSample,boolean gameplayOnly) {
        var ordered = new ArrayList<>(editorElements(draft));
        ordered.removeIf(element -> !context.includes(element.id()) || registry.failed(element.id())
            || presetSample && (!draft.enabled || !element.enabled(draft) || element.id().startsWith("demo_")));
        if(presetSample&&dev.hudinfo.config.SharedTargetPlacement.enabled(draft)){
            String representative=java.util.List.of("block_info","entity_info","crop_info","interaction_info").stream().filter(id->draft.module(id).enabled).findFirst().orElse("");
            ordered.removeIf(e->dev.hudinfo.config.SharedTargetPlacement.IDS.contains(e.id())&&!e.id().equals(representative));
        }
        ordered.sort(Comparator.comparingInt(element -> draft.module(element.id()).layout.zIndex));
        var positions = new LinkedHashMap<String, HudGeometry.Bounds>();
        var panels = new ArrayList<PanelPolicy.Panel>();
        var snapshots = new java.util.LinkedHashSet<String>();
        Minecraft client = Minecraft.getInstance();
        if(gameplayOnly)ordered.removeIf(e->e instanceof dev.hudinfo.tooltip.TooltipPreview || e instanceof dev.hudinfo.menu.MenuPreview&&!e.visible(client));
        for (var element : ordered) registry.guard(element, "Studio geometry", () -> {
            if(!demo&&element instanceof CustomWidget)return;
            element.configure(draft, demo);
            boolean available = demo || studioAvailability(draft, element, client).equals("visible");
            // Provider Actual is an availability summary even when its runtime widget is disabled.
            var box = bounds(element, draft, width, height, demo || !available && !element.id().equals("external_providers"));
            positions.put(element.id(), box);
            // A menu/tooltip snapshot is a separate surface, not an obstruction in the world.
            if (!demo && !gameplayOnly && (element instanceof dev.hudinfo.menu.MenuPreview ||
                    element instanceof dev.hudinfo.tooltip.TooltipPreview)) {
                if (available) snapshots.add(element.id());
                return;
            }
            if (available) panels.add(new PanelPolicy.Panel(element.id(), box, element instanceof CustomWidget widget?widget.rule():presentation(draft, element).rule));
        });
        // Canvas reservations belong to the draft being drawn, not the saved gameplay profile.
        var reservations = new ArrayList<HudGeometry.Bounds>();
        if (nativeHud != null) for (var part : NATIVE_RESERVED) {
            HudGeometry.Bounds reserved;
            if (!demo && part==dev.hudinfo.vanilla.VanillaPart.EFFECTS) {
                reserved=dev.hudinfo.vanilla.PresentationVisibility.hidden(draft,part)?null:nativeHud.effectBounds(width);
            } else if (dev.hudinfo.vanilla.StatusOptions.supported(part)) {
                if (dev.hudinfo.vanilla.PresentationVisibility.hidden(draft, part)
                    || dev.hudinfo.vanilla.VanillaPreview.replacedByComposition(draft, part)) continue;
                reserved = dev.hudinfo.vanilla.VanillaPreview.bounds(nativeHud, part, draft, width, height, demo);
            } else reserved = nativeHud.reservedBounds(part, width, height);
            if (reserved != null) reservations.add(reserved);
        }
        var center = crosshairRegion(width, height)==null?null:CrosshairGeometry.exclusion(width,height,
            dev.hudinfo.config.PointerOptions.read(draft,dev.hudinfo.config.PointerOptions.CROSSHAIR));
        if (center != null) reservations.add(center);
        var plan = resolvePanels(panels, reservations, width, height, ordered, null, draft, List.of()).plan();
        if(!demo)plan=withWidgets(plan,draft,width,height,ordered,false,List.of(),positions);
        ordered.removeIf(element -> !positions.containsKey(element.id()));
        // A profile sample uses the same safe projection as Actual; config coordinates stay intact.
        if (!demo || presetSample) positions.putAll(plan.positions());
        snapshots.addAll(plan.visible());
        return new HudLayoutPlan(ordered, positions, plan.nativeRegions(),
            demo && !presetSample ? positions.keySet() : snapshots, plan.diagnostics());
    }

    private void draw(GuiGraphicsExtractor graphics, HudElement element, HudConfig config, boolean preview, HudGeometry.Bounds planned){draw(graphics,element,config,preview,planned,1);}
    private void draw(GuiGraphicsExtractor graphics, HudElement element, HudConfig config, boolean preview, HudGeometry.Bounds planned,double editorOpacity) {
        HudConfig.Module settings = config.module(element.id());
        ThemeStyle style = themes.resolve(config, settings);
        element.configure(config, preview);
        presentation(config, element);
        HudGeometry.Bounds bounds = planned == null ? bounds(element, config, graphics.guiWidth(), graphics.guiHeight(), preview) : planned;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate((float) bounds.x(), (float) bounds.y()).scale((float) bounds.scale());
            var client = Minecraft.getInstance();
            var painter = new HudPainter(graphics, (UI_FONT_MODULES.contains(element.id())?dev.hudinfo.theme.NativeTypography.font():Minecraft.getInstance().font), style, settings.layout.opacity*editorOpacity);
            boolean hasTargetSection = !preview && targetSection != null && sectionOwners.contains(element.id());
            if(hasTargetSection&&(element instanceof dev.hudinfo.entity.EntityInfo||element instanceof dev.hudinfo.block.BlockInfo||element instanceof dev.hudinfo.crop.CropInfo)){
                var base=element.measure(client,style,false);var extra=targetSection.size(client,style,false);double density=element instanceof dev.hudinfo.entity.EntityInfo entity?entity.presentationScale():element instanceof dev.hudinfo.block.BlockInfo block?block.presentationScale():1;
                graphics.pose().pushMatrix();try{graphics.pose().scale((float)density);int cardWidth=(int)Math.ceil(Math.max(base.width()/density,extra.width())),baseHeight=(int)Math.ceil(base.height()/density);painter.card(cardWidth,(int)Math.ceil(base.height()/density+extra.height()),false);graphics.fill(style.padding,Math.max(0,baseHeight-2),Math.max(style.padding,cardWidth-style.padding),Math.max(1,baseHeight-1),ThemeStyle.argb(style.border,painter.opacity()*.5));}finally{graphics.pose().popMatrix();}
                if(element instanceof dev.hudinfo.entity.EntityInfo entity)entity.renderContents(painter);else if(element instanceof dev.hudinfo.block.BlockInfo block)block.renderContents(painter,false);else ((dev.hudinfo.crop.CropInfo)element).renderContents(painter,false);
                graphics.pose().translate(0,(float)base.height()).scale((float)density);targetSection.drawContents(painter,client,false);
            } else {
                element.render(painter, preview);
                if (hasTargetSection) {
                    graphics.pose().translate(0, (float) element.measure(client, style, false).height());
                    targetSection.draw(painter, client, false);
                }
            }
        } finally { graphics.pose().popMatrix(); }
    }
}
