package dev.hudinfo.effect;

import dev.hudinfo.config.EffectOptions;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.studio.IndicatorPlan;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** Reusable presentation of one effect. No player, HUD manager, screen or inventory dependency. */
public final class EffectCard {
    private EffectCard() {}
    public record Text(FormattedCharSequence value, int x, int y) {}
    public record Prepared(String id, Identifier icon, int iconX, int iconY, List<Text> text,
            boolean named, boolean bar, int width, int height, String color,IndicatorPlan indicator,int indicatorY,boolean indicatorIcon) {
        public boolean identifiable(HudPainter painter) {
            return icon != null && painter.opacity()*painter.style().indicatorOpacity >= .05
                || named && painter.opacity()*painter.style().textOpacity >= .05;
        }
        public void draw(HudPainter painter, int x, int y, EffectState.Entry state) {
            painter.indicator(x, y, 2, height, color);
            if(icon!=null&&!indicatorIcon) painter.sprite(icon, x+iconX, y+iconY, 18,18);
            for(var row:text) painter.text(row.value, x+row.x, y+row.y, false);
            if(indicator!=null)indicator.draw(painter,x+4,y+indicatorY,state!=null&&state.value().ticks()!=null&&state.observedMaximum()>0?state.fraction():Double.NaN,0,
                icon==null?null:(p,ix,iy)->p.sprite(icon,ix,iy,16,16));
            if(bar && state!=null && state.value().ticks()!=null && state.observedMaximum()>0)
                painter.progress(x+4,y+height-3,width-4,state.fraction(),color);
        }
    }
    public static Prepared prepare(EffectValue value, EffectOptions options, Font font, ThemeStyle style, int width) {
        return prepare(value,options,font,style,width,IndicatorStyle.LEGACY,120);
    }
    public static Prepared prepare(EffectValue value, EffectOptions options, Font font, ThemeStyle style, int width,IndicatorStyle indicatorStyle,int heightLimit) {
        return prepare(value,options,font,style,width,indicatorStyle,heightLimit,0);
    }
    public static Prepared prepare(EffectValue value,EffectOptions options,Font font,ThemeStyle style,int width,IndicatorStyle indicatorStyle,int heightLimit,int explicitColors){
        Identifier icon=options.showIcons() && value.sprite()!=null ? Identifier.parse(value.sprite()) : null;
        boolean minimal=options.mode()==EffectOptions.Mode.MINIMAL;
        boolean named=options.mode()!=EffectOptions.Mode.MINIMAL && options.showNames()
            || options.showIcons() && value.sprite()==null; // Missing or intentionally hidden native icon still has a textual identity.
        boolean indicatorIcon=indicatorStyle.mode()==IndicatorStyle.Mode.ICON_NUMERIC&&(options.showTimers()||options.showDurationBars());
        int x=icon!=null && !minimal && !indicatorIcon ? 26 : 4, y=icon!=null && minimal && !indicatorIcon ? 21 : 0;
        int line=(int)Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(font)+2)*style.textScale);
        int textWidth=Math.max(8,(int)((width-x)/style.textScale));
        var rows=new ArrayList<Text>();
        if(named) { rows.add(new Text(HudText.fit(font,Component.literal(value.name()),textWidth).getVisualOrderText(),x,y)); y+=line; }
        var details=Component.empty();
        if(!minimal && options.showLevels()) details.append(Component.translatable("hudinfo.effect.level",value.level()==null ? "?" : value.level().toString()));
        if(options.showTimers()&&!indicatorStyle.active()) {
            if(!details.getString().isEmpty()) details.append(" · ");
            details.append(EffectTime.format(value.ticks(),value.infinite(),value.ticksPerSecond(),Component.translatable("hudinfo.effect.seconds_suffix").getString(),Component.translatable("hudinfo.effect.unknown").getString()));
        }
        if(!details.getString().isEmpty()) for(var part:font.split(details,textWidth)) { rows.add(new Text(indicatorStyle.textColor().equals("AUTO")?part:HudText.withColor(part,Integer.parseInt(indicatorStyle.textColor(),16)),x,y)); y+=line; }
        int height=indicatorIcon?y:Math.max(icon!=null?18:line,y);
        boolean bar=options.mode()==EffectOptions.Mode.DETAILED && options.showDurationBars() && value.ticks()!=null && !indicatorStyle.active();
        if(bar) height+=6;
        IndicatorPlan indicator=null;int indicatorY=height;
        if(indicatorStyle.active()&&(options.showTimers()||options.showDurationBars())){
            var label=Component.literal(EffectTime.format(value.ticks(),value.infinite(),value.ticksPerSecond(),Component.translatable("hudinfo.effect.seconds_suffix").getString(),Component.translatable("hudinfo.effect.unknown").getString()));
            if(indicatorStyle.bar()&&value.ticks()!=null&&!value.infinite())label.append(" · ").append(Component.translatable("hudinfo.indicator.observed"));
            indicator=IndicatorPlan.prepare(indicatorStyle,font,label,width-4,heightLimit-height,icon!=null,value.ticks()!=null&&!value.infinite());height+=indicator.height;
        }
        boolean identifiableName=named && !value.name().isBlank() && font.width(value.name())<=textWidth;
        return new Prepared(value.id(),icon,minimal?(width-18)/2:5,0,List.copyOf(rows),identifiableName,bar,width,height,indicatorStyle.legacyColor(0,explicitColors,color(value.category())),indicator,indicatorY,indicator!=null&&indicatorStyle.mode()==IndicatorStyle.Mode.ICON_NUMERIC);
    }
    public static String color(EffectValue.Category category) {
        return switch(category) { case BENEFICIAL -> "7EE787"; case HARMFUL -> "FF7777"; case NEUTRAL -> "A4BBE8"; };
    }
}
