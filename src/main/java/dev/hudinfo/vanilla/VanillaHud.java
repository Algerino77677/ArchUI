package dev.hudinfo.vanilla;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.hud.HudGeometry;
import java.util.EnumMap;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Original callbacks only during gameplay. No ItemStack, entity or graphics context is retained. */
public final class VanillaHud {
    private final ConfigStore configs;
    private final StatusHud status;
    private final NativePanels panels;
    private final EnumMap<VanillaPart,Cache> caches=new EnumMap<>(VanillaPart.class);
    private long revision=Long.MIN_VALUE, previewRevision;
    private PreviewSession.Runtime preview;
    private boolean registered;
    private boolean renderingEnabled;
    private boolean inWorld;
    private int positiveIcons, otherIcons;
    private HudGeometry.Bounds effectBounds;
    /** Native HUD places a beneficial row and a separate lower row (neutral or harmful).
     * Reserve both until this frame's replacement has actually been committed. */
    private void countEffectIcons(Minecraft mc) {
        int positive=0, other=0;
        for (var instance:mc.player.getActiveEffects()) if (instance.showIcon()) {
            if (instance.getEffect().value().isBeneficial()) positive++;
            else other++;
        }
        positiveIcons=positive;
        otherIcons=other;
    }
    public HudGeometry.Bounds effectBounds(int width) {
        if (positiveIcons==0 && otherIcons==0) return null;
        int x=Math.max(0,width-25*Math.max(positiveIcons,otherIcons));
        int y=1+(Minecraft.getInstance().isDemo()?15:0)+(positiveIcons==0?26:0);
        int h=positiveIcons>0 && otherIcons>0 ? 50 : 24;
        if (effectBounds==null || effectBounds.x()!=x || effectBounds.y()!=y ||
            effectBounds.width()!=width-x-1 || effectBounds.height()!=h)
            effectBounds=new HudGeometry.Bounds(x,y,width-x-1,h,1);
        return effectBounds;
    }
    private final java.util.List<BoundLayer> wrappers=new java.util.ArrayList<>();
    private int registrations;
    private Component name=Component.empty();
    private int nameWidth=1;
    private int levelWidth=6;
    private long measurements;
    private final EnumMap<VanillaPart,VanillaGeometry.NativeBox> nativeBoxes=new EnumMap<>(VanillaPart.class);
    private static final class Cache {
        VanillaOptions options=VanillaOptions.DEFAULT;
        dev.hudinfo.studio.ContextRule visibility=dev.hudinfo.studio.ContextRule.DEFAULT;
        VanillaGeometry.NativeBox source;
        HudGeometry.Bounds target;
        int width,height;
        boolean failed;
    }
    public VanillaHud(ConfigStore configs){this(configs,new dev.hudinfo.theme.ThemeManager());}
    public VanillaHud(ConfigStore configs,dev.hudinfo.theme.ThemeManager themes){this.configs=configs;status=new StatusHud(configs,themes);panels=new NativePanels(configs,themes);for(var p:VanillaPart.values())caches.put(p,new Cache());}
    public StatusHud status(){return status;}
    public NativePanels panels(){return panels;}
    public void previewRuntime(PreviewSession.Runtime preview) { this.preview = preview; status.previewRuntime(preview); panels.previewRuntime(preview); }
    public void register(){
        if(registered)return;registered=true;
        register(VanillaPart.EFFECTS,VanillaHudElements.MOB_EFFECTS);
        register(VanillaPart.ATTACK,VanillaHudElements.CROSSHAIR);
        register(VanillaPart.MOUNT_HEALTH,VanillaHudElements.MOUNT_HEALTH);
        register(VanillaPart.PLAYER_LIST,VanillaHudElements.PLAYER_LIST);
        register(VanillaPart.ACTION_BAR,VanillaHudElements.OVERLAY_MESSAGE);
        register(VanillaPart.TITLES,VanillaHudElements.TITLE_AND_SUBTITLE);
        register(VanillaPart.BOSS_BAR,VanillaHudElements.BOSS_BAR);
        register(VanillaPart.SCOREBOARD,VanillaHudElements.SCOREBOARD);
        register(VanillaPart.HOTBAR,VanillaHudElements.HOTBAR);
        register(VanillaPart.ITEM_NAME,VanillaHudElements.HELD_ITEM_TOOLTIP);
        register(VanillaPart.HEALTH,VanillaHudElements.HEALTH_BAR);
        register(VanillaPart.ARMOR,VanillaHudElements.ARMOR_BAR);
        register(VanillaPart.HUNGER,VanillaHudElements.FOOD_BAR);
        register(VanillaPart.AIR,VanillaHudElements.AIR_BAR);
        register(VanillaPart.EXPERIENCE,VanillaHudElements.INFO_BAR);
        register(VanillaPart.EXPERIENCE,VanillaHudElements.INFO_BAR_FOREGROUND);
        register(VanillaPart.LEVEL,VanillaHudElements.EXPERIENCE_LEVEL);
    }
    private void register(VanillaPart part,Identifier layer){
        // Fabric applies replacer functions on every extraction. Reuse our wrapper, then release its
        // ephemeral original callback (which may close over an entity/stack) immediately after use.
        var wrapper=new BoundLayer(part,layer.equals(VanillaHudElements.INFO_BAR_FOREGROUND));
        wrappers.add(wrapper);
panels.context().ownRegistration(true);
panels.tabs().ownRegistration(part.tab());
try{
    HudElementRegistry.replaceElement(layer,original->{
        // Fabric resolves the chain on each extraction. Studio can still show
        // an unsaved, re-enabled draft while the committed setting is off.
        if(!configs.current().enabled && !(Minecraft.getInstance().gui.screen() instanceof dev.hudinfo.ui.StudioScreen)){
            wrapper.original=null;
            return original;
        }
        wrapper.original=original;
        return wrapper;
    });
}finally{
    panels.tabs().ownRegistration(false);
    panels.context().ownRegistration(false);
}
registrations++;
    }
    private final class BoundLayer implements HudElement {
        private final VanillaPart part;private final boolean foreground;private HudElement original;
        BoundLayer(VanillaPart part,boolean foreground){this.part=part;this.foreground=foreground;}
        @Override public void extractRenderState(GuiGraphicsExtractor g,DeltaTracker delta){
            var callback=original;panels.context().begin(part,callback.getClass().getName().startsWith("net.minecraft."));try{if(part!=VanillaPart.ATTACK&&(part!=VanillaPart.EXPERIENCE||StatusHud.experience(Minecraft.getInstance()))&&hiddenAtRuntime(part)){airEffects(part,callback,g,delta);return;}if(part==VanillaPart.EFFECTS){callback.extractRenderState(g,delta);return;}if(StudioNativeProjection.capture(VanillaHud.this,part,callback,g,delta))return;if(part.contextual()){callback.extractRenderState(g,delta);return;}if(part.tab()){panels.tabs().nativeLayer(callback.getClass().getName().startsWith("net.minecraft."));try{callback.extractRenderState(g,delta);}finally{panels.tabs().nativeLayer(false);}return;}if(part.panel()&&!callback.getClass().getName().startsWith("net.minecraft.")){callback.extractRenderState(g,delta);return;}if(!configs.current().enabled)callback.extractRenderState(g,delta);else if(foreground&&status.configured(part)&&!(Minecraft.getInstance().gui.screen() instanceof dev.hudinfo.ui.HudEditorScreen editor&&editor.nativePreview()))callback.extractRenderState(g,delta);else extract(part,callback,g,delta);}finally{panels.context().end(part);original=null;}
        }
    }
    public int registrations(){return registrations;}
    public long measurements(){return measurements;}
    private long playerHudSamples;
    public long playerHudSamples() { return playerHudSamples; }
    public void resourcesReloaded(){positiveIcons=otherIcons=0;effectBounds=null;StudioNativeProjection.clear();status.clear();panels.clear();revision=Long.MIN_VALUE;name=Component.empty();nameWidth=1;levelWidth=6;nativeBoxes.clear();for(var c:caches.values()){c.source=null;c.failed=false;}for(var wrapper:wrappers)wrapper.original=null;}
    public void tick(Minecraft mc){
        // Also release an uninvoked callback if a later third-party wrapper skipped its original.
        for(var wrapper:wrappers)wrapper.original=null;
        if (!configs.current().enabled) {
            if (inWorld) resourcesReloaded();
            inWorld = false;
            return;
        }
        if(mc.player==null){status.tick(mc);panels.tick(mc);if(inWorld)resourcesReloaded();inWorld=false;return;}
        inWorld=true;
        playerHudSamples++;
        countEffectIcons(mc);
        var stack=mc.player.getMainHandItem();
        var value=Component.empty().append(stack.getHoverName()).withStyle(stack.getRarity().color());
        if(stack.has(DataComponents.CUSTOM_NAME))value.withStyle(ChatFormatting.ITALIC);
        if(!value.equals(name)){name=value;nameWidth=Math.max(1,mc.font.width(value));}
        levelWidth=Math.max(1,mc.font.width(Component.translatable("gui.experience.level",mc.player.experienceLevel)));
        // Status plans using the native origin depend on the current item label and level width.
        status.tick(mc);panels.tick(mc);
    }
    private void refresh(){
        var effective = preview == null ? null : preview.effective(configs);
        long token = effective == null ? 0 : effective.previewRevision();
        if (revision == configs.nativeHudRevision() && previewRevision == token) return;
        revision = configs.nativeHudRevision();
        previewRevision = token;
        var config = token == 0 ? configs.current() : effective.config();
        renderingEnabled=config.enabled;
        for(var p:VanillaPart.values()){
            var c=caches.get(p);
            c.options=VanillaOptions.read(config,p);
            c.visibility=PresentationVisibility.rule(config,p);
            c.source=null;
            c.failed=false;
        }
    }
    /** Only published settings with an up-to-date native HUD cache can share parsed rules.
     * A Studio draft, a preview or a frame before refresh uses the normal validation path. */
    Boolean cachedVisibility(HudConfig config, VanillaPart part) {
        if (previewRevision != 0 || revision != configs.nativeHudRevision() || config != configs.current()) return null;
        var c = caches.get(part);
        return PresentationVisibility.hidden(c.options, c.visibility);
    }

