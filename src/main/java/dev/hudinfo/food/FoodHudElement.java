package dev.hudinfo.food;

import dev.hudinfo.config.*;
import dev.hudinfo.effect.EffectCard;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.theme.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;

/** Existing HUD framework adapter for two hands and an optional independent hunger preview. */
public final class FoodHudElement implements HudElement {
    public enum Part { MAIN_HAND, OFF_HAND, HUNGER_PREVIEW }
    private record Row(FormattedCharSequence text,int y) {}
    private record Card(EffectCard.Prepared card,int y) {}
    private final FoodInfo source;
    private final Part part;

    private long revision=-1;
    private ThemeStyle measuredStyle;
    private FoodOptions measuredOptions;
    private int measuredWidth,measuredHeight;
    private double scale=1,measuredScale;
    private boolean measuredPreview;
    private FoodOptions options;
    private boolean separatePanelEnabled=true;
    private boolean measuredSeparateEnabled;
    private Size size=new Size(1,1);
    private List<Row> rows=List.of();
    private List<Card> cards=List.of();
    private int iconY=-1;
    private boolean meaningful;
    private int previewBefore,previewAfter,measuredHand=-2;
    private static final Identifier EMPTY=Identifier.withDefaultNamespace("hud/food_empty");
    private static final Identifier HALF=Identifier.withDefaultNamespace("hud/food_half");
    private static final Identifier FULL=Identifier.withDefaultNamespace("hud/food_full");
    public FoodHudElement(FoodInfo source,Part part,ConfigStore configs){this.source=source;this.part=part;}
    public boolean usesCompactPlacement(HudConfig.Layout layout) {
        return part!=Part.HUNGER_PREVIEW && options().worldMode()!=FoodOptions.WorldMode.DETAILED
            && layout.anchor==(hand()==0?dev.hudinfo.hud.Anchor.BOTTOM_LEFT:dev.hudinfo.hud.Anchor.BOTTOM_RIGHT)
            && layout.x==(hand()==0?.025:-.025) && layout.y==-.38;
    }
    public int visibleEffectCards(){return cards.size();}
    @Override public String id(){return "food_"+part.name().toLowerCase(java.util.Locale.ROOT);}
    @Override public boolean enabled(HudConfig config){return HudElement.super.enabled(config) && config.module("food_info").enabled;}
    @Override public void configure(HudConfig config,boolean preview){
        scale=config.module(id()).layout.scale;
        options=source.options(config);
        var previewPanel=config.module("food_hunger_preview");
        separatePanelEnabled=previewPanel.enabled && previewPanel.layout.opacity>0;
    }
    private FoodOptions options(){return options==null?source.options():options;}
    private int hand(){return part==Part.OFF_HAND?1:0;}
    private static Component handLabel(int hand){
        return Component.translatable(hand==1?"hudinfo.food.value.off_hand":"hudinfo.food.value.main_hand");
    }
    private static Component handTitle(int hand,Component content){
        return Component.translatable("hudinfo.food.hand_title",handLabel(hand),content);
    }
    @Override public boolean visible(Minecraft client){
        return client.gui.screen() == null && visibleInStudio(client);
    }
    @Override public boolean visibleInStudio(Minecraft client) {
        if(!HudElement.super.visible(client) || !client.player.isAlive())return false;
        var options=options();
        if(options.worldMode()==FoodOptions.WorldMode.HIDDEN || client.player.isCreative() || client.player.isSpectator())return false;
        if(part==Part.HUNGER_PREVIEW){
            int selected=source.forecastHand(client,options);
            return separateForecast(client, options, selected);
        }
        if(!(hand()==0?options.showMainHand():options.showOffHand()) || source.value(hand())==null)return false;
        var value=source.value(hand());
        if(options.worldMode()==FoodOptions.WorldMode.CONTEXTUAL && source.previewHand(client)!=hand())return false;
        if(options.worldMode()!=FoodOptions.WorldMode.DETAILED && source.appleSkinCovers(client,hand()))return false;
        return options.showIcon() || options.showHunger() && value.nutrition()!=null || options.showSaturation() && value.saturation()!=null
            || options.worldMode()==FoodOptions.WorldMode.DETAILED && options.showName()
            || options.worldMode()==FoodOptions.WorldMode.DETAILED && options.showEffects()
                && (!value.effects().isEmpty() || !value.actions().isEmpty() || value.hiddenEffects() || !value.standard());
    }
    private boolean separateForecast(Minecraft client, FoodOptions options, int selected) {
        return separatePanelEnabled && options.showPreview() && options.showHunger() && options.showPredicted()
            && selected>=0 && !(client.player.getVehicle() instanceof LivingEntity)
            && !source.appleSkinCovers(client,selected) && positive(source.prediction(source.value(selected)));
    }

