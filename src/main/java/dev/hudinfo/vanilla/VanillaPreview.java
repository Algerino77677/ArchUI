package dev.hudinfo.vanilla;

import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.util.Map;

/** Editor-only samples, never used to replace gameplay values or draw a second gameplay HUD. */
public final class VanillaPreview {
    private static final Component NAME=Component.translatable("item.minecraft.diamond_sword");
    private static final Map<VanillaPart,Identifier> ICONS=Map.of(
        VanillaPart.HEALTH,sprite("heart/full"),VanillaPart.ARMOR,sprite("armor_full"),
        VanillaPart.HUNGER,sprite("food_full"),VanillaPart.AIR,sprite("air"),
        VanillaPart.HOTBAR,sprite("hotbar"),VanillaPart.EXPERIENCE,sprite("experience_bar_background"));
    private static final Identifier EMPTY_FOOD=sprite("food_empty");
    private static final Identifier SELECT=sprite("hotbar_selection"),XP=sprite("experience_bar_progress");
    private static Identifier sprite(String path){return Identifier.withDefaultNamespace("hud/"+path);}
    private VanillaPreview(){}
    public static VanillaGeometry.NativeBox source(VanillaHud hud,VanillaPart p,int w,int h){
        if(p==VanillaPart.ITEM_NAME){int size=Minecraft.getInstance().font.width(NAME)+4;return new VanillaGeometry.NativeBox((w-size)/2,h-61,size,13);}
        if(p==VanillaPart.LEVEL)return new VanillaGeometry.NativeBox(w/2-7,h-36,14,11);
        var box=hud.nativeBox(p,w,h);
        // The height registry reserves zero for an absent armor/air bar. Our demo still draws it,
        // so give that sample its normal row instead of covering the health/hunger sample.
        if(Minecraft.getInstance().getCameraEntity() instanceof net.minecraft.world.entity.player.Player){
            var layer=p==VanillaPart.ARMOR?net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.ARMOR_BAR:p==VanillaPart.AIR?net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.AIR_BAR:null;
            if(layer!=null&&net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry.getElementHeight(layer)==0)return new VanillaGeometry.NativeBox(box.x(),box.y()-10,box.width(),box.height());
        }
        return box;
    }
    private static boolean custom(VanillaHud hud, HudConfig config, VanillaPart part) {
        return StatusOptions.read(config,part).custom()
            && !(part == VanillaPart.HUNGER && hud.status().appleSkinForecast());
    }