    private boolean hiddenAtRuntime(VanillaPart part){
        if (Minecraft.getInstance().gui.screen() instanceof dev.hudinfo.ui.StudioScreen screen && screen.projectsActualHud())
            return screen.projectionHidden(part);
        refresh();
        if(!renderingEnabled)return false;
        var c=caches.get(part);
        return PresentationVisibility.hidden(c.options,c.visibility);
    }
    public VanillaGeometry.NativeBox nativeBox(VanillaPart part,int w,int h){
        if(part.panel())return panels.nativeBox(part,w,h);
        var mc=Minecraft.getInstance();
        double x=0,y=0,bw=81,bh=9;
        boolean player=mc.getCameraEntity() instanceof net.minecraft.world.entity.player.Player;
        switch(part){
            case HOTBAR->{x=w/2-121;y=h-25;bw=242;bh=26;}
            case ITEM_NAME->{x=(w-nameWidth)/2-2;y=h-61+(mc.gameMode!=null&&!mc.gameMode.canHurtPlayer()?14:0);bw=nameWidth+4;bh=13;}
            case HEALTH->{int size=player?HudStatusBarHeightRegistry.getElementHeight(VanillaHudElements.HEALTH_BAR):10;x=w/2-91;y=h-(player?HudStatusBarHeightRegistry.getHeight(VanillaHudElements.HEALTH_BAR):39)-2;bh=size+3;}
            case ARMOR->{x=w/2-91;y=h-(player?HudStatusBarHeightRegistry.getHeight(VanillaHudElements.ARMOR_BAR):49);}
            case HUNGER->{x=w/2+10;y=h-(player?HudStatusBarHeightRegistry.getHeight(VanillaHudElements.FOOD_BAR):39)-1;bh=11;}
            case AIR->{x=w/2+10;y=h-(player?HudStatusBarHeightRegistry.getHeight(VanillaHudElements.AIR_BAR):49)-1;bh=11;}
            // Both contextual layers, locator arrows and the default-following XP label share this envelope.
            case EXPERIENCE->{x=(w-182)/2;y=h-37;bw=182;bh=17;}
            case EFFECTS->{x=w-26;y=2;bw=24;bh=24;}
            case LEVEL->{x=(w-levelWidth)/2-1;y=h-36;bw=levelWidth+2;bh=11;}
        }
        var previous=nativeBoxes.get(part);
        if(previous!=null&&previous.x()==x&&previous.y()==y&&previous.width()==bw&&previous.height()==bh)return previous;
        var box=new VanillaGeometry.NativeBox(x,y,bw,bh);nativeBoxes.put(part,box);measurements++;return box;
    }
    /** Conservative: a jumping mount or active locator keeps the XP label with its contextual group. */
    public boolean independentLevel(){var c=Minecraft.getInstance();return c.player!=null&&c.gameMode!=null&&c.gameMode.hasExperience()&&c.player.jumpableVehicle()==null&&!c.player.connection.getWaypointManager().hasWaypoints();}
    public HudGeometry.Bounds bounds(VanillaPart part,HudConfig config,int w,int h){return VanillaGeometry.resolve(VanillaOptions.read(config,part),nativeBox(part,w,h),w,h);}
    /** Conservative bounds used by the ambient HUD card; independent of native render caches. */
    public HudGeometry.Bounds reservedBounds(VanillaPart part, int width, int height) {
        if(hiddenAtRuntime(part))return null;
        if(part==VanillaPart.EFFECTS)return effectBounds(width);
        if(part==VanillaPart.TITLE||part==VanillaPart.SUBTITLE||part.tabChild())return null;
        if(part.panel()){if(!panels.present(part))return null;if(part==VanillaPart.PLAYER_LIST||panels.configured(part))return panels.liveBounds(part,width,height);}
        var cache = caches.get(part);
        if (part!=VanillaPart.HEALTH&&status.characterOwns(part)||part==VanillaPart.HUNGER&&status.nativeHungerHidden(Minecraft.getInstance())) return null;
        if (status.configured(part)) {
            var custom = status.liveBounds(part, width, height);
            if (custom != null) return custom;
            return VanillaGeometry.resolve(VanillaOptions.DEFAULT, nativeBox(part, width, height), width, height);
        }
        if (cache.options.enabled() && !cache.options.visible() && !cache.failed) return null;
        var options = cache.failed || !cache.options.enabled() ? VanillaOptions.DEFAULT : cache.options;
        return VanillaGeometry.resolve(options, nativeBox(part, width, height), width, height);
    }

