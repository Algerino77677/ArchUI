package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.EffectOptions;
import dev.hudinfo.config.HudConfig;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class EffectScreen extends ConfigScreen {
    private int page;
    public EffectScreen(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave) { super("hudinfo.effect.settings",app,parent,initial,onSave); }
    private HudConfig.Module module() { return draft.module("effect_info"); }
    EffectScreen openPage(int page) { this.page = page; return this; }
    @Override protected void init() {
        int x=width/2-145; var o=EffectOptions.read(module().settings);
        moduleEnabledLink(x, 32, 142, "effect_info");
        button(x+148,32,142,Component.translatable("hudinfo.page",page+1,4),()->{page=(page+1)%4;rebuildWidgets();});
        if(page==0) {
            choice(x,60,"displayMode",o.mode());
            toggle(x,84,290,"showHud",o.showHud());
            tooltip(toggle(x,108,290,"hideVanillaIcons",o.hideVanillaIcons()),"hudinfo.effect.vanilla_help");
        } else if(page==1) {
            toggle(x,60,142,"showNames",o.showNames()).active=o.mode()==EffectOptions.Mode.DETAILED;
            toggle(x+148,60,142,"showLevels",o.showLevels()).active=o.mode()!=EffectOptions.Mode.MINIMAL;
            toggle(x,84,142,"showTimers",o.showTimers()); toggle(x+148,84,142,"showIcons",o.showIcons());
            var bars=toggle(x,108,142,"showDurationBars",o.showDurationBars()); bars.active=o.mode()==EffectOptions.Mode.DETAILED; tooltip(bars,"hudinfo.effect.bar_help");
            toggle(x+148,108,142,"groupByCategory",o.groupByCategory());
        } else if(page==2) {
            choice(x,60,"direction",o.direction()); choice(x,84,"sorting",o.sorting());
            addRenderableWidget(valueSlider(x,108,142,"hudinfo.effect.columns",1,8,1,o.columns(),v->set("columns",v)));
            addRenderableWidget(valueSlider(x+148,108,142,"hudinfo.effect.spacing",0,16,1,o.spacing(),v->set("spacing",v)));
            addRenderableWidget(valueSlider(x,132,290,"hudinfo.effect.maximum",1,32,1,o.maximumVisible(),v->set("maximumVisible",v)));
        } else {
            tooltip(toggle(x,60,290,"expirationWarning",o.expirationWarning()),"hudinfo.effect.warning_help");
            addRenderableWidget(valueSlider(x,84,290,"hudinfo.effect.threshold",1,120,1,o.warningThreshold(),v->set("warningThreshold",v)));
            button(x,132,290,Component.translatable("hudinfo.equipment.reset_options"),()->{module().settings=EffectOptions.defaults().write(module().settings);rebuildWidgets();});
        }
        footer();
    }
    private Component onOff(boolean value) { return Component.translatable(value?"options.on":"options.off"); }
    private Button toggle(int x,int y,int width,String key,boolean value) {
        return button(x,y,width,Component.translatable("hudinfo.effect.option."+key,onOff(value)),()->{set(key,!value);rebuildWidgets();});
    }
    private <T extends Enum<T>> void choice(int x,int y,String key,T value) {
        button(x,y,290,Component.translatable("hudinfo.effect."+key,Component.translatable("hudinfo.effect.value."+value.name().toLowerCase(Locale.ROOT))),()->{
            var values=value.getDeclaringClass().getEnumConstants();set(key,values[(value.ordinal()+1)%values.length].name());rebuildWidgets();
        });
    }
    private void set(String key,Object value) {
        var json=module().settings.deepCopy();
        if(value instanceof Boolean b) json.addProperty(key,b); else if(value instanceof Number n) json.addProperty(key,n); else json.addProperty(key,value.toString());
        module().settings=json;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xF0101723); super.extractRenderState(g,mx,my,delta);
        int y=page<2?138:162;
        String help=page==0?"hudinfo.effect.vanilla_help":page==1?"hudinfo.effect.fields_help":page==2?"hudinfo.effect.layout_help":"hudinfo.effect.warning_help";
        for(var line:font.split(Component.translatable(help),Math.max(30,Math.min(390,width-20)))) {
            if(y+dev.hudinfo.theme.NativeTypography.lineHeight(font)>=height-41) break;
            g.text(font,line,(width-font.width(line))/2,y,0xFFCBD5E1,false); y+=dev.hudinfo.theme.NativeTypography.lineHeight(font)+2;
        }
        heading(g);
    }
}