    public static HudGeometry.Bounds bounds(VanillaHud hud,VanillaPart p,HudConfig config,int w,int h){return bounds(hud,p,config,w,h,true);}
    public static HudGeometry.Bounds bounds(VanillaHud hud,VanillaPart p,HudConfig config,int w,int h,boolean demo){
        if(p.contextual())return hud.panels().context().bounds(p,config,w,h,demo);if(p.tab())return hud.panels().tabs().bounds(p,config,w,h,demo);
        if(p.message())return hud.panels().messages().plan(p,config,w,h,demo).bounds();
        if(p.panel())return hud.panels().plan(p,config,w,h,true).bounds();
        if(custom(hud,config,p)){var actual=demo?null:hud.status().editorActualBounds(config,p,w,h);return actual!=null?actual:hud.status().previewBounds(config,p,w,h);}
        var o=VanillaOptions.read(config,p);
        if(p==VanillaPart.LEVEL&&(!o.enabled()||(Minecraft.getInstance().player!=null&&!hud.independentLevel()))){
            var group=VanillaOptions.read(config,VanillaPart.EXPERIENCE);
            var base=source(hud,VanillaPart.EXPERIENCE,w,h);var label=source(hud,p,w,h);
            if(group.enabled()){
                var b=VanillaGeometry.resolve(group,base,w,h);
                return new HudGeometry.Bounds(b.x()+(label.x()-base.x())*b.scale(),b.y()+(label.y()-base.y())*b.scale(),label.width()*b.scale(),label.height()*b.scale(),b.scale());
            }
            o=VanillaOptions.DEFAULT;
        }
        return VanillaGeometry.resolve(o.enabled()?o:VanillaOptions.DEFAULT,source(hud,p,w,h),w,h);
    }
    public static boolean replacedByComposition(HudConfig config,VanillaPart part){
        return (part==VanillaPart.HUNGER||part==VanillaPart.ARMOR||part==VanillaPart.AIR)
            &&config.enabled&&CharacterPanel.selected(config)&&StatusOptions.read(config,VanillaPart.HEALTH).custom()
            &&!PresentationVisibility.hidden(config,VanillaPart.HEALTH)&&CharacterPanel.includes(config,part);
    }
    public static void draw(VanillaHud hud,GuiGraphicsExtractor g,HudConfig config,VanillaPart selected){
        draw(hud,g,config,selected,true);
    }
    public static void draw(VanillaHud hud,GuiGraphicsExtractor g,HudConfig config,VanillaPart selected,boolean outlines){
        draw(hud,g,config,selected,outlines,p->true);
    }
    public static void draw(VanillaHud hud,GuiGraphicsExtractor g,HudConfig config,VanillaPart selected,boolean outlines,java.util.function.Predicate<VanillaPart> filter){
        var mc=Minecraft.getInstance();
        for(var p:VanillaPart.values()){
            if(!filter.test(p))continue;
            if(p.panel()){hud.panels().draw(g,p,config,true);continue;}
            if(replacedByComposition(config,p))continue;
            var box=source(hud,p,g.guiWidth(),g.guiHeight());var b=bounds(hud,p,config,g.guiWidth(),g.guiHeight());
            var o=VanillaOptions.read(config,p);int color=p==selected?0xFFFFD56A:0xAA91BBD8;
            if(!outlines&&o.enabled()&&!o.visible()&&!custom(hud,config,p))continue;
            if(outlines)g.outline((int)b.x(),(int)b.y(),(int)Math.ceil(b.width()),(int)Math.ceil(b.height()),color);
            if(custom(hud,config,p)){hud.status().preview(g,config,p);continue;}
            g.pose().pushMatrix();
            try{
                g.pose().translate((float)b.x(),(float)b.y());g.pose().scale((float)b.scale());
                switch(p){
                    case HOTBAR->{g.blitSprite(RenderPipelines.GUI_TEXTURED,ICONS.get(p),30,3,182,22);g.blitSprite(RenderPipelines.GUI_TEXTURED,SELECT,29,2,24,23);}
                    case ITEM_NAME->g.text(mc.font,NAME,2,2,0xFFFFFFFF);
                    case HUNGER->{
                        boolean forecast=dev.hudinfo.food.FoodMeter.enabled(config);
                        for(int i=0;i<10;i++){
                            int x=(9-i)*8;
                            g.blitSprite(RenderPipelines.GUI_TEXTURED,i<6?ICONS.get(p):EMPTY_FOOD,x,1,9,9);
                            if(forecast)dev.hudinfo.food.FoodMeter.previewCell(g,false,x,1,i,12,17);
                        }
                    }
                    case EFFECTS->{g.blitSprite(RenderPipelines.GUI_TEXTURED,net.minecraft.client.gui.Hud.getMobEffectSprite(net.minecraft.world.effect.MobEffects.SPEED),3,3,18,18);}
                    case LEVEL->g.text(mc.font,"12",1,1,0xFF80FF20);
                    case EXPERIENCE->{g.blitSprite(RenderPipelines.GUI_TEXTURED,ICONS.get(p),0,8,182,5);g.blitSprite(RenderPipelines.GUI_TEXTURED,XP,182,5,0,0,0,8,90,5);}
                    default->{var icon=ICONS.get(p);if(icon!=null)for(int i=0;i<10;i++)g.blitSprite(RenderPipelines.GUI_TEXTURED,icon,i*8,p==VanillaPart.HEALTH?2:1,9,9);}
                }
                if(o.enabled()&&!o.visible())g.fill(0,0,(int)box.width(),(int)box.height(),0x99000000);
            }finally{g.pose().popMatrix();}
        }
    }
}
