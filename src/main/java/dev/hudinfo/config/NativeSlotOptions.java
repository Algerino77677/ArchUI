package dev.hudinfo.config;

import com.google.gson.*;
import dev.hudinfo.hud.Anchor;
import java.util.*;

/** Optional layout data; old profiles never enable or materialize new areas by reading. */
public record NativeSlotOptions(Component armor,Component offhand,Component crafting,Component result,Component model,Component recipeButton) {
    public enum Part { ARMOR, OFFHAND, CRAFTING, RESULT, MODEL, RECIPE_BUTTON;
        public String key(){return name().toLowerCase(Locale.ROOT);}
        public String translationKey(){return "hudinfo.native_slots."+key();}
        public boolean linkable(){return this==RESULT||this==RECIPE_BUTTON;}
    }
    public record Component(boolean enabled,Anchor anchor,double x,double y,double scale,boolean horizontal,int gap,boolean hideEmpty,boolean followCrafting,int width,int height,boolean visible) {
        public Component(boolean enabled,Anchor anchor,double x,double y,double scale,boolean horizontal,int gap,boolean hideEmpty){this(enabled,anchor,x,y,scale,horizontal,gap,hideEmpty,false,49,70,true);}
        public Component moved(double x,double y){return new Component(true,anchor,x,y,scale,horizontal,gap,hideEmpty,followCrafting,width,height,visible);}
        public Component scaled(double s){return new Component(enabled,anchor,x,y,s,horizontal,gap,hideEmpty,followCrafting,width,height,visible);}
        public Component linked(boolean value){return new Component(enabled,anchor,x,y,scale,horizontal,gap,hideEmpty,value,width,height,visible);}
    }
    public NativeSlotOptions(Component armor,Component offhand){this(armor,offhand,defaults(Part.CRAFTING),defaults(Part.RESULT),defaults(Part.MODEL),defaults(Part.RECIPE_BUTTON));}
    public Component part(Part p){return switch(p){case ARMOR->armor;case OFFHAND->offhand;case CRAFTING->crafting;case RESULT->result;case MODEL->model;case RECIPE_BUTTON->recipeButton;};}
    public NativeSlotOptions changed(Part p,Component c){return new NativeSlotOptions(p==Part.ARMOR?c:armor,p==Part.OFFHAND?c:offhand,p==Part.CRAFTING?c:crafting,p==Part.RESULT?c:result,p==Part.MODEL?c:model,p==Part.RECIPE_BUTTON?c:recipeButton);}
    public boolean linked(Part p){return p.linkable()&&part(p).followCrafting()&&crafting.enabled();}
    public boolean effective(Part p){return part(p).enabled()||linked(p);}
    public double scale(Part p){return linked(p)?crafting.scale():part(p).scale();}
    public boolean requested(){for(var p:Part.values())if(effective(p))return true;return false;}
    public static Component defaults(Part p){return switch(p){
        case ARMOR,OFFHAND->new Component(false,Anchor.TOP,p==Part.ARMOR?-.075:.075,.14,1,false,0,false);
        case CRAFTING->new Component(false,Anchor.TOP,0,.025,1,false,0,false);
        case RESULT,RECIPE_BUTTON->new Component(false,Anchor.TOP,0,0,1,false,0,false,true,49,70,true);
        case MODEL->new Component(false,Anchor.TOP,0,.74,1,false,0,false);
    };}
    public static JsonObject section(JsonObject settings){return object(settings,"nativeSlots");}
    private static JsonObject object(JsonObject j,String key){return j!=null&&j.has(key)&&j.get(key).isJsonObject()?j.getAsJsonObject(key):null;}
    public static NativeSlotOptions read(JsonObject j){return new NativeSlotOptions(read(j,Part.ARMOR),read(j,Part.OFFHAND),read(j,Part.CRAFTING),read(j,Part.RESULT),read(j,Part.MODEL),read(j,Part.RECIPE_BUTTON));}
    private static Component read(JsonObject root,Part p){var j=object(root,p.key());var d=defaults(p);return new Component(b(j,"enabled",false),anchor(j),n(j,"x",d.x,-2,2),n(j,"y",d.y,-2,2),n(j,"scale",1,.5,2),p==Part.ARMOR&&b(j,"horizontal",false),(int)n(j,"gap",0,0,16),p==Part.OFFHAND&&b(j,"hideEmpty",false),p.linkable()&&b(j,"followCrafting",true),(int)n(j,"width",49,24,200),(int)n(j,"height",70,32,240),b(j,"visible",true));}
    private static Anchor anchor(JsonObject j){try{return Anchor.valueOf(j.get("anchor").getAsString());}catch(RuntimeException ex){return Anchor.TOP;}}
    private static boolean b(JsonObject j,String k,boolean d){try{return j.getAsJsonPrimitive(k).isBoolean()?j.get(k).getAsBoolean():d;}catch(RuntimeException ex){return d;}}
    private static double n(JsonObject j,String k,double d,double min,double max){try{return j.getAsJsonPrimitive(k).isNumber()?HudConfig.clamp(j.get(k).getAsDouble(),min,max,d):d;}catch(RuntimeException ex){return d;}}
    public JsonObject write(JsonObject previous){var j=previous==null?new JsonObject():previous.deepCopy();for(var p:Part.values()){var c=part(p);var o=object(j,p.key());if(o==null)o=new JsonObject();o.addProperty("enabled",c.enabled);o.addProperty("anchor",c.anchor.name());o.addProperty("x",c.x);o.addProperty("y",c.y);o.addProperty("scale",c.scale);if(p==Part.ARMOR)o.addProperty("horizontal",c.horizontal);if(p==Part.ARMOR||p==Part.CRAFTING)o.addProperty("gap",c.gap);if(p==Part.OFFHAND)o.addProperty("hideEmpty",c.hideEmpty);if(p.linkable())o.addProperty("followCrafting",c.followCrafting);if(p==Part.MODEL){o.addProperty("width",c.width);o.addProperty("height",c.height);o.addProperty("visible",c.visible);}j.add(p.key(),o);}return j;}
    public static boolean valid(JsonElement raw){if(raw==null)return true;if(!raw.isJsonObject())return false;var j=raw.getAsJsonObject();return subset(j,read(j).write(j));}
    private static boolean subset(JsonObject a,JsonObject b){for(var e:a.entrySet()){var n=b.get(e.getKey());if(e.getValue().isJsonObject()&&n!=null&&n.isJsonObject()){if(!subset(e.getValue().getAsJsonObject(),n.getAsJsonObject()))return false;}else if(!Objects.equals(e.getValue(),n))return false;}return true;}
}
