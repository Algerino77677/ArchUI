package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class CropScreen extends ConfigScreen {
    private int page;
    public CropScreen(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave){super("hudinfo.crop.settings",app,parent,initial,onSave);}
    CropScreen openPage(int page) { this.page = page; return this; }
    @Override protected void init(){
        int x=width/2-145;var module=draft.module("crop_info");var options=CropOptions.read(module.settings);
        moduleEnabledLink(x, 32, 142, "crop_info");
        button(x+148,32,142,Component.translatable("hudinfo.page",page+1,4),()->{page=(page+1)%4;rebuildWidgets();});
        if(page==0){
            button(x,60,290,Component.translatable("hudinfo.crop.mode",Component.translatable("hudinfo.effect.value."+options.mode().name().toLowerCase(java.util.Locale.ROOT))),()->{
                set("displayMode",CropOptions.Mode.values()[(options.mode().ordinal()+1)%3].name());rebuildWidgets();});
            var distance=valueSlider(x,84,290,"hudinfo.crop.maximum_distance",1,64,1,options.maximumDistance(),v->set("maximumDistance",v));
            distance.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.crop.distance_help")));addRenderableWidget(distance);
            var delay=valueSlider(x,108,290,"hudinfo.crop.hide_delay",0,3,.1,options.hideDelay(),v->set("hideDelay",v));
            delay.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.crop.delay_help")));addRenderableWidget(delay);
        }else if(page==1){
            for(int i=0;i<6;i++)toggle(x+(i%2)*148,60+(i/2)*24,142,i);
        }else if(page==2){
            toggle(x,60,290,6);toggle(x,84,290,7);
            button(x,108,290,Component.translatable("hudinfo.equipment.reset_options"),()->{module.settings=CropOptions.defaults().write(module.settings);rebuildWidgets();});
        }else{
            button(x,60,290,Component.translatable("hudinfo.crop.estimate_mode",Component.translatable("hudinfo.crop.estimate_mode."+options.estimateMode().name().toLowerCase(java.util.Locale.ROOT))),()->{set("estimateMode",CropOptions.EstimateMode.values()[(options.estimateMode().ordinal()+1)%3].name());rebuildWidgets();});
            var speed=new net.minecraft.client.gui.components.EditBox(font,x+170,84,120,20,Component.translatable("hudinfo.crop.assumed_speed"));
            speed.setMaxLength(4);
            speed.setValue(options.assumedRandomTickSpeed()==null?"":options.assumedRandomTickSpeed().toString());
            speed.setEditable(options.estimateMode()==CropOptions.EstimateMode.CUSTOM);
            speed.setHint(Component.translatable("hudinfo.crop.unset"));
            speed.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.crop.assumed_help")));
            editText(speed, text->{boolean valid=text.matches("[0-9]{1,4}") && Integer.parseInt(text)<=4096;
                speed.setTextColor(text.isEmpty()||valid?0xFFFFFFFF:0xFFFF7777);
                var json=draft.module("crop_info").settings.deepCopy();if(!valid)json.remove("assumedRandomTickSpeed");else json.addProperty("assumedRandomTickSpeed",Integer.parseInt(text));draft.module("crop_info").settings=json;});addRenderableWidget(speed);
            button(x,108,290,Component.translatable("hudinfo.crop.assumptions_option",onOff(options.showAssumptions())),()->{set("showAssumptions",!options.showAssumptions());rebuildWidgets();});
        }
        footer();
    }
    private Component onOff(boolean value){return Component.translatable(value?"options.on":"options.off");}
    private void toggle(int x,int y,int width,int index){
        String key=CropOptions.TOGGLES[index];boolean value=CropOptions.read(draft.module("crop_info").settings).write(null).get(key).getAsBoolean();
        button(x,y,width,Component.translatable("hudinfo.crop.option."+key,onOff(value)),()->{set(key,!value);rebuildWidgets();});
    }
    private void set(String key,Object value){
        var json=draft.module("crop_info").settings.deepCopy();
        if(value instanceof Boolean b)json.addProperty(key,b);else if(value instanceof Number n)json.addProperty(key,n);else json.addProperty(key,value.toString());
        draft.module("crop_info").settings=json;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,delta);
        if(page==3)g.text(font,dev.hudinfo.hud.HudText.fit(font,Component.translatable("hudinfo.crop.assumed_speed"),165),width/2-145,90,0xFFCBD5E1,false);
        int y=138;for(var row:font.split(Component.translatable(page==3?"hudinfo.crop.conditional_help":page==2?"hudinfo.crop.time_help":"hudinfo.crop.context_help"),Math.max(30,Math.min(390,width-20)))){
            if(y+dev.hudinfo.theme.NativeTypography.lineHeight(font)>=height-41)break;g.text(font,row,(width-font.width(row))/2,y,0xFFCBD5E1,false);y+=dev.hudinfo.theme.NativeTypography.lineHeight(font)+2;
        }
        heading(g);
    }
}
