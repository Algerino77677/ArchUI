package dev.hudinfo.entity;

import dev.hudinfo.config.EntityOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.studio.IndicatorPlan;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;

/** One contextual editor-compatible HUD element. All entity access happens on the client tick. */
public final class EntityInfo implements HudElement {
    private IndicatorStyle indicatorStyle=IndicatorStyle.LEGACY;
    private IndicatorPlan indicator;
    @Override public void configureIndicator(IndicatorStyle next){if(!next.equals(indicatorStyle)){indicatorStyle=next;measuredRevision=-1;}}
    private record Line(FormattedCharSequence text, boolean accent) {}
    private final TargetMemory<EntitySnapshot> memory = new TargetMemory<>();
    private WeakReference<ClientLevel> world = new WeakReference<>(null);
    private EntityOptions options = EntityOptions.defaults();
    private Object settingsIdentity;private int sectionsSignature;
    private dev.hudinfo.config.InformationSections sections=new dev.hudinfo.config.InformationSections(null);
    private EntitySnapshot candidate,comparison;private String comparisonDimension;private long comparisonEpoch,comparisonSeenMillis,comparisonAge,candidateSeenMillis;private boolean comparisonObserved,editorFrozen;
    public EntitySnapshot comparison(){return comparison;}
    public boolean canRemember(){return candidate!=null&&candidate.context().horse()&&world.get()==Minecraft.getInstance().level;}
    public boolean rememberComparison(){if(!canRemember())return false;comparison=candidate;comparisonSeenMillis=candidateSeenMillis;comparisonAge=Math.max(0,(System.nanoTime()/1_000_000L-comparisonSeenMillis)/1000);comparisonDimension=world.get().dimension().identifier().toString();comparisonObserved=false;revision++;measuredRevision=-1;return true;}
    public void clearComparison(){if(comparison==null)return;comparison=null;comparisonDimension=null;comparisonObserved=false;revision++;measuredRevision=-1;}
    private long revision;
    private int ticks;
    private long measuredRevision = -1;
    private boolean measuredPreview;
    private ThemeStyle measuredStyle;
    private int measuredWidth;
    private int measuredHeight;
    private int measuredPadding;
    private double measuredTextScale;
    private Size size = new Size(1, 1);
    private List<Line> lines = List.of();
    private int lineHeight,titleHeight;private double density=1,layoutScale=1,measuredGuiScale;private Size rawSize=new Size(1,1);public double presentationScale(){return density;}
    private boolean bar;
    private double healthFraction;
    private boolean dirty;
    private EntityPortrait portrait,measuredPortrait;private int portraitLine=-1,portraitSize;public EntityPortrait portrait(){return portrait;}
    public EntitySnapshot snapshot() { return memory.snapshot(); }
    public boolean stale() { return memory.stale(); }
    public long revision() { return revision; }
    @Override public String id() { return "entity_info"; }
    @Override public void configure(HudConfig.Module settings, boolean preview) {
        if(layoutScale!=settings.layout.scale){layoutScale=settings.layout.scale;measuredRevision=-1;}
        if (settingsIdentity != settings.settings || sectionsSignature!=dev.hudinfo.config.InformationSections.fingerprint(settings.settings)) {
            settingsIdentity = settings.settings;sectionsSignature=dev.hudinfo.config.InformationSections.fingerprint(settings.settings);measuredRevision=-1;revision++;sections=new dev.hudinfo.config.InformationSections(settings.settings);
            EntityOptions next = EntityOptions.read(settings.settings);
            // Configuration changes presentation; only observation owns target acquisition/loss.
            // In particular F8 can reconfigure before the first Studio tick updates editorFrozen.
            if (!next.equals(options)) { options = next; dirty = true; }
        }
    }
    private dev.hudinfo.module.InformationField observedHealth;

    public dev.hudinfo.module.InformationField observedHealth(long epoch) {
        return observedHealth == null || observedHealth.worldEpoch() != epoch ? null : observedHealth;
    }

    @Override public void tick(Minecraft client, HudConfig.Module settings) {
        observe(client, settings, -1, 0);
    }

