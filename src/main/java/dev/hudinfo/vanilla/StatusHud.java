package dev.hudinfo.vanilla;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.food.FoodMath;
import dev.hudinfo.hud.HudGeometry;
import dev.hudinfo.studio.*;
import dev.hudinfo.theme.*;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Six tick-prepared replacements inside existing native layers. Rendering commits all or uses original. */
public final class StatusHud {
    private final ConfigStore configs;private final ThemeManager themes;
    private final EnumMap<VanillaPart,Prepared> samples=new EnumMap<>(VanillaPart.class);
    private HudConfig sampleOwner;
    private int sampleTick=-1,sampleWidth,sampleHeight;
    private long sampleResources=-1;
    private final EnumMap<VanillaPart,Prepared> plans=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,StatusOptions> options=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart, FillTransition> transitions = new EnumMap<>(VanillaPart.class);
    private final EnumSet<VanillaPart> failed=EnumSet.noneOf(VanillaPart.class);
    private long revision=-1,resources=-1,builds,previewRevision;
    private PreviewSession.Runtime preview;
    private HudConfig sampledConfig;
    void previewRuntime(PreviewSession.Runtime preview) { this.preview = preview; }
    private UUID playerId;private int width,height;private boolean xpRendered;
    private record Prepared(StatusValue value,StatusOptions options,IndicatorPlan main,IndicatorPlan extra,ThemeStyle theme,HudGeometry.Bounds bounds,int width,int height,VitalPlan rows,VitalPlan absorptionRows,CharacterPanel character,int absorptionSeverity){}
    private static final int FILL_TRANSITION_TICKS = 3;
    private record FillTransition(double from, double to, int startTick) {
        double value(double tick) {
            double progress = Math.clamp((tick - startTick) / FILL_TRANSITION_TICKS, 0, 1);
            return from + (to - from) * progress;
        }
    }
    public StatusHud(ConfigStore configs,ThemeManager themes){this.configs=configs;this.themes=themes;}
    /** Explicit draft-geometry invalidation; runtime plans and fill transitions retain their own lifecycle. */
    public void editorGeometryChanged(){samples.clear();sampleOwner=null;editorActual.clear();editorOwner=null;}
    public long builds(){return builds;}public int cachedPlans(){return plans.size();}
    public void clear(){beginFrame();relocations.clear();avatarFailed=false;editorActual.clear();editorOwner=null;samples.clear();sampleOwner=null;sampledConfig=null;neighborBoxes.clear();followHealthOrigin=false;plans.clear();transitions.clear();options.clear();failed.clear();playerId=null;revision=-1;resources=-1;xpRendered=false;}
    private static final VanillaPart[] HEALTH_NEIGHBORS={VanillaPart.HEALTH,VanillaPart.ARMOR,
        VanillaPart.AIR,VanillaPart.HUNGER,VanillaPart.ITEM_NAME,VanillaPart.LEVEL};
    private final EnumMap<VanillaPart,VanillaGeometry.NativeBox> neighborBoxes=new EnumMap<>(VanillaPart.class);
    private boolean followHealthOrigin;
    private boolean appleSkinForecast;
    private CharacterPanel characterRendered;
    private final EnumMap<VanillaPart,HudGeometry.Bounds> painted = new EnumMap<>(VanillaPart.class);
    private static final VanillaPart[] PARTS = VanillaPart.values();
    private record Relocation(Prepared source, int w, int h, java.util.List<HudGeometry.Bounds> obstacles, Prepared target) {}
    private final EnumMap<VanillaPart,Relocation> relocations = new EnumMap<>(VanillaPart.class);
    private final java.util.ArrayList<HudGeometry.Bounds> scratch = new java.util.ArrayList<>();
    private java.util.List<HudGeometry.Bounds> transientRegions;
    private boolean groupFailed,avatarFailed;
    public void beginFrame(){characterRendered=null;painted.clear();transientRegions=null;groupFailed=false;xpRendered=false;}
    public boolean characterOwns(VanillaPart part){return characterRendered!=null&&characterRendered.owns(part);}
    public boolean characterOwnsHunger(){return characterOwns(VanillaPart.HUNGER);}
    // Vanilla 26.3 extracts armor before hearts. A successful transaction owns later rows this frame.
    boolean groupAtArmor(GuiGraphicsExtractor target) {
        var health=plans.get(VanillaPart.HEALTH);
        if(health==null||health.character==null||!health.character.owns(VanillaPart.ARMOR)
            ||PresentationVisibility.hidden(sampledConfig,VanillaPart.HEALTH))return false;
        boolean rendered=render(VanillaPart.HEALTH,target);
        groupFailed=!rendered;
        return characterOwns(VanillaPart.ARMOR);
    }
    public boolean appleSkinForecast() { return appleSkinForecast; }
    public boolean configured(VanillaPart p) {
        return StatusOptions.supported(p) && options.containsKey(p) && options.get(p).custom()
            && configs.current().enabled && !(p == VanillaPart.HUNGER && appleSkinForecast);
    }
    public boolean nativeHungerHidden(Minecraft client) {
        var hunger = options.get(VanillaPart.HUNGER);
        return configs.current().enabled && appleSkinForecast && hunger != null && hunger.custom()
            && hunger.visibility() == StatusOptions.Visibility.BELOW_WARNING && client.player != null
            && hunger.severity(client.player.getFoodData().getFoodLevel()/20.0)==0;
    }
    public static boolean experience(Minecraft c){return ((StatusHudAccess)c.gui.hud).hudinfo$contextualBar().getClass()==ExperienceBar.class;}
    public void tick(Minecraft c){
        boolean provider=dev.hudinfo.food.FoodInfo.appleSkinForecastEnabled();
        if(provider!=appleSkinForecast)plans.remove(VanillaPart.HEALTH);
        appleSkinForecast=provider;
        if(c.player==null||c.level==null){if(playerId!=null)clear();return;}
        int w=c.getWindow().getGuiScaledWidth(),h=c.getWindow().getGuiScaledHeight();
        var effective = preview == null ? null : preview.effective(configs);
        long token = effective == null ? 0 : effective.previewRevision();
        sampledConfig = token == 0 ? configs.current() : effective.config();
        if(previewRevision!=token||revision!=configs.nativeStatusRevision()||resources!=themes.resourceRevision()||!c.player.getUUID().equals(playerId)||w!=width||h!=height){
            plans.clear();transitions.clear();failed.clear();options.clear();previewRevision=token;revision=configs.nativeStatusRevision();resources=themes.resourceRevision();playerId=c.player.getUUID();width=w;height=h;
            for(var p:VanillaPart.values())if(StatusOptions.supported(p))options.put(p,StatusOptions.read(sampledConfig,p));
            followHealthOrigin=StatusOptions.followsHealth(sampledConfig) && !VanillaOptions.read(sampledConfig,VanillaPart.HEALTH).positioned();
            neighborBoxes.clear();
        }
        if(!configs.current().enabled)return;
        if(followHealthOrigin && configured(VanillaPart.HEALTH) && HudInfoClient.instance()!=null){
            // A game mode, item name or neighboring native row may change while HP stays constant.
            var hud=HudInfoClient.instance().vanillaHud();
            boolean changed=false;
            for (var part:HEALTH_NEIGHBORS) {
                var box=hud.nativeBox(part,w,h);
                if(!box.equals(neighborBoxes.put(part,box)))changed=true;
            }
            if(changed)plans.remove(VanillaPart.HEALTH);
        }
        for(var p:PARTS) if(configured(p)&&!failed.contains(p)){
            try { sampleCurrent(c,p,plans.get(p)); }
            catch(RuntimeException|LinkageError ex){fail(p,ex);}
        }
    }
    private Prepared sampleCurrent(Minecraft client, VanillaPart part, Prepared old) {
        var value=read(client,part,options.get(part));
        if(old!=null && old.value.equals(value)
                && (old.character==null || old.character.current(client,sampledConfig))) return old;
        var next=prepare(client,sampledConfig,part,value,width,height,false);
        updateTransition(client,part,old,next);
        plans.put(part,next);
        builds++;
        return next;
    }
    private void updateTransition(Minecraft c, VanillaPart part, Prepared old, Prepared next) {
        double to = next.value.fraction();
        boolean animate = old != null && part != VanillaPart.LEVEL && next.options.style().bar()
            && next.theme.borderWidth > 0 && c.options.screenEffectScale().get() > 0
            && old.value.valid() && next.value.valid() && old.value.natural() && next.value.natural()
            && old.value.maximum() == next.value.maximum() && to > 0
            && old.value.fraction() > 0
            && next.options.severity(part,to) == 0 && next.options.severity(part,old.value.fraction()) == 0
            && !(part == VanillaPart.EXPERIENCE && to < old.value.fraction());
        if (!animate) {
            transitions.remove(part);
            return;
        }
        if (old.value.fraction() == to) return;
        var active = transitions.get(part);
        int tick = c.player.tickCount;
        double from = active == null ? old.value.fraction() : active.value(tick);
        transitions.put(part, new FillTransition(from, to, tick));
    }

