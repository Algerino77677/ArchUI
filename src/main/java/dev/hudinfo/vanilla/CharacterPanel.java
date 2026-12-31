package dev.hudinfo.vanilla;

import com.google.gson.JsonObject;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.food.FoodMath;
import dev.hudinfo.studio.IndicatorPlan;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.theme.HudPainter;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** One native-health presentation, using the existing indicator and skin extractors. */
public record CharacterPanel(int width,int height,int padding,int gap,boolean portrait,boolean health,
                             boolean absorption,boolean secondary,boolean reverse,double hunger,
                             IndicatorPlan healthPlan,IndicatorPlan absorptionPlan,IndicatorPlan secondaryPlan,dev.hudinfo.theme.ThemeStyle groupStyle,VitalPlan absorptionRows,int absorptionSeverity,
                             Links links, Details details, Component armorLabel,Component airLabel,
                             int armorWidth,int detailHeight,boolean livePortrait) {
    /** Independent placement and renderer choices keep precedence over automatic grouping. */
    private static boolean linked(HudConfig config, VanillaPart part, StatusOptions options) {
        if (part != VanillaPart.HUNGER && part != VanillaPart.ARMOR && part != VanillaPart.AIR) return false;
        var data=VitalOptions.section(config,VanillaPart.HEALTH);
        if (!VitalOptions.flag(data,"secondary",true)) return false;
        var placement=VanillaOptions.read(config,part);
        if (placement.enabled() && placement.positioned() || options.custom()) return false;
        return switch(part) {
            case HUNGER -> !dev.hudinfo.food.FoodInfo.appleSkinForecastEnabled();
            case ARMOR -> VitalOptions.flag(data,"groupArmor",true);
            case AIR -> VitalOptions.flag(data,"groupAir",true);
            default -> false;
        };
    }

    public static boolean includes(HudConfig config, VanillaPart part) {
        return linked(config,part,StatusOptions.read(config,part)) && !PresentationVisibility.hidden(config,part);
    }
    public record Links(StatusOptions hungerPolicy,StatusOptions armor,StatusOptions air) {
        public boolean food(){return hungerPolicy!=null;}
        static Links read(HudConfig config) {
            var armor=StatusOptions.read(config,VanillaPart.ARMOR);
            var air=StatusOptions.read(config,VanillaPart.AIR);
            var hunger=StatusOptions.read(config,VanillaPart.HUNGER);
            return new Links(linked(config,VanillaPart.HUNGER,hunger)?hunger:null,
                linked(config,VanillaPart.ARMOR,armor)?armor:null,linked(config,VanillaPart.AIR,air)?air:null);
        }
        boolean hunger(HudConfig config){return food()&&!PresentationVisibility.hidden(config,VanillaPart.HUNGER);}
    }
    public record Details(double armor,int air) {
        private static final Details NONE = new Details(-1,-1);
        static Details read(Minecraft client,HudConfig config,Links links,boolean demo) {
            double armor=-1;int air=-1;
            if(links.armor()!=null&&!PresentationVisibility.hidden(config,VanillaPart.ARMOR)){
                var value=demo?StatusValue.demo(VanillaPart.ARMOR):StatusHud.read(client,VanillaPart.ARMOR,links.armor());
                if(value.valid()&&value.natural())armor=value.value();
            }
            if(links.air()!=null&&!PresentationVisibility.hidden(config,VanillaPart.AIR)){
                var value=demo?StatusValue.demo(VanillaPart.AIR):StatusHud.read(client,VanillaPart.AIR,links.air());
                if(value.valid()&&value.natural())air=(int)Math.ceil(100*value.fraction());
            }
            return armor<0&&air<0?NONE:new Details(armor,air);
        }
        boolean any(){return armor>=0||air>=0;}
    }
    public boolean owns(VanillaPart part) {
        return switch(part) {
            case HEALTH -> true;
            case HUNGER -> secondary;
            case ARMOR -> details.armor()>=0;
            case AIR -> details.air()>=0;
            default -> false;
        };
    }
    boolean current(Minecraft c,HudConfig config) {
        return (!secondary || hunger==c.player.getFoodData().getFoodLevel())
            && secondary==links.hunger(config) && details.equals(Details.read(c,config,links,false));
    }
    private static final net.minecraft.resources.Identifier SHIELD=net.minecraft.resources.Identifier.withDefaultNamespace("hud/armor_full");
    private static final net.minecraft.resources.Identifier BUBBLE=net.minecraft.resources.Identifier.withDefaultNamespace("hud/air");
    private void details(HudPainter painter,int x,int y) {
        if(armorLabel!=null){
            painter.sprite(SHIELD,x,y,10,10);
            painter.text(armorLabel,x+13,y+1,false);
            x+=armorWidth;
        }
        if(airLabel!=null){
            painter.sprite(BUBBLE,x,y,10,10);
            painter.text(airLabel,x+13,y+1,details.air()<=20);
        }
    }
    /** Draw only into the parent extractor after the text transaction committed.
     * InventoryScreen creates a detached native pose, including walking and crouching. */
    void liveAvatar(net.minecraft.client.gui.GuiGraphicsExtractor g) {
        var player=Minecraft.getInstance().player;
        if(player==null || !portrait || !livePortrait)return;
        var pose=g.pose();
        var a=pose.transformPosition(padding,padding,new org.joml.Vector2f());
        var b=pose.transformPosition(padding+36,padding+36,new org.joml.Vector2f());
        if(!a.isFinite()||!b.isFinite()||b.x<=a.x||b.y<=a.y||b.x<=0||b.y<=0||a.x>=g.guiWidth()||a.y>=g.guiHeight())return;
        pose.pushMatrix();
        try {
            pose.identity();
            net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(
                g,(int)a.x,(int)a.y,(int)Math.ceil(b.x),(int)Math.ceil(b.y),Math.max(1,(int)((b.y-a.y)*.45f)),
                .0625f,(a.x+b.x)*.5f,(a.y+b.y)*.5f,player);
        } finally {pose.popMatrix();}
    }

    public static boolean selected(HudConfig config) {
        return VitalOptions.flag(VitalOptions.section(config,VanillaPart.HEALTH),"portraitPanel",false);
    }
    public static CharacterPanel prepare(Minecraft client,HudConfig config,StatusValue value,boolean demo,dev.hudinfo.theme.ThemeStyle parent) {
        var data=VitalOptions.section(config,VanillaPart.HEALTH);
        boolean portrait=VitalOptions.flag(data,"portrait",true),health=VitalOptions.flag(data,"health",true);
        boolean absorption=VitalOptions.flag(data,"absorption",true)&&value.absorption()>0;
        var links=Links.read(config);
        boolean secondary=links.hunger(config);
        var details=Details.read(client,config,links,demo);
        var armorLabel=details.armor()<0?null:Component.literal(FoodMath.number(details.armor()));
        var airLabel=details.air()<0?null:Component.literal(details.air()+"%");
        var armorWidth=armorLabel==null?0:13+(int)Math.ceil(client.font.width(armorLabel)*parent.textScale)+(airLabel==null?0:10);
        var detailWidth=armorWidth+(airLabel==null?0:13+(int)Math.ceil(client.font.width(airLabel)*parent.textScale));
        int detailHeight=details.any()?Math.max(10,(int)Math.ceil(client.font.lineHeight*parent.textScale)+1):0;
        int padding=VitalOptions.integer(data,"padding",6,0,20),gap=VitalOptions.integer(data,"gap",4,0,20);
        boolean reverse=VitalOptions.flag(data,"reverseChildren",false);
        var status=StatusOptions.read(config,VanillaPart.HEALTH);
        var style=status.style();
        double hunger=demo?12:client.player.getFoodData().getFoodLevel();
        var hp=IndicatorPlan.prepare(style,client.font,Component.literal(FoodMath.number(value.value())+" / "+FoodMath.number(value.maximum())),200,100,false);
        var absorptionStyle=new JsonObject();absorptionStyle.addProperty("mode","NUMERIC");absorptionStyle.addProperty("color",color(data,"absorptionColor","FFD166"));
        var abs=IndicatorPlan.prepare(IndicatorStyle.read(config.indicatorTheme,absorptionStyle,config.indicatorLayout,null),client.font,
            Component.translatable("hudinfo.status.absorption",FoodMath.number(value.absorption())),200,100,false,false);
        var foodStyle=new JsonObject();foodStyle.addProperty("mode","HORIZONTAL");foodStyle.addProperty("color",color(data,"secondaryColor","E4B86C"));
        if(secondary){
            var palette=links.hungerPolicy().style();
            foodStyle.addProperty("warning",palette.warning());
            foodStyle.addProperty("critical",palette.critical());
        }
        var food=IndicatorPlan.prepare(IndicatorStyle.read(config.indicatorTheme,foodStyle,config.indicatorLayout,null),client.font,
            Component.translatable("hudinfo.vital.hunger_label",(int)hunger),200,100,false);
        int severity=StatusHud.absorptionSeverity(config,value.absorption());
        var rows=VitalOptions.en(data,"absorptionMode",VitalOptions.AbsorptionMode.FOLLOW)==VitalOptions.AbsorptionMode.ROWS
            ?VitalPlan.prepare(VitalOptions.read(config,VanillaPart.HEALTH).withMode(VitalOptions.Mode.FULL_ROWS),value.absorption(),Double.NaN,
                "hud/heart/absorbing_full",severity==2?style.critical():severity==1?style.warning():color(data,"absorptionColor","FFD166")):null;
        int absHeight=rows==null?abs.height:rows.height();
        int absWidth=rows==null?abs.width:rows.options().vertical()==VitalOptions.Align.CENTER?rows.width()+4+client.font.width(rows.label()):Math.max(rows.width(),client.font.width(rows.label()));
        int contentHeight=(details.any()?detailHeight+gap:0)+(health?hp.height+gap:0)+(absorption?absHeight+gap:0)+(secondary?food.height+gap:0);
        int contentWidth=Math.max(health?hp.width:0,Math.max(absorption?absWidth:0,secondary?food.width:0));
        contentWidth=Math.max(contentWidth,detailWidth);
        var group=new dev.hudinfo.theme.ThemeStyle();
        group.background=color(data,"backgroundColor",parent.background);
        group.border=color(data,"frameColor",parent.border);
        group.backgroundOpacity=VitalOptions.number(data,"backgroundOpacity",parent.backgroundOpacity,0,1);
        group.borderWidth=VitalOptions.flag(data,"groupFrame",true)?1:0;
        return new CharacterPanel(Math.max(1,padding*2+(portrait?36+gap:0)+contentWidth),
            Math.max(1,padding*2+Math.max(portrait?36:0,Math.max(0,contentHeight-gap))),padding,gap,portrait,health,absorption,secondary,reverse,hunger,hp,abs,food,group,rows,severity,links,details,armorLabel,airLabel,armorWidth,detailHeight,VitalOptions.flag(data,"livePortrait",false));
    }
    private int absorptionHeight(){return absorptionRows==null?absorptionPlan.height:absorptionRows.height();}
    private void absorption(HudPainter painter,int x,int y){if(absorptionRows==null)absorptionPlan.draw(painter,x,y,Double.NaN,absorptionSeverity,null);else absorptionRows.draw(painter,x,y);}
    public String childAt(double x,double y) {
        if(portrait&&x<padding+36)return "portrait";
        double row=y-padding;
        if(details.any() && (reverse?row<detailHeight:y>=height-padding-detailHeight))
            return armorLabel!=null&&x<padding+(portrait?36+gap:0)+armorWidth?"groupArmor":"groupAir";
        if(reverse&&details.any())row-=detailHeight+gap;
        if(reverse){
            if(secondary){if(row<secondaryPlan.height)return "secondary";row-=secondaryPlan.height+gap;}
            if(absorption){if(row<absorptionHeight())return "absorption";row-=absorptionHeight()+gap;}
        }
        if(health){if(row<healthPlan.height)return "health";row-=healthPlan.height+gap;}
        if(!reverse&&absorption){if(row<absorptionHeight())return "absorption";row-=absorptionHeight()+gap;}
        return secondary?"secondary":"health";
    }
    private static String color(JsonObject data,String key,String fallback) {
        try{var value=data.get(key).getAsString();return value.matches("[0-9A-Fa-f]{6}")?value:fallback;}
        catch(RuntimeException ex){return fallback;}
    }
    private void food(HudPainter painter,int x,int y,boolean demo) {
        var app=dev.hudinfo.HudInfoClient.instance();
        double forecast=demo?.8:app==null?Double.NaN:app.foodMeter().forecast(Minecraft.getInstance(),app.hudPreview().effective(app.configs()).config())/20.0;
        secondaryPlan.draw(painter,x,y,hunger/20,forecast,links.hungerPolicy().severity(hunger/20),null);
    }
    public void draw(HudPainter painter,StatusValue value,boolean demo,boolean model,int healthSeverity) {
        var client=Minecraft.getInstance();
        new HudPainter(painter.graphics(),painter.font(),groupStyle,painter.opacity()).panel(width,height);
        int x=padding+(portrait?36+gap:0),y=padding;
        if(portrait&&!model&&painter.opacity()>0) {
            if(client.player!=null)net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(painter.graphics(),client.player.getSkin(),padding,padding,36);
            else painter.text(Component.literal("?"),padding,padding,true);
        }
        if(reverse) {
            if(details.any()){details(painter,x,y);y+=detailHeight+gap;}
            if(secondary){food(painter,x,y,demo);y+=secondaryPlan.height+gap;}
            if(absorption){absorption(painter,x,y);y+=absorptionHeight()+gap;}
        }
        if(health){healthPlan.draw(painter,x,y,value.fraction(),healthSeverity,null);y+=healthPlan.height+gap;}
        if(!reverse) {
            if(absorption){absorption(painter,x,y);y+=absorptionHeight()+gap;}
            if(secondary){food(painter,x,y,demo);y+=secondaryPlan.height+gap;}
            if(details.any())details(painter,x,y);
        }
    }
}
