package dev.hudinfo.crop;

import dev.hudinfo.config.CropOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.entity.TargetMemory;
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
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

/** Contextual HUD adapter: native target on ticks, detached snapshot and cached layout on frames. */
public final class CropInfo implements HudElement {
    private IndicatorStyle indicatorStyle=IndicatorStyle.LEGACY;
    private IndicatorPlan indicator;
    private int explicitColors;
    @Override public void configureIndicator(IndicatorStyle next,int colors){if(explicitColors!=colors){explicitColors=colors;measuredRevision=-1;}configureIndicator(next);}
    @Override public void configureIndicator(IndicatorStyle next){if(!next.equals(indicatorStyle)){indicatorStyle=next;measuredRevision=-1;}}
    private record Row(FormattedCharSequence text,boolean accent) {}
    private final TargetMemory<CropSnapshot> memory=new TargetMemory<>();
    private WeakReference<ClientLevel> world=new WeakReference<>(null);
    private BlockState lastState;
    private CropGrowthAdapter lastAdapter;
    private CropOptions options=CropOptions.defaults();
    private Object settingsIdentity;
    private int ticks;
    private long revision,reads;
    private boolean dirty=true,editorFrozen;
    private double scale=1;
    private long measuredRevision=-1;
    private ThemeStyle measuredStyle;
    private int measuredWidth,measuredHeight;
    private boolean measuredPreview;
    private double measuredScale;
    private List<Row> rows=List.of();
    private int lineHeight;
    private boolean bar;
    private double fraction;
    private Size size=new Size(1,1);
    @Override public String id(){return "crop_info";}
    public CropSnapshot snapshot(){return memory.snapshot();}
    public boolean stale(){return memory.stale();}
public boolean matches(net.minecraft.world.level.block.state.BlockState value){return value!=null&&value==lastState;}
    public long reads(){return reads;}
    public CropOptions options(){return options;}
    @Override public void configure(HudConfig.Module settings,boolean preview){
        scale=settings.layout.scale;
        if(settingsIdentity!=settings.settings){
            settingsIdentity=settings.settings;var next=CropOptions.read(settings.settings);
            if(!next.equals(options)){options=next;dirty=true;revision++;measuredRevision=-1;}
        }
    }
    @Override public void tick(Minecraft client,HudConfig.Module settings){
        configure(settings,false);ticks++;
        if(client.level==null || client.player==null || !client.player.isAlive() || client.gui.hud.isHidden()){
            clear();world.clear();return;
        }
        if(world.get()!=client.level){clear();world=new WeakReference<>(client.level);}
        boolean freeze=dev.hudinfo.ui.ConfigScreen.retainsTarget(client.gui.screen());
        if(editorFrozen!=freeze){editorFrozen=freeze;revision++;measuredRevision=-1;}
        if(editorFrozen)return;
        if(client.gui.screen()!=null){clear();return;}
        var target=CropTargetReader.target(client,options);
        long now=System.nanoTime()/1_000_000L;
        var previous=memory.snapshot();
        if(target!=null){
            boolean changed=previous==null || previous.position()!=target.position().asLong() || lastState!=target.state() || lastAdapter!=target.adapter();
            var next=previous;
            if(changed || dirty || ticks%5==0){next=CropTargetReader.read(client,target,options);reads++;dirty=false;}
            lastState=target.state();lastAdapter=target.adapter();
            if(memory.accept(next,now))revision++;
        }else{
            // A new unsupported target or destroyed/changed plant invalidates a delayed snapshot immediately.
            boolean invalid=client.hitResult!=null && client.hitResult.getType()!=HitResult.Type.MISS;
            if(previous!=null){var pos=BlockPos.of(previous.position());invalid|=!CropTargetReader.loaded(client.level,pos) || client.level.getBlockState(pos)!=lastState;}
            if(invalid)clear();
            else if(memory.miss(now,options.delayMillis())){revision++;if(memory.snapshot()==null){CropTickContext.clear();lastState=null;rows=List.of();bar=false;}}
        }
    }
    private boolean hasContent(){
        if(options.showName() || options.showPercentage() || options.showMaturity() || options.showTime())return true;
        if(options.mode()==CropOptions.Mode.MINIMAL)return false;
        return options.showStage() || options.showBar() || options.showTime()
            || options.mode()==CropOptions.Mode.DETAILED && (options.showConditions() || options.diagnostics());
    }
    @Override public boolean visible(Minecraft client){
    if(client.gui.screen()!=null||!visibleInStudio(client))return false;
    if(client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK)
        return hit.getBlockPos().asLong()==memory.snapshot().position()&&CropTargetReader.loaded(client.level,hit.getBlockPos())
            &&client.level.getBlockState(hit.getBlockPos())==lastState;
    return options.delayMillis()>0&&(client.hitResult==null||client.hitResult.getType()==HitResult.Type.MISS);
}
    @Override public boolean visibleInStudio(Minecraft client){return HudElement.super.visible(client) && memory.snapshot()!=null && hasContent();}
    private CropSnapshot sample(){return new CropSnapshot(0,"minecraft:wheat",Component.translatable("block.minecraft.wheat").getString(),5,7,
        new CropSnapshot.Conditions(15,true,Component.translatable("block.minecraft.farmland").getString(),true,7,false,1.0/3,true),
        GrowthEstimator.predict(new CropObservation.Forecast(2,1.0/3,true,CropObservation.Goal.MATURITY),options,20));}
    @Override public Size measure(Minecraft client,ThemeStyle style,boolean preview){
        int width=client.getWindow().getGuiScaledWidth(),height=client.getWindow().getGuiScaledHeight();
        if(revision==measuredRevision && style==measuredStyle && width==measuredWidth && height==measuredHeight
                && preview==measuredPreview && scale==measuredScale)return size;
        measuredRevision=revision;measuredStyle=style;measuredWidth=width;measuredHeight=height;measuredPreview=preview;measuredScale=scale;
        var snapshot=preview?sample():memory.snapshot();
        if(snapshot==null){rows=List.of();bar=false;indicator=null;return size=new Size(1,1);}
        int pad=style.padding;
        int textWidth=Math.max(35,(int)((Math.min(250,width*.68)/Math.max(1,scale)-pad*2)/style.textScale));
        lineHeight=(int)Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font())+2)*style.textScale);
        var built=new ArrayList<Row>();
        if(preview)add(built,Component.translatable("hudinfo.crop.sample"),true,true,client,textWidth);
        if(!preview && (stale()||editorFrozen))add(built,Component.translatable("hudinfo.crop.last_target"),true,true,client,textWidth);
        if(options.showName() || preview && !hasContent())add(built,Component.literal(snapshot.name()),true,true,client,textWidth);
        boolean minimal=options.mode()==CropOptions.Mode.MINIMAL,detailed=options.mode()==CropOptions.Mode.DETAILED;
        var development=snapshot.development();boolean staged=development.percentage()!=null;
        boolean combined=staged && !minimal && options.showStage() && options.showPercentage() && !indicatorStyle.active();
        if(staged && !minimal && options.showStage())add(built,Component.translatable(combined?"hudinfo.crop.stage_progress":"hudinfo.crop.stage",snapshot.age(),snapshot.maximum(),snapshot.percentage()),false,false,client,textWidth);
        if(staged && options.showPercentage() && !combined && !indicatorStyle.active())add(built,Component.translatable("hudinfo.crop.progress",snapshot.percentage()),false,false,client,textWidth);
        if(development instanceof CropDevelopment.Column column && (options.showStage() || minimal && options.showPercentage())){
            add(built,Component.translatable(column.complete()?"hudinfo.crop.height":"hudinfo.crop.height_partial",column.height()),false,false,client,textWidth);
            if(detailed && column.naturalLimit()!=null)add(built,Component.translatable("hudinfo.crop.height_limit",column.naturalLimit()),false,false,client,textWidth);
        }
        if(options.showMaturity() && snapshot.estimate().state()!=GrowthEstimator.State.ESTIMATE)add(built,status(snapshot),false,false,client,textWidth);
        if(options.showMaturity() && Boolean.TRUE.equals(development.harvestable()) && !(development instanceof CropDevelopment.Stem)
                && !(development instanceof CropDevelopment.Stages && snapshot.mature()))
            add(built,Component.translatable("hudinfo.crop.harvest_ready"),false,false,client,textWidth);
        if(options.showTime() && !snapshot.mature()){
            var forecast=forecastText(snapshot,options);
            if(forecast!=null)add(built,forecast,false,false,client,textWidth);

        }
        int essentialRows=built.size();
        var conditions=snapshot.conditions();
        if(detailed && options.showConditions()){
            if(conditions.needsLight() || development instanceof CropDevelopment.Stages)add(built,conditions.needsLight()?Component.translatable("hudinfo.crop.light",conditions.light()==null?"?":conditions.light()):Component.translatable("hudinfo.crop.light_irrelevant"),false,false,client,textWidth);
            add(built,Component.translatable("hudinfo.crop.soil",conditions.soil()==null?"?":conditions.soil()),false,true,client,textWidth);
            if(conditions.moisture()!=null)add(built,Component.translatable("hudinfo.crop.moisture",conditions.moisture()),false,false,client,textWidth);
            if(conditions.crowded()!=null)add(built,Component.translatable(conditions.crowded()?"hudinfo.crop.crowded":"hudinfo.crop.uncrowded"),false,false,client,textWidth);
            Boolean space=development instanceof CropDevelopment.Column column?column.space():development instanceof CropDevelopment.Conditional conditional?conditional.space():null;
            if(space!=null)add(built,Component.translatable(space?"hudinfo.crop.space_clear":"hudinfo.crop.space_blocked"),false,false,client,textWidth);
            if(development instanceof CropDevelopment.Stem stem && stem.stage()==7)add(built,Component.translatable(Boolean.TRUE.equals(stem.canGrow())?"hudinfo.crop.fruit_possible":Boolean.FALSE.equals(stem.canGrow())?"hudinfo.crop.fruit_waiting":"hudinfo.crop.growth_unknown"),false,false,client,textWidth);
        }
        if(detailed&&options.showTime()&&options.showAssumptions()&&snapshot.estimate().conditional()&&snapshot.estimate().state()==GrowthEstimator.State.ESTIMATE)
            add(built,Component.translatable("hudinfo.crop.assumptions",snapshot.estimate().assumedSpeed()),false,false,client,textWidth);
        if(detailed && options.diagnostics()){
            add(built,Component.literal(snapshot.blockId()),false,true,client,textWidth);
            if(snapshot.estimate().conditional()||snapshot.estimate().assumedSpeed()==null)add(built,Component.translatable("hudinfo.crop.rules_unknown"),false,false,client,textWidth);
            if(conditions.chance()!=null)add(built,Component.translatable("hudinfo.crop.chance",String.format(java.util.Locale.ROOT,"%.1f",conditions.chance()*100)),false,false,client,textWidth);
        }
        indicator=staged&&indicatorStyle.active()&&(options.showPercentage()||!minimal&&options.showBar())?IndicatorPlan.prepare(indicatorStyle,dev.hudinfo.theme.NativeTypography.font(),Component.translatable("hudinfo.crop.progress",snapshot.percentage()),(int)(textWidth*style.textScale),Math.max(24,height/3),false):null;
        bar=staged && !minimal && options.showBar() && !indicatorStyle.active();fraction=staged?(double)snapshot.age()/snapshot.maximum():Double.NaN;
        int budget=Math.max(1,(int)((height*.50/Math.max(1,scale)-pad*2-(bar?7:0)-(indicator==null?0:indicator.height))/lineHeight));
        budget=Math.max(budget,essentialRows);
        if(built.size()>budget){int retained=Math.max(essentialRows,budget-1);int hidden=built.size()-retained;built.subList(retained,built.size()).clear();
            built.add(new Row(HudText.fit(dev.hudinfo.theme.NativeTypography.font(),Component.translatable("hudinfo.food.more",hidden),textWidth).getVisualOrderText(),false));}
        rows=List.copyOf(built);int contentWidth=bar?Math.min(110,(int)(textWidth*style.textScale)):1;
        for(var row:rows)contentWidth=Math.max(contentWidth,(int)Math.ceil(dev.hudinfo.theme.NativeTypography.font().width(row.text())*style.textScale));
        if(indicator!=null)contentWidth=Math.max(contentWidth,indicator.width);
        return size=new Size(contentWidth+pad*2,rows.size()*lineHeight+pad*2+(bar?7:0)+(indicator==null?0:indicator.height));
    }
    private static Component forecastText(CropSnapshot snapshot,CropOptions options) {
        if(snapshot.goal()==null){
            if(snapshot.development() instanceof CropDevelopment.Column column && "growth_limit".equals(column.statusKey()))
                return options.showMaturity()?null:status(snapshot);
            return Component.translatable("hudinfo.crop.no_model");
        }
        var estimate=snapshot.estimate();
        if(estimate.state()==GrowthEstimator.State.ESTIMATE){
            String key=switch(snapshot.goal()){
                case MATURITY -> "estimate_maturity";
                case STEM_MATURITY -> "estimate_stem";
                case NEXT_SEGMENT -> "estimate_next";
            };
            double seconds=estimate.expectedSeconds();
            long rounded=Math.round(seconds);
            var duration=seconds<1?Component.translatable("hudinfo.crop.seconds_short")
                :rounded<60?Component.translatable("hudinfo.crop.seconds",rounded)
                :Component.translatable("hudinfo.crop.minutes",Math.round(seconds/60));
            Component eta=Component.translatable("hudinfo.crop."+key,duration);
            if(!estimate.conditional())return eta;
            return Component.translatable(options.estimateMode()==CropOptions.EstimateMode.CUSTOM?
                "hudinfo.crop.estimate_custom":"hudinfo.crop.estimate_default",eta);
        }
        String key=switch(estimate.stop()){
            case INACTIVE_TICKS -> options.showMaturity()?null:"estimate_frozen";
            case ASSUMED_ZERO_SPEED -> options.showMaturity()?null:estimate.conditional()?"estimate_zero":"growth_paused";
            case LOCAL_CONDITIONS -> options.showMaturity() && !(snapshot.development() instanceof CropDevelopment.Stem)
                ?null:"estimate_blocked";
            case NONE -> {
                if(options.estimateMode()==CropOptions.EstimateMode.STRICT)yield "estimate_strict";
                if(estimate.assumedSpeed()==null)yield "estimate_missing_speed";
                yield "estimate_conditions";
            }
        };
        return key==null?null:Component.translatable("hudinfo.crop."+key);
    }

    public static Component status(CropSnapshot snapshot){
        var development=snapshot.development();
        if(snapshot.estimate().conditional()&&snapshot.estimate().stop()==GrowthEstimator.Stop.ASSUMED_ZERO_SPEED)return Component.translatable("hudinfo.crop.estimate_zero");
        if(!snapshot.mature()&&(snapshot.estimate().stop()==GrowthEstimator.Stop.INACTIVE_TICKS||snapshot.estimate().stop()==GrowthEstimator.Stop.ASSUMED_ZERO_SPEED))return Component.translatable("hudinfo.crop.growth_paused");
        if(development instanceof CropDevelopment.Column column)return Component.translatable("hudinfo.crop."+column.statusKey());
        if(development instanceof CropDevelopment.Conditional conditional)return Component.translatable("hudinfo.crop."+conditional.statusKey());
        if(development instanceof CropDevelopment.Stem stem)return Component.translatable("hudinfo.crop.stem_status",
            Component.translatable(stem.stage()==7?"hudinfo.crop.stem_mature":"hudinfo.crop.stem_developing"),
            Component.translatable(stem.fruitPresent()==null?"hudinfo.crop.fruit_unknown":stem.fruitPresent()?"hudinfo.crop.fruit_present":"hudinfo.crop.fruit_absent"));
        if(development instanceof CropDevelopment.Unknown)return Component.translatable("hudinfo.crop.growth_unknown");
        var c=snapshot.conditions();
        String key=snapshot.mature()?"mature":c.needsLight() && c.light()!=null && c.light()<9?"dark"
            :Boolean.FALSE.equals(c.validSoil())?"bad_soil":Boolean.TRUE.equals(c.localGrowthAllowed())?"local_ready":"conditions_unknown";
        return Component.translatable("hudinfo.crop."+key);
    }
    private void add(List<Row> rows,Component text,boolean accent,boolean truncate,Minecraft client,int width){
        if(!accent&&!indicatorStyle.textColor().equals("AUTO"))text=text.copy().withColor(Integer.parseInt(indicatorStyle.textColor(),16));
        if(truncate)rows.add(new Row(HudText.fit(dev.hudinfo.theme.NativeTypography.font(),text,width).getVisualOrderText(),accent));
        else for(var row:dev.hudinfo.theme.NativeTypography.font().split(text,width))rows.add(new Row(row,accent));
    }
    public void renderContents(HudPainter painter,boolean preview){render(painter,preview,false);}
    @Override public void render(HudPainter painter,boolean preview){render(painter,preview,true);}
    private void render(HudPainter painter,boolean preview,boolean frame){
        measure(Minecraft.getInstance(),painter.style(),preview);
        if(rows.isEmpty() && !bar && indicator==null)return;
        if(frame)painter.card((int)size.width(),(int)size.height(),false);int y=painter.style().padding;
        for(var row:rows){painter.text(row.text(),painter.style().padding,y,row.accent());y+=lineHeight;}
        if(indicator!=null)indicator.draw(painter,painter.style().padding,y,fraction,0,null);
        if(bar)painter.progress(painter.style().padding,y+2,(int)size.width()-painter.style().padding*2,fraction,indicatorStyle.legacyColor(0,explicitColors,painter.style().accent));
    }
    private void clear(){CropTickContext.clear();if(memory.clear())revision++;lastState=null;lastAdapter=null;dirty=true;rows=List.of();bar=false;indicator=null;measuredRevision=-1;}
    @Override public void onWorldLeave(){clear();world.clear();}
    @Override public void onDisable(Minecraft client){onWorldLeave();}
    @Override public void onResourcesReloaded(){clear();revision++;}
}