    static StatusValue read(Minecraft c,VanillaPart part,StatusOptions o){
        var p=c.player;double value=0,max=0,abs=0,tough=0;boolean natural=true,valid=true;String icon="";
        switch(part){
            case HEALTH->{value=p.getHealth();max=p.getMaxHealth();abs=p.getAbsorptionAmount();String type=p.hasEffect(MobEffects.POISON)?"poisoned_":p.hasEffect(MobEffects.WITHER)?"withered_":p.isFullyFrozen()?"frozen_":"";icon="hud/heart/"+type+(c.level.getLevelData().isHardcore()?"hardcore_":"")+"full";valid=StatusValue.finite(value,max)&&Double.isFinite(abs)&&abs>=0;}
            case ARMOR->{value=p.getAttributeValue(Attributes.ARMOR);max=o.armorScale();tough=p.getAttributeValue(Attributes.ARMOR_TOUGHNESS);natural=value>0;icon="hud/armor_full";valid=StatusValue.finite(value,max)&&Double.isFinite(tough)&&tough>=0;}
            case HUNGER->{value=p.getFoodData().getFoodLevel();max=20;icon=p.hasEffect(MobEffects.HUNGER)?"hud/food_full_hunger":"hud/food_full";valid=StatusValue.finite(value,max)&&value<=20;}
            case AIR->{value=p.getAirSupply();max=p.getMaxAirSupply();natural=p.isEyeInFluid(FluidTags.WATER)||value<max;icon="hud/air";valid=Double.isFinite(value)&&max>0;}
            case EXPERIENCE->{value=p.experienceProgress;max=1;natural=p.getXpNeededForNextLevel()>0;icon="hud/experience_bar_progress";valid=StatusValue.finite(value,max)&&value<=1;}
            case LEVEL->{value=p.experienceLevel;max=Double.NaN;natural=value>0;icon="hud/experience_bar_progress";valid=Double.isFinite(value)&&value>=0;}
            default->valid=false;
        }return new StatusValue(value,max,abs,tough,natural,icon,valid);
    }
    private static String number(double value){return FoodMath.number(value);}
    private static Component label(VanillaPart p,StatusValue v,StatusOptions o){
        if(p==VanillaPart.LEVEL)return Component.translatable("hudinfo.status.level",number(v.value()));
        if(p==VanillaPart.ARMOR){var text=Component.translatable("hudinfo.status.armor",number(v.value()));if(o.toughness())text.append("\n").append(Component.translatable("hudinfo.status.toughness",number(v.toughness())));return text;}
        if(p==VanillaPart.EXPERIENCE)return Component.translatable("hudinfo.status.xp",Math.round(v.value()*100));
        var text=Component.translatable("hudinfo.status.value",Component.translatable(p.key()),number(v.value()),number(v.maximum()),Math.round(Math.clamp(v.value()/v.maximum(),0,1)*100));
        if(p==VanillaPart.HUNGER&&o.saturationUnavailable())text.append("\n").append(Component.translatable("hudinfo.status.saturation_unknown"));return text;
    }
    private Prepared prepare(Minecraft c,HudConfig config,VanillaPart p,StatusValue value,int w,int h,boolean demo){
        var o=StatusOptions.read(config,p);var s=o.style();var theme=themes.resolve(config,new HudConfig.Module());
        if(demo&&p==VanillaPart.HEALTH&&VitalOptions.read(config,p).mode()!=VitalOptions.Mode.STANDARD)
            value=new StatusValue(140,160,41,0,true,"hud/heart/full",true);
        var nativeOptions=VanillaOptions.read(config,p);
        int limitWidth=Math.max(24,Math.min(w-16,Math.max(s.width()+2*s.padding(),128))),limitHeight=Math.max(24,h-16);
        var display=label(p,value,o);
        var requested=VitalOptions.read(config,p);
        if((requested.mode()==VitalOptions.Mode.BAR||requested.mode()==VitalOptions.Mode.NUMERIC)&&(p==VanillaPart.HEALTH||p==VanillaPart.ARMOR)){
            String number=number(value.value());
            if(p==VanillaPart.HEALTH)number=switch(requested.format()){
                case CURRENT->number;
                case CURRENT_MAX->number+" / "+number(value.maximum());
                case PERCENT->number(value.value()/value.maximum()*100)+"%";
            };
            display=p==VanillaPart.ARMOR&&requested.mode()==VitalOptions.Mode.BAR?label(p,value,o):Component.literal(number);
        }
        var main=IndicatorPlan.prepare(requested.mode()==VitalOptions.Mode.BAR?s.withMode(IndicatorStyle.Mode.HORIZONTAL):requested.mode()==VitalOptions.Mode.NUMERIC?s.withMode(IndicatorStyle.Mode.NUMERIC):s,c.font,display,limitWidth,limitHeight,true,p!=VanillaPart.LEVEL);
        var vital=VitalOptions.read(config,p);
        boolean rowMode=(p==VanillaPart.HEALTH||p==VanillaPart.ARMOR)
            && vital.mode()!=VitalOptions.Mode.STANDARD && vital.mode()!=VitalOptions.Mode.BAR && vital.mode()!=VitalOptions.Mode.NUMERIC;
        VitalPlan rows=rowMode?VitalPlan.prepare(vital,value.value(),p==VanillaPart.ARMOR?Double.NaN:value.maximum(),value.icon(),o.severity(p,value.fraction())>0
                ?o.severity(p,value.fraction())==2?s.critical():s.warning():s.color()):null;
        var absorptionMode=VitalOptions.en(VitalOptions.section(config,p),"absorptionMode",VitalOptions.AbsorptionMode.FOLLOW);
        VitalPlan absorptionRows=p==VanillaPart.HEALTH&&value.absorption()>0
            &&(absorptionMode==VitalOptions.AbsorptionMode.ROWS||rowMode&&absorptionMode==VitalOptions.AbsorptionMode.FOLLOW)
            ?VitalPlan.prepare(rowMode?vital:vital.withMode(VitalOptions.Mode.FULL_ROWS),value.absorption(),Double.NaN,"hud/heart/absorbing_full",
                absorptionSeverity(config,value.absorption())==2?s.critical():absorptionSeverity(config,value.absorption())==1?s.warning():vitalColor(config,p,"absorptionColor","FFD166")):null;
        IndicatorPlan extra=null;
        if(p==VanillaPart.HEALTH&&value.absorption()>0){
            // The shared native callback includes absorption. Never lose it when HP text is hidden.
            var t=StatusOptions.child(StatusOptions.section(config,p),"theme");t=t==null?new com.google.gson.JsonObject():t.deepCopy();t.addProperty("mode","NUMERIC");t.addProperty("showText",true);t.addProperty("color",vitalColor(config,p,"absorptionColor","FFD166"));
            var absStyle=IndicatorStyle.read(config.indicatorTheme,t,config.indicatorLayout,StatusOptions.child(StatusOptions.section(config,p),"layout"));
            extra=IndicatorPlan.prepare(absStyle,c.font,Component.translatable("hudinfo.status.absorption",number(value.absorption())),limitWidth,limitHeight,false,false);
        }
        var character=p==VanillaPart.HEALTH&&CharacterPanel.selected(config)?CharacterPanel.prepare(c,config,value,demo,theme):null;
        int bw=Math.max(main.width,extra==null?0:extra.width),bh=main.height+(extra==null?0:extra.height+s.gap());
        if(rows!=null) {
            bw=rows.options().vertical()==VitalOptions.Align.CENTER?rows.width()+4+c.font.width(rows.label()):Math.max(rows.width(),c.font.width(rows.label()));
            bh=rows.height();
            if(absorptionRows!=null) {
                bw=Math.max(bw,absorptionRows.options().vertical()==VitalOptions.Align.CENTER?absorptionRows.width()+4+c.font.width(absorptionRows.label()):Math.max(absorptionRows.width(),c.font.width(absorptionRows.label())));
                bh+=absorptionRows.height()+s.gap();
            }else if(extra!=null)bh+=extra.height+s.gap();
        }else if(absorptionRows!=null){bw=Math.max(bw,absorptionRows.width()+c.font.width(absorptionRows.label())+4);bh=main.height+absorptionRows.height()+s.gap();}
        if(character!=null){bw=character.width();bh=character.height();}
        var source=defaultBox(p,bw,bh,w,h);
        var hp=demo&&p==VanillaPart.ARMOR?sample(config,VanillaPart.HEALTH,w,h):plans.get(VanillaPart.HEALTH);
        if(p==VanillaPart.ARMOR&&!nativeOptions.positioned()&&hp!=null&&configured(VanillaPart.HEALTH)){
            double y=hp.bounds.y()+hp.bounds.height()+6;
            source=y+bh<h-32?new VanillaGeometry.NativeBox(12,Math.max(112,y),bw,bh)
                :new VanillaGeometry.NativeBox(w-bw-12,12,bw,bh);
        }
        var bounds=VanillaGeometry.resolve(nativeOptions,new VanillaGeometry.NativeBox(source.x(),source.y(),bw,bh),w,h);
        if(p==VanillaPart.LEVEL&&!nativeOptions.positioned()){
            var xp=demo&&StatusOptions.read(config,VanillaPart.EXPERIENCE).custom()?prepare(c,config,VanillaPart.EXPERIENCE,StatusValue.demo(VanillaPart.EXPERIENCE),w,h,true):plans.get(VanillaPart.EXPERIENCE);
            if(xp!=null&&xp.options.custom())bounds=new HudGeometry.Bounds(Math.clamp(xp.bounds.x()+(xp.bounds.width()-bw*bounds.scale())/2,0,Math.max(0,w-bw*bounds.scale())),Math.max(0,xp.bounds.y()-bh*bounds.scale()-2),bw*bounds.scale(),bh*bounds.scale(),bounds.scale());
        }
        boolean followHealth=p==VanillaPart.HEALTH && !nativeOptions.positioned() && StatusOptions.followsHealth(config);
        if (p==VanillaPart.HEALTH && (followHealth || demo && character != null) && HudInfoClient.instance()!=null) {
            var nativeHud=HudInfoClient.instance().vanillaHud();
            if (followHealth) {
                // Align the edge toward the centre and the bottom of the hearts. A larger widget
                // grows left and up. Do not persist a temporary collision adjustment as a manual move.
                var hearts=nativeHud.nativeBox(VanillaPart.HEALTH,w,h);
                double x=Math.clamp(hearts.x()+hearts.width()-bounds.width(),0,Math.max(0,w-bounds.width()));
                double y=Math.clamp(hearts.y()+hearts.height()-bounds.height(),0,Math.max(0,h-bounds.height()));
                bounds=new HudGeometry.Bounds(x,y,bounds.width(),bounds.height(),bounds.scale());
            }
            // Keep the same bounded collision policy in the editor and game.

            var reserved = new java.util.ArrayList<HudGeometry.Bounds>();
            for (var part : java.util.List.of(VanillaPart.HOTBAR, VanillaPart.ARMOR, VanillaPart.AIR,
                    VanillaPart.EXPERIENCE, VanillaPart.LEVEL, VanillaPart.ITEM_NAME, VanillaPart.HUNGER)) {
                var placement = VanillaOptions.read(config, part);
                if (PresentationVisibility.hidden(config, part)||VanillaPreview.replacedByComposition(config,part)
                    || placement.enabled() && !placement.visible() || StatusOptions.read(config, part).custom()) continue;
                if (!followHealth && part==VanillaPart.HUNGER) continue;
                if (!demo && part==VanillaPart.ITEM_NAME)
                    reserved.add(VanillaGeometry.resolve(placement.enabled()?placement:VanillaOptions.DEFAULT,
                        nativeHud.nativeBox(part,w,h),w,h));
                else reserved.add(VanillaPreview.bounds(nativeHud,part,config,w,h,demo));
            }
            if (dev.hudinfo.hud.HudLayoutPlan.touchesNative(bounds, reserved)) {
                var projected = dev.hudinfo.hud.HudLayoutPlan.nearestClear(bounds, reserved, w, h);
                if (projected != null) bounds = projected;
            }
        }
        return new Prepared(value,o,main,extra,theme,bounds,bw,bh,rows,absorptionRows,character,absorptionSeverity(config,value.absorption()));
    }
    static int absorptionSeverity(HudConfig config,double value){
        var data=VitalOptions.section(config,VanillaPart.HEALTH);
        double critical=VitalOptions.number(data,"absorptionCritical",0,0,1024),warning=VitalOptions.number(data,"absorptionWarning",0,0,1024);
        return value>0&&value<=critical?2:value>0&&value<=warning?1:0;
    }
    private static String vitalColor(HudConfig config,VanillaPart part,String key,String fallback) {
        var data=VitalOptions.section(config,part);
        try { var value=data.get(key).getAsString();return value.matches("[0-9A-Fa-f]{6}")?value:fallback; }
        catch(RuntimeException ex) { return fallback; }
    }
    private static VanillaGeometry.NativeBox defaultBox(VanillaPart p,int bw,int bh,int w,int h){
        double x=12,y=12;switch(p){case ARMOR->y=112;case HUNGER->x=w-bw-12;case AIR->{x=w-bw-12;y=112;}case EXPERIENCE->{x=(w-bw)/2.;y=h-bh-60;}case LEVEL->{x=(w-bw)/2.;y=h-bh-98;}default->{}}
        return new VanillaGeometry.NativeBox(x,y,bw,bh);
    }
    private boolean allowed(VanillaPart p,Prepared plan,Minecraft c){
        if(c.player==null||c.level==null||c.getCameraEntity()!=c.player||!c.player.getUUID().equals(playerId)||!plan.value.valid())return false;
        if((p==VanillaPart.EXPERIENCE||p==VanillaPart.LEVEL)&&!experience(c))return false;
        if(!plan.value.natural()&&plan.options.visibility()!=StatusOptions.Visibility.ALWAYS)return false;
        if(plan.options.visibility()==StatusOptions.Visibility.BELOW_WARNING&&plan.options.severity(p,plan.value.fraction())==0)return false;
        var s=plan.options.style();if(plan.character==null&&plan.rows==null&&!s.bar()&&!s.showText())return false;
        boolean textAlpha=(ThemeStyle.argb("FFFFFF",plan.options.opacity()*plan.theme.textOpacity)>>>24)>0;
        if((plan.extra!=null||plan.character!=null)&&!textAlpha)return false;
        boolean text=s.showText()&&textAlpha;
        boolean fillAlpha=(ThemeStyle.argb("FFFFFF",plan.options.opacity()*plan.theme.indicatorOpacity*s.fillOpacity())>>>24)>0;
        boolean background=(ThemeStyle.argb("FFFFFF",plan.options.opacity()*s.backgroundOpacity())>>>24)>0;
        boolean outline=plan.options.severity(p,plan.value.fraction())>0&&(ThemeStyle.argb("FFFFFF",plan.options.opacity())>>>24)>0;
        boolean bar=s.bar()&&(background||fillAlpha&&(plan.value.fraction()>0||s.border()==IndicatorStyle.Border.SOLID&&s.mode()!=IndicatorStyle.Mode.CIRCULAR)||outline);
        return (text||bar||plan.rows!=null||plan.character!=null)&&plan.bounds.width()<=width&&plan.bounds.height()<=height
            &&plan.bounds.scale()>=(plan.rows!=null?.05:.5);
    }
    /** A transient chat line is an obstacle independently of toast and character settings.
     * Keep authored positions intact. Later layers see the bounds committed by earlier ones. */
    private Prepared avoidNotifications(VanillaPart owner, Prepared plan, Minecraft client) {
        if (client.gui.screen() != null) return plan;
        if (transientRegions == null) {
            var fixed = dev.hudinfo.notification.NativeNotifications.gameplayReservations(width);
            var chat = dev.hudinfo.chat.ChatPresentation.reservedBounds();
            if (chat == null) transientRegions = fixed;
            else if (fixed.isEmpty()) transientRegions = java.util.List.of(chat);
            else {
                var all = new java.util.ArrayList<>(fixed);
                all.add(chat);
                transientRegions = all;
            }
        }
        if (transientRegions.isEmpty() || !dev.hudinfo.hud.HudLayoutPlan.touchesNative(plan.bounds, transientRegions)) return plan;
        var obstacles = scratch;
        obstacles.clear();
        for (var region : transientRegions) obstacles.add(region);
        var hud = HudInfoClient.instance().vanillaHud();
        for (var part : PARTS) {
            if (part == owner || plan.character != null && plan.character.owns(part)) continue;
            var region = hud.reservedBounds(part, width, height);
            if (region != null) obstacles.add(region);
        }
        if (client.options.getCameraType().isFirstPerson())
            obstacles.add(dev.hudinfo.hud.CrosshairGeometry.exclusion(width,height,HudInfoClient.instance().pointer(dev.hudinfo.config.PointerOptions.CROSSHAIR)));
        var last = relocations.get(owner);
        if (last != null && last.source == plan && last.w == width && last.h == height
                && obstacles.equals(last.obstacles)) return last.target;
        var box = dev.hudinfo.hud.HudLayoutPlan.nearestClear(plan.bounds, obstacles, width, height);
        // Critical status remains visible when the viewport is too full for a safe move.
        var target = box == null ? plan : new Prepared(plan.value,plan.options,plan.main,plan.extra,plan.theme,box,
                plan.width,plan.height,plan.rows,plan.absorptionRows,plan.character,plan.absorptionSeverity);
        relocations.put(owner, new Relocation(plan, width, height, java.util.List.copyOf(obstacles), target));
        return target;
    }
    public boolean render(VanillaPart p,GuiGraphicsExtractor target){
        if(p==VanillaPart.EXPERIENCE)xpRendered=false;
        if(p==VanillaPart.HEALTH&&groupFailed)return false;
        var plan=plans.get(p);var c=Minecraft.getInstance();if(!configured(p)||failed.contains(p)||plan==null||width!=target.guiWidth()||height!=target.guiHeight())return false;
        try{
            // An XP packet may be handled between the client tick and this extraction.
            // Rebuild only the changed element, before testing its threshold or starting a transition.
            if ((p==VanillaPart.EXPERIENCE || p==VanillaPart.LEVEL) && c.player!=null
                    && c.level!=null && c.player.getUUID().equals(playerId)
                    && plan.value.value()!=(p==VanillaPart.EXPERIENCE?(double)c.player.experienceProgress:c.player.experienceLevel))
                plan=sampleCurrent(c,p,plan);
            if(!allowed(p,plan,c))return false;
            plan=avoidNotifications(p,plan,c);
            var screen=c.gui.screen();var survival=dev.hudinfo.inventory.studio.SurvivalPresentation.get(screen);var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(screen);var covered=survival!=null&&survival.active()?survival.plan().bounds():container==null?null:container.compositionBounds();
            if(covered!=null&&plan.bounds.x()<covered.x()+covered.width()&&plan.bounds.x()+plan.bounds.width()>covered.x()&&plan.bounds.y()<covered.y()+covered.height()&&plan.bounds.y()+plan.bounds.height()>covered.y())return true;
            var area=new ScreenRectangle((int)plan.bounds.x(),(int)plan.bounds.y(),(int)Math.ceil(plan.bounds.width()),(int)Math.ceil(plan.bounds.height())).transformMaxBounds(target.pose());
            if(area.left()<0||area.top()<0||area.right()>target.guiWidth()||area.bottom()>target.guiHeight())return false;
            var clip=target.scissorStack.peek();if(clip!=null&&!clip.encompasses(area))return false;
            var state=new GuiRenderState();var staged=new GuiGraphicsExtractor(c,state,0,0);staged.pose().set(target.pose());if(clip!=null)staged.scissorStack.push(clip);
            try{draw(staged,p,plan,false);}finally{if(clip!=null)staged.scissorStack.pop();}
            ((StatusRenderTransaction)target.guiRenderState).hudinfo$append(state);
            painted.put(p,plan.bounds);
            if(p==VanillaPart.EXPERIENCE)xpRendered=true;
            if(p==VanillaPart.HEALTH) {
                characterRendered=plan.character;
                if(model(plan))avatar(target,plan);
            }
            return true;
        }catch(RuntimeException|LinkageError ex){fail(p,ex);return false;}
    }
    private void fail(VanillaPart part,Throwable ex){if(failed.add(part))HudInfoClient.LOG.error("Custom {} failed; original HUD remains active",part,ex);}
    private boolean model(Prepared p) {
        return p.character!=null&&p.character.portrait()&&p.character.livePortrait()&&!avatarFailed
            &&p.options.opacity()>0&&Minecraft.getInstance().player!=null;
    }
    private void avatar(GuiGraphicsExtractor target,Prepared plan){
        target.pose().pushMatrix();
        try {
            target.pose().translate((float)plan.bounds.x(),(float)plan.bounds.y()).scale((float)plan.bounds.scale());
            plan.character.liveAvatar(target);
        }catch(RuntimeException|LinkageError ex){
            avatarFailed=true;
            HudInfoClient.LOG.warn("Player model unavailable, using the skin portrait",ex);
        }finally{target.pose().popMatrix();}
    }
    private void draw(GuiGraphicsExtractor g,VanillaPart p,Prepared plan,boolean demo){
        var o=plan.options;var value=plan.value;int severity=o.severity(p,value.fraction());
        var painter=new HudPainter(g,Minecraft.getInstance().font,plan.theme,o.opacity());
        g.pose().pushMatrix();try{
            g.pose().translate((float)plan.bounds.x(),(float)plan.bounds.y()).scale((float)plan.bounds.scale());
            if (plan.character==null && plan.theme.borderWidth > 0) painter.panel(plan.width, plan.height);
            String icon = value.icon();
            if (p == VanillaPart.HEALTH && o.damageBlink() && !demo
                    && Minecraft.getInstance().options.screenEffectScale().get() > 0
                    && ((StatusHudAccess)Minecraft.getInstance().gui.hud).hudinfo$healthBlink()) {
                icon += "_blinking";
            }
            var id=Identifier.withDefaultNamespace(icon);boolean xp=p==VanillaPart.EXPERIENCE||p==VanillaPart.LEVEL;
            double fill = p == VanillaPart.LEVEL ? Double.NaN : value.fraction();
            var transition = demo ? null : transitions.get(p);
            if (transition != null && severity == 0) {
                var client = Minecraft.getInstance();
                double strength = client.options.screenEffectScale().get();
                if (strength > 0) {
                    double tick = client.player.tickCount + client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                    if (tick < transition.startTick + FILL_TRANSITION_TICKS) {
                        fill += (transition.value(tick) - fill) * strength;
                    } else {
                        transitions.remove(p);
                    }
                }
            }
            double forecast = Double.NaN;
            if (p == VanillaPart.HUNGER && o.style().bar()) {
                if (demo) forecast = .8;
                else if (HudInfoClient.instance() != null) {
                    int expected = HudInfoClient.instance().foodMeter().forecast(Minecraft.getInstance(), sampledConfig);
                    if (expected > value.value()) forecast = expected / 20.0;
                }
            }
            if(plan.character!=null)plan.character.draw(painter,value,demo,model(plan),severity);
            else if(plan.rows!=null) {
                plan.rows.draw(painter,0,0,icon);
                
            } else plan.main.draw(painter,0,0,fill,forecast,severity,(paint,x,y)->paint.sprite(id,x,y+(xp?5:0),16,xp?5:16));
            if(plan.character==null&&plan.absorptionRows!=null)plan.absorptionRows.draw(painter,0,(plan.rows==null?plan.main.height:plan.rows.height())+sGap(o));
            else if(plan.character==null&&plan.extra!=null)plan.extra.draw(painter,0,(plan.rows==null?plan.main.height:plan.rows.height())+o.style().gap(),Double.NaN,plan.absorptionSeverity,null);
            if(severity>0)g.outline(0,0,plan.width,plan.height,ThemeStyle.argb(severity==2?o.style().critical():o.style().warning(),o.opacity()));
        }finally{g.pose().popMatrix();}
    }
    private static int sGap(StatusOptions options) { return options.style().gap(); }
    public boolean alignLevel(HudElement original,GuiGraphicsExtractor g,DeltaTracker delta){
        if(PresentationVisibility.hidden(sampledConfig==null?configs.current():sampledConfig,VanillaPart.EXPERIENCE)||!configured(VanillaPart.EXPERIENCE)||!xpRendered||!experience(Minecraft.getInstance())||configured(VanillaPart.LEVEL))return false;
        var level=VanillaOptions.read(sampledConfig == null ? configs.current() : sampledConfig,VanillaPart.LEVEL);if(level.enabled()&&(!level.visible()||level.positioned()))return false;
        var xp=plans.get(VanillaPart.EXPERIENCE);if(xp==null)return false;
        g.pose().pushMatrix();try{g.pose().translate((float)(xp.bounds.x()+xp.bounds.width()/2-g.guiWidth()/2.),(float)(xp.bounds.y()-11-(g.guiHeight()-35)));original.extractRenderState(g,delta);}finally{g.pose().popMatrix();}return true;
    }
    public String characterChild(HudConfig config,double x,double y,int w,int h,boolean demo) {
        var plan=prepare(Minecraft.getInstance(),config,VanillaPart.HEALTH,demo?StatusValue.demo(VanillaPart.HEALTH):read(Minecraft.getInstance(),VanillaPart.HEALTH,StatusOptions.read(config,VanillaPart.HEALTH)),w,h,demo);
        if(plan.character==null)return null;
        return plan.character.childAt((x-plan.bounds.x())/plan.bounds.scale(),(y-plan.bounds.y())/plan.bounds.scale());
    }
    private Prepared sample(HudConfig config,VanillaPart part,int w,int h){
        var client=Minecraft.getInstance();int tick=client.player==null?(int)(System.nanoTime()/50_000_000L):client.player.tickCount;
        if(sampleOwner!=config||sampleTick!=tick||sampleWidth!=w||sampleHeight!=h||sampleResources!=themes.resourceRevision()){
            samples.clear();sampleOwner=config;sampleTick=tick;sampleWidth=w;sampleHeight=h;sampleResources=themes.resourceRevision();
        }
        return samples.computeIfAbsent(part,p->prepare(client,config,p,StatusValue.demo(p),w,h,true));
    }
    public HudGeometry.Bounds previewBounds(HudConfig c,VanillaPart p,int w,int h){return sample(c,p,w,h).bounds;}
    // Editor-only projection uses received player values and the existing renderer, never demo values.
    private final EnumMap<VanillaPart,Prepared> editorActual = new EnumMap<>(VanillaPart.class);
    private HudConfig editorOwner; private int editorTick=-1,editorWidth,editorHeight; private long editorResources=-1;
    private Prepared editorActual(HudConfig config,VanillaPart part,int w,int h){
        var client=Minecraft.getInstance();if(client.player==null||client.level==null||!StatusOptions.supported(part))return null;
        if(editorOwner!=config||editorTick!=client.player.tickCount||editorWidth!=w||editorHeight!=h||editorResources!=themes.resourceRevision()){
            editorActual.clear();editorOwner=config;editorTick=client.player.tickCount;editorWidth=w;editorHeight=h;editorResources=themes.resourceRevision();
        }
        return editorActual.computeIfAbsent(part,p->{var value=read(client,p,StatusOptions.read(config,p));return value.valid()?prepare(client,config,p,value,w,h,false):null;});
    }
    public HudGeometry.Bounds editorActualBounds(HudConfig config,VanillaPart part,int w,int h){var p=editorActual(config,part,w,h);return p==null?null:p.bounds;}
    public void editorActualPreview(GuiGraphicsExtractor g,HudConfig config,VanillaPart part,boolean focused){
        var client=Minecraft.getInstance();if(client.player==null||!config.enabled)return;
        if(!focused&&(client.player.isCreative()||client.player.isSpectator())&&part!=VanillaPart.LEVEL&&part!=VanillaPart.EXPERIENCE)return;
        var p=editorActual(config,part,g.guiWidth(),g.guiHeight());if(p!=null&&allowed(part,p,client)){draw(g,part,p,false);if(model(p))avatar(g,p);}
    }
    public void preview(GuiGraphicsExtractor g,HudConfig c,VanillaPart p){var plan=sample(c,p,g.guiWidth(),g.guiHeight());draw(g,p,plan,true);if(model(plan))avatar(g,plan);}
    public HudGeometry.Bounds liveBounds(VanillaPart p) {
        return liveBounds(p, width, height);
    }

    public HudGeometry.Bounds liveBounds(VanillaPart p, int w, int h) {
        var plan = plans.get(p);
        if (failed.contains(p) || plan == null || width != w || height != h) return null;
        try {
            var bounds = painted.getOrDefault(p,plan.bounds);
            return allowed(p, plan, Minecraft.getInstance()) && bounds.x() >= 0 && bounds.y() >= 0
                && bounds.x() + Math.ceil(bounds.width()) <= w && bounds.y() + Math.ceil(bounds.height()) <= h
                ? bounds : null;
        } catch (RuntimeException | LinkageError ex) {
            fail(p, ex);
            return null;
        }
    }
}