    private static boolean positive(FoodMath.Prediction prediction) {
        return prediction.hungerGain()!=null && prediction.hungerGain()>0;
    }

    private FoodValue sample(int hand) {
        return hand==1?new FoodValue("minecraft:apple",Component.translatable("item.minecraft.apple").getString(),
            4,2.4f,true,true,false,List.of(),List.of(),false)
            :new FoodValue("minecraft:bread",Component.translatable("item.minecraft.bread").getString(),
                5,6f,true,true,false,List.of(),List.of(),false);
    }

    private static Component forecastLine(int hand, FoodMath.Prediction prediction, int before, boolean showBefore) {
        var delta=FoodMath.signed(prediction.hungerGain());
        return showBefore
            ? Component.translatable("hudinfo.food.forecast", handLabel(hand), before, prediction.hunger(), delta)
            : Component.translatable("hudinfo.food.forecast_result", handLabel(hand), prediction.hunger(), delta);
    }

    private Component inlineForecast(Minecraft client, FoodOptions options, int selected, FoodValue value, boolean preview) {
        if (options.worldMode()==FoodOptions.WorldMode.COMPACT || options.worldMode()==FoodOptions.WorldMode.HIDDEN
                || selected!=hand() || !options.showHunger() || !options.showPredicted()
                || (preview ? options.showPreview() && separatePanelEnabled : separateForecast(client, options, selected))) return null;
        if (!preview && source.appleSkinCovers(client, selected)) return null;
        var forecast=preview?FoodMath.predict(12,null,value.nutrition(),value.saturation(),true):source.prediction(value);
        return positive(forecast)?forecastLine(selected,forecast,preview?12:source.hunger(),options.showCurrent()):null;
    }
    @Override public Size measure(Minecraft client,ThemeStyle style,boolean preview){
        var options=options();int width=client.getWindow().getGuiScaledWidth(),height=client.getWindow().getGuiScaledHeight();
        int selected=preview?(options.forecastHand()==FoodOptions.ForecastHand.OFF_HAND?1:0):source.forecastHand(client,options);
        if(revision==source.revision() && measuredStyle==style && options.equals(measuredOptions) && measuredWidth==width && measuredHeight==height && measuredScale==scale && measuredPreview==preview && measuredSeparateEnabled==separatePanelEnabled && selected==measuredHand)return size;
        measuredHand=selected;
        measuredSeparateEnabled=separatePanelEnabled;
        revision=source.revision();measuredStyle=style;measuredOptions=options;measuredWidth=width;measuredHeight=height;measuredScale=scale;measuredPreview=preview;
        int pad=style.padding,line=(int)Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(client.font)+2)*style.textScale);
        int contentWidth=Math.max(100,(int)(Math.min(part==Part.HUNGER_PREVIEW?180:260,width*.47)/Math.max(1,scale))-pad*2);
        int maxHeight=Math.max(50,(int)(height*.42/Math.max(1,scale))-pad*2);
        if(part==Part.HUNGER_PREVIEW){
            var food=preview?sample(selected):selected<0?null:source.value(selected);
            var prediction=preview?FoodMath.predict(12,null,food.nutrition(),food.saturation(),true):source.prediction(food);
            var built=new ArrayList<Row>();int y=0;
            meaningful=food!=null && positive(prediction)
                && (preview ? options.showPreview() && options.showPredicted() && options.showHunger()
                    : separateForecast(client,options,selected));
            if(meaningful){
                previewBefore=preview?12:source.hunger();previewAfter=prediction.hunger();
                var title=forecastLine(selected,prediction,previewBefore,options.showCurrent());
                for(var row:client.font.split(title,Math.max(12,(int)(contentWidth/style.textScale)))){
                    built.add(new Row(row,y));y+=line;
                }
                iconY=y;y+=12;
            }
            rows=List.copyOf(built);size=new Size(Math.max(90,contentWidth)+pad*2,Math.max(1,y+pad*2));return size;
        }
        var food=preview?sample(hand()):source.value(hand());
        if(food==null){rows=List.of();cards=List.of();meaningful=false;return size=new Size(1,1);}
        var forecast=inlineForecast(client,options,selected,food,preview);
        if(options.worldMode()!=FoodOptions.WorldMode.DETAILED){
            int icon=options.showIcon()?18:0;
            var values=compact(food,options);
            var content=forecast!=null?forecast:values!=null?handTitle(hand(),values):icon>0?handLabel(hand()):null;
            iconY=icon>0?0:-1;
            cards=List.of();
            meaningful=content!=null;
            var built=new ArrayList<Row>();
            int text=0,y=1;
            if(content!=null){
                int limit=Math.max(12,(int)((contentWidth-icon)/style.textScale));
                for(var row:client.font.split(content,limit)){
                    text=Math.max(text,(int)Math.ceil(client.font.width(row)*style.textScale));
                    built.add(new Row(row,y));y+=line;
                }
            }
            rows=List.copyOf(built);
            return size=new Size(Math.max(1,icon+text+pad*2),Math.max(icon>0?16:1,y)+pad*2);
        }
        var built=new ArrayList<Row>();var builtCards=new ArrayList<Card>();int y=0;
        iconY=options.showIcon()?0:-1;
        int offset=iconY>=0?22:0;
        var title=options.showName()?handTitle(hand(),Component.literal(food.name())):handLabel(hand());
        built.add(new Row(HudText.fit(client.font,title,Math.max(8,(int)((contentWidth-offset)/style.textScale))).getVisualOrderText(),y));
        y+=Math.max(line,iconY>=0?20:0);
        var content=source.lines(food,options,false);
        if(forecast!=null){
            content=new ArrayList<>(content);
            content.addFirst(forecast);
        }else if(options.showCurrent() && options.showHunger() && (!options.showPredicted() || !positive(source.prediction(food)))
                && (selected==hand() || selected<0 && (hand()==0 || !options.showMainHand() || source.value(0)==null))){
            Integer current=preview?Integer.valueOf(12):source.hunger();
            if(current!=null){
                content=new ArrayList<>(content);
                content.addFirst(Component.translatable("hudinfo.food.current_hunger",current));
            }
        }
        int effectReserve=0;
        if(options.worldMode()==FoodOptions.WorldMode.DETAILED && options.showEffects() && !food.effects().isEmpty()) {
            var first=food.effects().getFirst();var firstCard=EffectCard.prepare(first.value(),effectOptions(first),client.font,style,contentWidth);
            effectReserve=firstCard.height()+client.font.split(FoodInfo.chance(first,options.showProbability()),(int)(contentWidth/style.textScale)).size()*line+1;
        }
        int hidden=0;
        for(int i=0;i<content.size();i++){
            var wrapped=client.font.split(content.get(i),(int)(contentWidth/style.textScale));
            if(y+wrapped.size()*line>maxHeight-line-effectReserve){hidden+=content.size()-i;break;}
            for(var row:wrapped){built.add(new Row(row,y));y+=line;}
        }
        if(options.worldMode()==FoodOptions.WorldMode.DETAILED && options.showEffects())for(int i=0;i<food.effects().size();i++){
            var effect=food.effects().get(i);
            var card=EffectCard.prepare(effect.value(),effectOptions(effect),client.font,style,contentWidth);
            var chance=client.font.split(FoodInfo.chance(effect,options.showProbability()),(int)(contentWidth/style.textScale));
            int needed=card.height()+chance.size()*line+1;
            if(y+needed>maxHeight-line){hidden+=food.effects().size()-i;break;}
            builtCards.add(new Card(card,y));y+=card.height();
            for(var row:chance){built.add(new Row(row,y));y+=line;}y+=1;
        }
        if(hidden>0){built.add(new Row(Component.translatable("hudinfo.food.more",hidden).getVisualOrderText(),y));y+=line;}
        rows=List.copyOf(built);cards=List.copyOf(builtCards);meaningful=iconY>=0 || !rows.isEmpty() || !cards.isEmpty();
        size=new Size(contentWidth+pad*2,Math.max(1,y)+pad*2);return size;
    }
    private Component compact(FoodValue food,FoodOptions options){
        boolean hunger=options.showHunger() && food.nutrition()!=null;
        boolean saturation=options.showSaturation() && food.saturation()!=null;
        if(hunger && saturation)return Component.translatable("hudinfo.food.world_values",FoodMath.signed(food.nutrition()),FoodMath.signed(food.saturation()));
        if(hunger)return Component.translatable("hudinfo.food.world_hunger",FoodMath.signed(food.nutrition()));
        if(saturation)return Component.translatable("hudinfo.food.world_saturation",FoodMath.signed(food.saturation()));
        return null;
    }
    private static EffectOptions effectOptions(FoodValue.Effect effect){
        var base=EffectOptions.defaults();return new EffectOptions(EffectOptions.Mode.DETAILED,true,true,true,!effect.instant(),true,false,
            base.sorting(),false,base.direction(),1,0,1,10,false,false);
    }
    @Override public void render(HudPainter painter,boolean preview){
        var client=Minecraft.getInstance();measure(client,painter.style(),preview);
        int pad=painter.style().padding;
        if(part==Part.HUNGER_PREVIEW){renderPreview(painter,preview);return;}
        if(!meaningful)return;
        painter.panel((int)size.width(),(int)size.height());
        if(iconY>=0){
            if(preview)painter.sprite(FULL,pad,pad+iconY,16,16);
            else painter.item(hand()==0?client.player.getMainHandItem():client.player.getOffhandItem(),pad,pad+iconY);
        }
        for(var row:rows){
            int offset=iconY<0?0:measuredOptions.worldMode()!=FoodOptions.WorldMode.DETAILED?18:row.y()==iconY?22:0;
            painter.text(row.text(),pad+offset,pad+row.y(),false);
        }
        for(var card:cards)card.card().draw(painter,pad,pad+card.y(),null);
    }
    private void renderPreview(HudPainter painter,boolean preview){
        if(!meaningful)return;
        int before=measuredOptions.showCurrent()?previewBefore:previewAfter,pad=painter.style().padding;
        painter.panel((int)size.width(),(int)size.height());
        for(var row:rows)painter.text(row.text(),pad,pad+row.y(),false);
        var future=new HudPainter(painter.graphics(),painter.font(),painter.style(),painter.opacity()*.5);
        for(int i=0;i<10;i++){
            int x=pad+(9-i)*8,y=pad+iconY;
            painter.sprite(EMPTY,x,y,9,9);
            if(before>i*2)painter.sprite(before>=i*2+2?FULL:HALF,x,y,9,9);
            if(previewAfter>before && previewAfter>i*2 && before<i*2+2) {
                future.sprite(previewAfter>=i*2+2?FULL:HALF,x,y,9,9);
                painter.indicator(x+2,y+9,5,1,painter.style().deltaColor(1));
            }
        }
    }
    @Override public void onResourcesReloaded(){revision=-1;}
    @Override public void onWorldLeave(){revision=-1;rows=List.of();cards=List.of();meaningful=false;}
}