    @Override public void observe(Minecraft client, HudConfig.Module settings, long epoch, long observedTick) {
        configure(settings, false);
        ticks++;
        if(client.level==null||client.player==null){onWorldLeave();return;}
        if(world.get()!=client.level){clearComparison();candidate=null;clear();world=new WeakReference<>(client.level);}
        boolean nextFrozen=dev.hudinfo.ui.ConfigScreen.retainsTarget(client.gui.screen());if(editorFrozen!=nextFrozen){editorFrozen=nextFrozen;revision++;measuredRevision=-1;}if(editorFrozen){if(comparison!=null){long age=Math.max(0,(System.nanoTime()/1_000_000L-comparisonSeenMillis)/1000);if(age!=comparisonAge){comparisonAge=age;revision++;measuredRevision=-1;}}return;}
        if (client.gui.screen() != null || client.gui.hud.isHidden()
                || !options.showWhileTargeting()) { clear(); return; }
        if (world.get() != client.level) { clear(); world = new WeakReference<>(client.level); }
        LivingEntity target = EntityTargetReader.target(client, options);
        long now = System.nanoTime() / 1_000_000L;
        if(comparison!=null){long age=Math.max(0,(now-comparisonSeenMillis)/1000);if(age!=comparisonAge){comparisonAge=age;revision++;measuredRevision=-1;}}
        if (target != null) {
            EntitySnapshot previous = memory.snapshot();
            boolean changed = previous == null || previous.entityId() != target.getId() || !previous.uuid().equals(target.getUUID());
            if (changed || dirty || (options.showEntityHead() && ticks % 4 == 0)) {
                var nextPortrait = options.showEntityHead() ? EntityPortrait.read(target) : null;
                if (!java.util.Objects.equals(portrait, nextPortrait)) {
                    portrait = nextPortrait;
                    revision++;
                    measuredRevision = -1;
                }
            }
            EntitySnapshot next = EntityTargetReader.read(client, target, previous, changed || dirty || ticks % 4 == 0, options.extendedAttributes());
            dirty = false;
            candidate=next.context().horse()?next:null;if(candidate!=null)candidateSeenMillis=now;boolean seen=comparison!=null&&comparison.uuid().equals(next.uuid());if(seen){comparison=next;comparisonEpoch=epoch;comparisonSeenMillis=now;comparisonAge=0;}if(comparisonObserved!=seen){comparisonObserved=seen;revision++;measuredRevision=-1;}
            var hp = next.metrics().health();
            if (changed || observedHealth == null || observedHealth.worldEpoch() != epoch
                    || !java.util.Objects.equals(observedHealth.value(), hp == null ? null : hp.toString())) {
                observedHealth = new dev.hudinfo.module.InformationField("entity.health",
                    new dev.hudinfo.module.InformationField.Subject(client.level.dimension().identifier(), "entity", next.uuid().toString()),
                    epoch, -1, observedTick, "hp", hp == null ? dev.hudinfo.module.InformationField.Source.UNKNOWN
                        : dev.hudinfo.module.InformationField.Source.CLIENT_OBSERVATION,
                    hp == null ? dev.hudinfo.module.InformationField.Availability.UNAVAILABLE
                        : dev.hudinfo.module.InformationField.Availability.AVAILABLE, hp == null ? null : hp.toString());
            }
            if (memory.accept(next, now)) { revision++; measuredRevision = -1; }
        } else {
            candidate=null;if(comparisonObserved){comparisonObserved=false;revision++;measuredRevision=-1;}
            observedHealth = null;
            var previous = memory.snapshot();
            var oldEntity = previous == null ? null : client.level.getEntity(previous.entityId());
            // Hide delay is for losing the target, not for acquiring another native hit.
            if (client.hitResult != null && client.hitResult.getType() != HitResult.Type.MISS
                    || previous != null && (!(oldEntity instanceof LivingEntity old)
                    || !old.getUUID().equals(previous.uuid()) || !EntityTargetReader.valid(client, old, options))) clear();
            else if (memory.miss(now, options.delayMillis())) {
                revision++;
                measuredRevision = -1;
                if (memory.snapshot() == null) {
                    portrait = null;
                    clearLayout();
                }
            }
        }
    }
    private boolean hasContent() {
        return options.showName() || (options.showEntityHead() && portrait != null) || options.showHealthBar() || options.showNumericHp() || options.showArmor()
            || options.showDistance() || options.showTargetEffects() || options.extendedAttributes() && memory.snapshot() != null && memory.snapshot().attributes().hasValues()
            || options.mode() == EntityOptions.Mode.DETAILED && (options.showEntityType() || options.showToughness()
                || options.showDistance() || options.showAbsorption());
    }
    @Override public boolean visible(Minecraft client) {
        if (client.gui.screen() != null || !visibleInStudio(client)) return false;
    // Picking is refreshed between ticks. Never label a new hit with the previous snapshot.
    if (client.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit) {
        var target = hit.getEntity();
        return target.level() == client.level && !target.isRemoved()
            && memory.snapshot().entityId() == target.getId() && memory.snapshot().uuid().equals(target.getUUID());
    }
    return options.delayMillis() > 0 && (client.hitResult == null
        || client.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.MISS);
    }
    @Override public boolean visibleInStudio(Minecraft client) {
        return HudElement.super.visible(client) && options.showWhileTargeting()
            && memory.snapshot() != null && hasContent();
    }
    @Override public Size measure(Minecraft client, ThemeStyle style, boolean preview) {
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        if (measuredRevision == revision && measuredPreview == preview && measuredStyle == style && measuredWidth == width
                && measuredHeight == height && measuredGuiScale==client.getWindow().getGuiScale()
                && measuredPadding == style.padding && measuredTextScale == style.textScale) return size;
        EntitySnapshot snapshot = preview ? contextSample() : memory.snapshot();
        if (snapshot == null) { clearLayout(); return size; }
        lineHeight = (int) Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font()) + 2) * style.textScale);
        // Leave a narrow native-safe column beside the crosshair on compact viewports.
        // Core values wrap; native protection and panel priorities remain unchanged.
        double columnWidth = options.mode()==EntityOptions.Mode.COMPACT?180:200;
        int textWidth = Math.max(24, (int) ((Math.min(230, columnWidth) - style.padding * 2) / style.textScale));
        var built = new ArrayList<Line>();
        measuredPortrait=options.showEntityHead()?(preview?EntityPortrait.demo(sections.demo(false)):portrait):null;portraitSize=Math.max(12,Math.min(18,lineHeight+3));titleHeight=Math.max(lineHeight,portraitSize+2);portraitLine=-1;
        var values = snapshot.metrics();
        if (!preview && (memory.stale()||editorFrozen)) add(built, Component.translatable("hudinfo.entity.last_target"), true, client, textWidth, true);
        int firstValue = built.size();
        if (options.showName() || (preview && measuredPortrait == null && !hasContent())) {
            portraitLine = firstValue;
            add(built, snapshot.name().copy(), true, client,
                    Math.max(16, textWidth - (measuredPortrait == null ? 0 : (int)Math.ceil((portraitSize + 4) / style.textScale))), true);
        }
        boolean detailed = options.mode()==EntityOptions.Mode.DETAILED||options.mode()==EntityOptions.Mode.COMPARISON_AWARE&&comparison!=null;
        boolean contextual=snapshot.context().horse()&&sections.flag("horseInfo")||snapshot.context().bee()&&sections.flag("beeInfo");
        boolean health=!contextual||sections.flag("sectionHealth");
        if (detailed && options.showEntityType() && snapshot.typeAddsInformation(options.showName() || preview && !hasContent())) add(built, Component.translatable("hudinfo.entity.type", snapshot.type()), false, client, textWidth, true);
        if (health && options.showNumericHp() && !indicatorStyle.active()) {
            Component hp = options.mode()==EntityOptions.Mode.COMPACT&&values.hasHealthRatio()?Component.translatable("hudinfo.entity.hp_compact",number(values.health()),number(values.maximumHealth())):values.hasHealthRatio()
                ? Component.translatable("hudinfo.entity.hp", number(values.health()), number(values.maximumHealth()), values.percentage())
                : Component.translatable("hudinfo.entity.hp_unknown", number(values.health()), number(values.maximumHealth()));
            if(options.mode()==EntityOptions.Mode.COMPACT&&options.showDistance())hp=hp.copy().append("  ·  ").append(Component.translatable("hudinfo.entity.distance_short",EntityMetrics.number(values.distance())));
            if(!indicatorStyle.textColor().equals("AUTO"))hp=hp.copy().withColor(Integer.parseInt(indicatorStyle.textColor(),16));
            add(built, hp, false, client, textWidth, false);
        }
        boolean armor=detailed&&options.showArmor()&&useful(values.armor()),tough=detailed&&options.showToughness()&&useful(values.toughness());
        if(armor){var row=Component.translatable("hudinfo.entity.armor_short",number(values.armor()));if(tough)row.append(" · ").append(Component.translatable("hudinfo.entity.toughness",number(values.toughness())));add(built,row,false,client,textWidth,false);}else if(tough)add(built,Component.translatable("hudinfo.entity.toughness",number(values.toughness())),false,client,textWidth,false);
        if(detailed&&options.showAbsorption()&&useful(values.absorption()))add(built,Component.translatable("hudinfo.entity.absorption",number(values.absorption())),false,client,textWidth,false);
        if(options.showDistance()&&!(options.mode()==EntityOptions.Mode.COMPACT&&options.showNumericHp()&&!indicatorStyle.active()))add(built,Component.translatable(detailed?"hudinfo.entity.distance":"hudinfo.entity.distance_short",EntityMetrics.number(values.distance())),false,client,textWidth,false);
        indicator=health&&indicatorStyle.active()&&(options.showHealthBar()||options.showNumericHp())?IndicatorPlan.prepare(indicatorStyle,dev.hudinfo.theme.NativeTypography.font(),
            Component.translatable("hudinfo.entity.hp_unknown",number(values.health()),number(values.maximumHealth())),(int)(textWidth*style.textScale),Math.max(24,height/3),false,values.hasHealthRatio()):null;
        bar = health && options.showHealthBar() && values.hasHealthRatio() && !indicatorStyle.active();
        healthFraction = values.hasHealthRatio()?values.fraction():Double.NaN;
        if (health && !indicatorStyle.active() && options.showHealthBar() && !values.hasHealthRatio() && !options.showNumericHp())
            add(built, Component.translatable("hudinfo.entity.health_unavailable"), false, client, textWidth, false);
        if(contextual){for(var row:snapshot.context().rows(sections,detailed))add(built,row,false,client,textWidth,false);if(snapshot.context().horse()){var saved=(EntitySnapshot)null;if(saved!=null&&(!saved.uuid().equals(snapshot.uuid())||preview)){add(built,Component.translatable("hudinfo.context.comparison",saved.name(),preview?Component.translatable("hudinfo.context.demo"):Component.translatable("hudinfo.context.last_known_age",comparisonAge)),true,client,textWidth,false);comparisonRow(built,client,textWidth,"health",saved.metrics().health(),snapshot.metrics().health());comparisonRow(built,client,textWidth,"max_hp",saved.metrics().maximumHealth(),snapshot.metrics().maximumHealth());comparisonRow(built,client,textWidth,"speed",saved.context().speed(),snapshot.context().speed());comparisonRow(built,client,textWidth,"jump",saved.context().jump(),snapshot.context().jump());comparisonRow(built,client,textWidth,"armor",saved.metrics().armor(),snapshot.metrics().armor());}}}
        if(detailed)appendOptional(built, snapshot, client, style, textWidth, height);
        if (measuredPortrait != null && portraitLine < 0) {
            // The portrait and name have separate switches. Never push a full-width value into the margin.
            portraitLine = firstValue;
            if (firstValue == built.size() || Math.ceil(dev.hudinfo.theme.NativeTypography.font()
                    .width(built.get(firstValue).text()) * style.textScale) + portraitSize + 4 > textWidth * style.textScale)
                built.add(firstValue, new Line(Component.empty().getVisualOrderText(), false));
        }
        lines = List.copyOf(built);
        int contentWidth = bar ? Math.min(options.mode()==EntityOptions.Mode.COMPACT?96:120, (int) (textWidth * style.textScale)) : 1;
        for(int i=0;i<lines.size();i++)contentWidth=Math.max(contentWidth,(int)Math.ceil(dev.hudinfo.theme.NativeTypography.font().width(lines.get(i).text())*style.textScale)+(i==portraitLine&&measuredPortrait!=null?portraitSize+4:0));
        if(indicator!=null)contentWidth=Math.max(contentWidth,indicator.width);
        size = new Size(contentWidth + style.padding * 2, style.padding * 2 + lines.size() * lineHeight+(measuredPortrait!=null&&portraitLine>=0?titleHeight-lineHeight:0) + (bar ? 7 : 0)+(indicator==null?0:indicator.height));
        rawSize=size;density=dev.hudinfo.hud.HudGeometry.contextScale(client.getWindow().getGuiScale(),layoutScale,width,height,size.width(),size.height(),options.mode()==EntityOptions.Mode.COMPACT,1);size=new Size(Math.ceil(size.width()*density),Math.ceil(size.height()*density));measuredGuiScale=client.getWindow().getGuiScale();
        measuredRevision = revision; measuredPreview = preview; measuredStyle = style; measuredWidth = width;
        measuredHeight = height;
        measuredPadding = style.padding; measuredTextScale = style.textScale;
        return size;
    }
    private void appendOptional(List<Line> built, EntitySnapshot snapshot, Minecraft client, ThemeStyle style, int textWidth, int height) {
        var optional = new ArrayList<Component>(5);
        if (options.showTargetEffects() && snapshot.effects() == TargetEffectAvailability.UNAVAILABLE)
            optional.add(Component.translatable("hudinfo.entity.effects_unavailable"));
        if (options.extendedAttributes()) {
            var values = snapshot.attributes();
            if(!snapshot.context().horse()||!sections.flag("horseInfo"))attributeLine(optional, client, textWidth, "movement_speed", values.movementSpeed());
            attributeLine(optional, client, textWidth, "attack_damage", values.attackDamage());
            attributeLine(optional, client, textWidth, "attack_speed", values.attackSpeed());
            attributeLine(optional, client, textWidth, "knockback_resistance", values.knockbackResistance());
        }
        if (optional.isEmpty()) return;
        // Preserve all core rows; optional rows use the remaining height with one overflow count.
        int budget = Math.max(1, (int) ((Math.min(180, height * .65) - style.padding * 2 - (bar ? 7 : 0)) / lineHeight) - built.size());
        int drawable = (int) optional.stream().filter(java.util.Objects::nonNull).count();
        int shown = drawable == optional.size() && drawable <= budget ? drawable : Math.min(drawable, Math.max(0, budget - 1));
        int added = 0;
        for (Component row : optional) if (row != null && added < shown) { add(built, row, false, client, textWidth, true); added++; }
        if (shown < optional.size()) add(built, Component.translatable("hudinfo.entity.more", optional.size() - shown), false, client, textWidth, true);
    }
    private EntitySnapshot contextSample(){String id=sections.demo(false);if(EntityPortrait.demo(id)!=null)return new EntitySnapshot(-21,new java.util.UUID(0,21),Component.translatable("entity.minecraft."+id.toLowerCase(java.util.Locale.ROOT)),Component.translatable("entity.minecraft."+id.toLowerCase(java.util.Locale.ROOT)),new EntityMetrics(14.,20.,2.,0.,0.,2.),EntityAttributes.EMPTY,TargetEffectAvailability.UNAVAILABLE);var context=EntityContext.demo(id);return new EntitySnapshot(-21,new java.util.UUID(0,21),Component.translatable("hudinfo.context.demo"),Component.translatable(id.equals("BEE")?"entity.minecraft.bee":"entity.minecraft.horse"),new EntityMetrics(id.equals("BEE")?8.:23.,id.equals("BEE")?10.:30.,2.,null,null,2.),EntityAttributes.EMPTY,TargetEffectAvailability.UNAVAILABLE,context);}
    private EntitySnapshot comparisonFor(boolean preview){return preview?sections.demo(false).equals("COMPARISON")?comparisonSample():null:comparison;}
    private EntitySnapshot comparisonSample(){return new EntitySnapshot(-22,new java.util.UUID(0,22),Component.literal("A"),Component.translatable("entity.minecraft.horse"),new EntityMetrics(20.,25.,1.,null,null,2.),EntityAttributes.EMPTY,TargetEffectAvailability.UNAVAILABLE,new EntityContext("horse",null,true,true,null,.2,.8,null,null,null));}
    private static void comparisonRow(List<Line> built,Minecraft client,int width,String key,Double a,Double b){Component left=a==null?Component.translatable("hudinfo.entity.unavailable"):Component.literal(EntityAttributes.number(a)),right=b==null?Component.translatable("hudinfo.entity.unavailable"):Component.literal(EntityAttributes.number(b));var row=Component.translatable("hudinfo.context.compare_value",Component.translatable("hudinfo.context."+key+"_label"),left,right);if(a!=null&&b!=null){double delta=b-a;row.append(Component.literal(" · "+(delta>0?"+":"")+EntityAttributes.number(delta)).withStyle(delta>0?net.minecraft.ChatFormatting.GREEN:delta<0?net.minecraft.ChatFormatting.RED:net.minecraft.ChatFormatting.GRAY));}add(built,row,false,client,width,false);}
    private static void attributeLine(List<Component> rows, Minecraft client, int width, String key, Double value) {
        if (!useful(value)) return;
        var suffix = Component.literal(": " + EntityAttributes.number(value));
        if (dev.hudinfo.theme.NativeTypography.font().width(suffix) + dev.hudinfo.theme.NativeTypography.font().width("…") > width) { rows.add(null); return; }
        var label = HudText.fit(dev.hudinfo.theme.NativeTypography.font(), Component.translatable("attribute.name." + key), Math.max(0, width - dev.hudinfo.theme.NativeTypography.font().width(suffix)));
        rows.add(label.copy().append(suffix));
    }
    public static boolean useful(Double value){return value!=null&&value>0;}
    private static Component number(Double value) { return value == null ? Component.translatable("hudinfo.entity.unavailable") : Component.literal(EntityMetrics.number(value)); }
    private static void add(List<Line> lines, Component text, boolean accent, Minecraft client, int width, boolean truncate) {
        if (truncate) lines.add(new Line(HudText.fit(dev.hudinfo.theme.NativeTypography.font(), text, width).getVisualOrderText(), accent));
        else for (var part : dev.hudinfo.theme.NativeTypography.font().split(text, width)) lines.add(new Line(part, accent));
    }
    @Override public void render(HudPainter painter, boolean preview) {
        measure(Minecraft.getInstance(), painter.style(), preview);
        if (lines.isEmpty() && !bar && indicator==null) return;
        painter.graphics().pose().pushMatrix();try{painter.graphics().pose().scale((float)density);painter.card((int)rawSize.width(),(int)rawSize.height(),false);}finally{painter.graphics().pose().popMatrix();}
        renderContents(painter);
    }

    /** Composes the already measured entity information into a card shared with Interaction Info. */
    public void renderContents(HudPainter painter) {painter.graphics().pose().pushMatrix();try{painter.graphics().pose().scale((float)density);renderRawContents(painter);}finally{painter.graphics().pose().popMatrix();}}
    private void renderRawContents(HudPainter painter) {
        int pad = painter.style().padding;
        int y = pad;
        for(int i=0;i<lines.size();i++){var line=lines.get(i);boolean head=i==portraitLine&&measuredPortrait!=null;if(head)measuredPortrait.draw(painter.graphics(),pad,y+(titleHeight-portraitSize)/2,portraitSize,dev.hudinfo.theme.ThemeStyle.argb("FFFFFF",painter.opacity()));painter.text(line.text(),pad+(head?portraitSize+4:0),y+(head?(int)((titleHeight-dev.hudinfo.theme.NativeTypography.lineHeight(painter.font())*painter.style().textScale)/2):0),line.accent());y+=head?titleHeight:lineHeight;}
        if(indicator!=null)indicator.draw(painter,pad,y,healthFraction,healthFraction<=.25?2:healthFraction<=.5?1:0,null);
        if (bar) painter.progress(pad, y + 2, (int) rawSize.width() - pad * 2, healthFraction,
            healthFraction <= .25 ? indicatorStyle.critical() : healthFraction <= .5 ? indicatorStyle.warning() : indicatorStyle.color());
    }
    private void clearLayout() {density=1;rawSize=new Size(1,1); measuredPortrait=null;portraitLine=-1;lines = List.of(); bar = false; indicator=null; size = new Size(1, 1); measuredRevision = -1; }
    private void clear() { portrait=null;observedHealth = null; if (memory.clear()) revision++; clearLayout(); }
    @Override public void onWorldLeave() { clear();clearComparison();candidate=null;world.clear();ReceivedEntityAttributes.clear(); }
    @Override public void onDisable(Minecraft client) { clear();clearComparison();candidate=null;world.clear(); }
    @Override public void onResourcesReloaded() { clear(); dirty = true; revision++; }
}