    private static void airEffects(VanillaPart part,HudElement original,GuiGraphicsExtractor target,DeltaTracker delta) {
        if(part==VanillaPart.AIR)((StatusHudAccess)Minecraft.getInstance().gui.hud).hudinfo$airWithoutIcons(original,target,delta);
    }
    private void extract(VanillaPart part,HudElement original,GuiGraphicsExtractor g,DeltaTracker delta){
        if(part.panel()){if(Minecraft.getInstance().gui.screen() instanceof dev.hudinfo.ui.HudEditorScreen editor&&editor.nativePreview())return;if(part.message()){if(panels.messages().render(part,g,delta))return;}else if(panels.render(part,g))return;}
        if(Minecraft.getInstance().gui.screen() instanceof dev.hudinfo.ui.HudEditorScreen editor&&editor.nativePreview())return;
        if(status.characterOwns(part)){airEffects(part,original,g,delta);return;}
        if(part==VanillaPart.ARMOR&&status.groupAtArmor(g))return;
        if (part == VanillaPart.HUNGER && status.nativeHungerHidden(Minecraft.getInstance())) return;
        if(status.configured(part)){if(!status.render(part,g))original.extractRenderState(g,delta);else airEffects(part,original,g,delta);return;}
        if(part==VanillaPart.LEVEL&&status.alignLevel(original,g,delta))return;
        refresh();var c=caches.get(part);var o=c.options;
        if(part==VanillaPart.LEVEL&&(!o.enabled()||!independentLevel())){part=VanillaPart.EXPERIENCE;c=caches.get(part);o=c.options;}
        if(!configs.current().enabled||!o.enabled()||c.failed){original.extractRenderState(g,delta);return;}
        if(!o.visible())return;
        if(!o.positioned()&&o.scale()==1){original.extractRenderState(g,delta);return;}
        try{
            var source=nativeBox(part,g.guiWidth(),g.guiHeight());
            if(!source.equals(c.source)||g.guiWidth()!=c.width||g.guiHeight()!=c.height){
                c.source=source;c.width=g.guiWidth();c.height=g.guiHeight();c.target=VanillaGeometry.resolve(o,source,c.width,c.height);
            }
        }catch(RuntimeException|LinkageError ex){c.failed=true;HudInfoClient.LOG.error("Vanilla HUD adapter {} failed; using original",part,ex);original.extractRenderState(g,delta);return;}
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)c.target.x(),(float)c.target.y());g.pose().scale((float)c.target.scale());g.pose().translate((float)-c.source.x(),(float)-c.source.y());
            original.extractRenderState(g,delta);
        }finally{g.pose().popMatrix();}
    }
}
