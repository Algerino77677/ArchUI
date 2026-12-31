package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.equipment.*;
import dev.hudinfo.food.*;
import dev.hudinfo.module.*;
import dev.hudinfo.hud.HudManager;
import dev.hudinfo.vanilla.VanillaPreview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Existing presenters, private samples, no lifecycle ticks, live module references or event registration. */
public final class PresetHudPreview extends ConfigScreen {
    private final ModuleRegistry samples=new ModuleRegistry();
    private final HudManager preview;
    private final HudConfig nativeConfig;
    private long resourceRevision=-1;
    private boolean foodSample;
    public PresetHudPreview(HudInfoClient app,Screen parent,HudConfig config){
        super("hudinfo.preset.hud_preview",app,parent,config,null);
        nativeConfig=draft.enabled?draft:new HudConfig();
        if (!draft.enabled) nativeConfig.enabled = false;
        var store=ConfigStore.snapshot(draft);var equipment=new EquipmentInfo(store);
        samples.register(equipment);
        for(var part:EquipmentHudElement.Part.values()){var e=new EquipmentHudElement(equipment,part);if(e.enabled(draft))samples.register(e);}
        for(HudElement e:java.util.List.of(new dev.hudinfo.entity.EntityInfo(),new dev.hudinfo.effect.EffectInfo(),new dev.hudinfo.crop.CropInfo()))
            if(e.enabled(draft)&&(!e.id().equals("effect_info")||EffectOptions.read(draft.module(e.id()).settings).showHud()))samples.register(e);
        preview=new HudManager(samples,app.themes(),store);
    }
    @Override protected void init(){
        button(width/2-102,height-25,100,Component.translatable("gui.back"),this::onClose);
        button(width/2+2,height-25,100,Component.translatable(foodSample?"hudinfo.preset.equipment_sample":"hudinfo.preset.food_sample"),()->{foodSample=!foodSample;rebuildWidgets();});
    }
    @Override protected void save(){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xFF141B23);
        if(resourceRevision!=app.themes().resourceRevision()){resourceRevision=app.themes().resourceRevision();samples.resourcesReloaded();}
        float canvasScale=(height-48f)/height;
        g.pose().pushMatrix();g.pose().translate((width-width*canvasScale)/2,0).scale(canvasScale);
        try{
        // Food and equipment share hand areas in gameplay: preview these mutually exclusive contexts separately.
        for(var e:samples.hud()){
            if(minecraft.level==null&&e.id().equals("equipment_armor"))continue;
            if(e.id().equals("crop_info")&&!foodSample||e.id().equals("entity_info")&&foodSample||e.id().startsWith("equipment_")&&!e.id().equals("equipment_armor")&&foodSample)continue;
            samples.guard(e,"preset sample",()->{
                var m=draft.module(e.id());var style=app.themes().resolve(draft,m);var b=preview.bounds(e,draft,width,height,true);
                g.pose().pushMatrix();try{g.pose().translate((float)b.x(),(float)b.y()).scale((float)b.scale());e.render(new dev.hudinfo.theme.HudPainter(g,font,style,m.layout.opacity),true);}finally{g.pose().popMatrix();}
            });
        }
        VanillaPreview.draw(app.vanillaHud(),g,nativeConfig,null,false);
        }finally{g.pose().popMatrix();}
        g.centeredText(font,Component.translatable("hudinfo.preset.sample"),width/2,height-40,0xFFCAD5E2);
        super.extractRenderState(g,mx,my,delta);
    }
}
