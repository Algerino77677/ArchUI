package dev.hudinfo.effect;

import dev.hudinfo.config.EffectOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffects;

/** Local-player lifecycle adapter. The value, ordering, timer and card layers are independently reusable. */
public final class EffectInfo implements HudElement {
    private IndicatorStyle indicatorStyle=IndicatorStyle.LEGACY;
    private int explicitColors;
    @Override public void configureIndicator(IndicatorStyle next,int colors){if(explicitColors!=colors){explicitColors=colors;invalidate();}configureIndicator(next);}
    @Override public void configureIndicator(IndicatorStyle next){if(!next.equals(indicatorStyle)){indicatorStyle=next;invalidate();}}
    private static final SystemToast.SystemToastId TOAST=new SystemToast.SystemToastId(3500);
    private final EffectReader reader=new EffectReader();
    private final EffectState state=new EffectState();
    // Actual uses the draft's sorting and filter without feeding pending edits
    // into the gameplay warning queue or changing the committed effect state.
    private final EffectState editorEffects=new EffectState();
    private EffectState measuredSource;
    private EffectOptions editorOptions;
    private WeakReference<LocalPlayer> editorPlayer=new WeakReference<>(null);
    private boolean editorHarmful;
    private int editorTick, settingsStamp;

    private EffectState display(Minecraft client) {
        if (!(client.gui.screen() instanceof dev.hudinfo.ui.StudioScreen) ||
            client.player==null || client.level==null || !client.player.isAlive()) return state;
        if (editorPlayer.get()!=client.player) {
            editorEffects.clear();
            editorOptions=null;
            editorPlayer=new WeakReference<>(client.player);
        }
        if (editorTick!=client.player.tickCount || editorHarmful!=harmfulOnly || !options.equals(editorOptions)) {
            editorTick=client.player.tickCount;
            editorHarmful=harmfulOnly;
            editorOptions=options;
            var current=reader.read(client);
            editorEffects.update(harmfulOnly?current.stream().filter(v->v.category()==EffectValue.Category.HARMFUL).toList():current,options);
        }
        return editorEffects;
    }
    public boolean hasDisplayEffects(Minecraft client) { return !display(client).ordered().isEmpty(); }
    private void clearEditor() {
        editorOptions=null;
        editorPlayer.clear();
        editorEffects.clear();
        measuredSource=null;
    }
    private final EffectWarnings warnings=new EffectWarnings();
    private WeakReference<ClientLevel> world=new WeakReference<>(null);
    private WeakReference<LocalPlayer> player=new WeakReference<>(null);
    private WeakReference<GuiGraphicsExtractor> rendered=new WeakReference<>(null);
    private EffectOptions options=EffectOptions.defaults();
    private Object settingsIdentity;private boolean harmfulOnly;
    private double layoutScale=1, measuredScale;
    private ThemeStyle measuredStyle;
    private long measuredRevision=-1;
    private int measuredWidth,measuredHeight,measuredPadding;
    private double measuredTextScale;
    private boolean measuredPreview;
    private Size size=new Size(1,1);
    private EffectGrid.Plan plan=new EffectGrid.Plan(List.of(),List.of(),0,1,1);
    private List<EffectCard.Prepared> cards=List.of();
    private List<FormattedCharSequence> headers=List.of();
    private List<EffectState.Entry> samples=List.of();
    private FormattedCharSequence overflow;
    private int headerHeight;
    private long notifications;
    private boolean replacementReady, lastVanillaSuppressed;
    public EffectState state() { return state; }
    public int metadataCount() { return reader.cachedCount(); }
    public int warningCount() { return warnings.trackedCount(); }
    public long notifications() { return notifications; }
    public boolean lastVanillaSuppressed() { return lastVanillaSuppressed; }
    public int hiddenCount() { return plan.hidden(); }
    @Override public String id() { return "effect_info"; }
    @Override public void configure(HudConfig.Module settings, boolean preview) {
        layoutScale=settings.layout.scale;
        int stamp=Minecraft.getInstance().gui.screen() instanceof dev.hudinfo.ui.StudioScreen?settings.settings.hashCode():0;
        if(settingsIdentity!=settings.settings || settingsStamp!=stamp) {
            settingsStamp=stamp;
            settingsIdentity=settings.settings;
            boolean harmful=dev.hudinfo.config.KnownStorageOptions.flag(settings.settings,"harmfulOnly",false);if(harmful!=harmfulOnly){harmfulOnly=harmful;invalidate();}
            var next=EffectOptions.read(settings.settings);
            if(!next.equals(options)) { options=next; invalidate(); }
        }
    }
    @Override public void tick(Minecraft client, HudConfig.Module settings) {
        configure(settings,false);
        if(client.level==null || client.player==null || !client.player.isAlive()) { clear(client); return; }
        if(world.get()!=client.level || player.get()!=client.player) {
            clear(client); world=new WeakReference<>(client.level); player=new WeakReference<>(client.player);
        }
        if (editorOptions!=null && !(client.gui.screen() instanceof dev.hudinfo.ui.StudioScreen)) clearEditor();
        if(client.isPaused()) return;
        state.update(reader.read(client).stream().filter(v->!harmfulOnly||v.category()==EffectValue.Category.HARMFUL).toList(),options);
        var notices=warnings.update(state.ordered(),options.expirationWarning(),options.warningThreshold(),client.gui.screen()==null && !client.gui.hud.isHidden(),client.level.tickRateManager().tickrate());
        if(!options.expirationWarning() || state.ordered().isEmpty()) SystemToast.forceHide(client.gui.toastManager(),TOAST);
        if(!notices.isEmpty()) {
            var entry=state.get(notices.getFirst());
            var message=Component.literal(entry.value().name());
            if(notices.size()>1) message.append(Component.translatable("hudinfo.effect.more",notices.size()-1));
            SystemToast.addOrUpdate(client.gui.toastManager(),TOAST,Component.translatable("hudinfo.effect.warning"),
                HudText.fit(dev.hudinfo.theme.NativeTypography.font(),message,Math.max(40,Math.min(220,client.getWindow().getGuiScaledWidth()-40))));
            notifications++;
        }
    }
    @Override public boolean visible(Minecraft client) {
        return client.gui.screen()==null && !dev.hudinfo.vanilla.PresentationVisibility.hidden(dev.hudinfo.HudInfoClient.instance().hudPreview().effective(dev.hudinfo.HudInfoClient.instance().configs()).config(),dev.hudinfo.vanilla.VanillaPart.EFFECTS) && visibleInInventory(client);
    }
    @Override public boolean visibleInStudio(Minecraft client) { return visibleInInventory(client); }
    @Override public boolean visibleInInventory(Minecraft client){return HudElement.super.visible(client) && options.showHud() && options.hasFields() && hasDisplayEffects(client);}
    @Override public Size measure(Minecraft client, ThemeStyle style, boolean preview) {
        int width=client.getWindow().getGuiScaledWidth(),height=client.getWindow().getGuiScaledHeight();
        var source=preview?state:display(client);
        if(measuredSource==source && measuredRevision==source.displayRevision() && measuredStyle==style && measuredPreview==preview
                && measuredWidth==width && measuredHeight==height && measuredScale==layoutScale
                && measuredPadding==style.padding && measuredTextScale==style.textScale) return size;
        List<EffectState.Entry> entries=preview ? samples() : source.ordered();
        if(entries.isEmpty()) { clearLayout(); return size; }
        headerHeight=(int)Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font())+3)*style.textScale);
        int maxWidth=Math.max(60,(int)(Math.min(420,width*.8)/Math.max(1,layoutScale))-style.padding*2);
        int maxHeight=Math.max(headerHeight,(int)(height*.50/Math.max(1,layoutScale))-style.padding*2-(preview?headerHeight:0));
        int nominal=options.mode()==EffectOptions.Mode.DETAILED?180:options.mode()==EffectOptions.Mode.COMPACT?(options.showNames()?140:96):64;
        int minCell=(int)Math.ceil(52*style.textScale);
        int columns=Math.max(1,Math.min(options.columns(),(maxWidth+options.spacing())/(minCell+options.spacing())));
        int cellWidth=Math.min((int)Math.ceil(nominal*style.textScale),(maxWidth-(columns-1)*options.spacing())/columns);
        var built=new ArrayList<EffectCard.Prepared>(); int cellHeight=1;
        for(int i=0;i<Math.min(options.maximumVisible(),entries.size());i++) {
            var card=EffectCard.prepare(entries.get(i).value(),options,dev.hudinfo.theme.NativeTypography.font(),style,cellWidth,indicatorStyle,Math.max(24,maxHeight),explicitColors);
            built.add(card); cellHeight=Math.max(cellHeight,card.height());
        }
        // The plan can further reduce column count if the requested count does not fit.
        var adapted=new EffectOptions(options.mode(),options.showHud(),options.showNames(),options.showLevels(),options.showTimers(),options.showIcons(),
            options.showDurationBars(),options.sorting(),options.groupByCategory(),options.direction(),columns,options.spacing(),options.maximumVisible(),
            options.warningThreshold(),options.expirationWarning(),options.hideVanillaIcons());
        plan=EffectGrid.plan(entries.stream().map(e->e.value().category()).toList(),adapted,cellWidth,cellHeight,maxWidth,maxHeight,headerHeight);
        cards=List.copyOf(built.subList(0,plan.cells().size()));
        var titles=new ArrayList<FormattedCharSequence>();
        for(var header:plan.headers()) titles.add(HudText.fit(dev.hudinfo.theme.NativeTypography.font(),Component.translatable("hudinfo.effect.category."+header.category().name().toLowerCase(java.util.Locale.ROOT)),(int)(maxWidth/style.textScale)).getVisualOrderText());
        headers=List.copyOf(titles);
        overflow=plan.hidden()>0 ? Component.translatable("hudinfo.effect.more",plan.hidden()).getVisualOrderText() : null;
        int contentWidth=plan.width();
        for(var title:headers) contentWidth=Math.max(contentWidth,(int)Math.ceil(dev.hudinfo.theme.NativeTypography.font().width(title)*style.textScale));
        if(overflow!=null) contentWidth=Math.max(contentWidth,(int)Math.ceil(dev.hudinfo.theme.NativeTypography.font().width(overflow)*style.textScale));
        size=new Size(contentWidth+style.padding*2,plan.height()+style.padding*2+(preview?headerHeight:0));
        measuredSource=source; measuredRevision=source.displayRevision(); measuredStyle=style; measuredPreview=preview; measuredWidth=width; measuredHeight=height;
        measuredScale=layoutScale; measuredPadding=style.padding; measuredTextScale=style.textScale;
        return size;
    }
    @Override public void render(HudPainter painter, boolean preview) {
        if(!preview&&Minecraft.getInstance().gui.screen()==null&&dev.hudinfo.vanilla.PresentationVisibility.hidden(dev.hudinfo.HudInfoClient.instance().hudPreview().effective(dev.hudinfo.HudInfoClient.instance().configs()).config(),dev.hudinfo.vanilla.VanillaPart.EFFECTS))return;
        measure(Minecraft.getInstance(),painter.style(),preview);
        if(!preview && (measuredSource==null || measuredSource.ordered().isEmpty())) return;
        painter.card((int)size.width(),(int)size.height(),false);
        int pad=painter.style().padding,top=pad+(preview?headerHeight:0);
        if(preview) painter.text(HudText.fit(painter.font(),Component.translatable("hudinfo.effect.preview"),(int)((size.width()-pad*2)/painter.style().textScale)),pad,pad,true);
        boolean identified=!cards.isEmpty();
        for(var cell:plan.cells()) {
            var card=cards.get(cell.index());
            card.draw(painter,pad+cell.x(),top+cell.y(),preview?samples.get(cell.index()):measuredSource.get(card.id()));
            identified &= card.identifiable(painter);
        }
        for(int i=0;i<plan.headers().size();i++) painter.text(headers.get(i),pad,top+plan.headers().get(i).y(),true);
        if(overflow!=null) painter.text(overflow,pad,top+plan.height()-headerHeight,false);
        if(!preview && plan.hidden()==0 && identified) { rendered=new WeakReference<>(painter.graphics()); replacementReady=true; }
    }
    private List<EffectState.Entry> samples() {
        var values=new ArrayList<EffectValue>();
        for(var effect:List.of(MobEffects.SPEED,MobEffects.POISON,MobEffects.GLOWING)) {
            boolean infinite=effect==MobEffects.GLOWING;
            values.add(new EffectValue(effect.getRegisteredName(),effect.value().getDisplayName().getString(),EffectValue.Category.valueOf(effect.value().getCategory().name()),
                effect==MobEffects.SPEED?2:1,infinite?null:1200,infinite,Hud.getMobEffectSprite(effect).toString()));
        }
        if(harmfulOnly)values.removeIf(v->v.category()!=EffectValue.Category.HARMFUL);var sampleState=new EffectState(); sampleState.update(values,options); samples=sampleState.ordered(); return samples;
    }
    public void beginFrame() { rendered.clear(); replacementReady=false; lastVanillaSuppressed=false; }
    /** Called by the next vanilla effect layer. A receipt is valid only for this exact extractor and is consumed once. */
    public boolean consumeVanillaReplacement(GuiGraphicsExtractor graphics, HudConfig config, boolean active) {
        if(dev.hudinfo.vanilla.PresentationVisibility.hidden(config,dev.hudinfo.vanilla.VanillaPart.EFFECTS)){beginFrame();lastVanillaSuppressed=true;return true;}
        var settings=config.module(id());
        boolean hide=!harmfulOnly && replacementReady && rendered.get()==graphics && active && config.enabled && settings.enabled
            && settingsIdentity==settings.settings && options.showHud() && options.hideVanillaIcons() && visible(Minecraft.getInstance());
        rendered.clear(); replacementReady=false; lastVanillaSuppressed=hide; return hide;
    }
    private void invalidate() { measuredRevision=-1; beginFrame(); }
    private void clearLayout() { cards=List.of(); headers=List.of(); samples=List.of(); overflow=null; plan=new EffectGrid.Plan(List.of(),List.of(),0,1,1); size=new Size(1,1); invalidate(); }
    private void clear(Minecraft client) { reader.clear(); state.clear(); clearEditor(); warnings.clear(); world.clear(); player.clear(); clearLayout(); SystemToast.forceHide(client.gui.toastManager(),TOAST); }
    @Override public void onWorldLeave() { clear(Minecraft.getInstance()); }
    @Override public void onDisable(Minecraft client) { clear(client); }
    @Override public void onResourcesReloaded() { reader.clear(); clearEditor(); clearLayout(); }
}
