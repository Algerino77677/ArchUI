package dev.hudinfo.config;

import com.google.gson.*;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.inventory.studio.InventoryPart;
import java.util.*;

/** Screen-local value data. Missing data preserves the Stage 6.3 layout until explicit editor Save. */
public record InventoryStudioOptions(boolean enabled,boolean snapGrid,boolean snapComponents,int step,int safeArea,Map<InventoryPart,Panel> panels) {
    public record Panel(Anchor anchor,InventoryPart relative,double x,double y,int width,int height,double scale,int padding,boolean visible,int z) {
        public Panel moved(double px,double py){return new Panel(anchor,relative,px,py,width,height,scale,padding,visible,z);}
        public Panel sized(int w,int h){return new Panel(anchor,relative,x,y,w,h,scale,padding,visible,z);}
        public Panel scaled(double s){return new Panel(anchor,relative,x,y,width,height,s,padding,visible,z);}
    }
    public InventoryStudioOptions {panels=Map.copyOf(panels);}
    public static JsonObject section(JsonObject j){return object(j,"inventoryStudio");}
    public static boolean validData(JsonObject j){return j==null||subset(j,read(j).write(j));}
    private static boolean subset(JsonObject input,JsonObject normalized){for(var e:input.entrySet()){var n=normalized.get(e.getKey());if(e.getValue().isJsonObject()&&n!=null&&n.isJsonObject()){if(!subset(e.getValue().getAsJsonObject(),n.getAsJsonObject()))return false;}else if(!Objects.equals(e.getValue(),n))return false;}return true;}
    private static JsonObject object(JsonObject j,String k){return j!=null&&j.has(k)&&j.get(k).isJsonObject()?j.getAsJsonObject(k):null;}
    public Panel panel(InventoryPart p){return panels.get(p);}
    public InventoryStudioOptions changed(InventoryPart p,Panel value){var map=new EnumMap<InventoryPart,Panel>(InventoryPart.class);map.putAll(panels);map.put(p,value);return new InventoryStudioOptions(true,snapGrid,snapComponents,step,safeArea,map);}
    public static Panel defaults(InventoryPart p){
        return switch(p){
            case SEARCH->new Panel(Anchor.TOP_LEFT,null,.0125,.07,180,24,1,4,true,10);
            case SORT->new Panel(Anchor.TOP_LEFT,null,.0125,.13,180,20,1,4,true,10);
            case CATEGORIES->new Panel(Anchor.TOP_LEFT,null,.0125,.18,180,28,1,4,true,10);
            case GRID->new Panel(Anchor.TOP_LEFT,null,.0125,.25,180,176,1,4,true,10);
            case COUNTER->new Panel(Anchor.TOP_LEFT,null,.0125,.63,180,20,1,4,true,20);
            case ITEM_INFO->new Panel(Anchor.TOP_LEFT,null,.0125,.69,180,54,1,4,true,20);
            case PREVIEW->new Panel(Anchor.TOP_RIGHT,null,-.0125,.01,180,132,1,4,true,30);
            case PINNED->new Panel(Anchor.TOP_RIGHT,null,-.0125,.01,180,144,1,4,true,30);
        };
    }
    public static InventoryStudioOptions read(JsonObject j){
        var panels=new EnumMap<InventoryPart,Panel>(InventoryPart.class);var raw=object(j,"panels");
        for(var id:InventoryPart.values()){var d=defaults(id);var p=object(raw,id.key());
            panels.put(id,new Panel(e(p,"anchor",d.anchor),e(p,"relative",(InventoryPart)null),n(p,"x",d.x,-2,2),n(p,"y",d.y,-2,2),(int)n(p,"width",d.width,id.minWidth,600),(int)n(p,"height",d.height,id.minHeight,600),n(p,"scale",1,.5,2),(int)n(p,"padding",4,0,16),b(p,"visible",true),(int)n(p,"z",d.z,0,100)));
        }
        return new InventoryStudioOptions(b(j,"enabled",false),b(j,"snapGrid",true),b(j,"snapComponents",true),(int)n(j,"step",4,1,32),(int)n(j,"safeArea",4,0,32),panels);
    }
    private static boolean b(JsonObject j,String k,boolean d){try{return j.getAsJsonPrimitive(k).isBoolean()?j.get(k).getAsBoolean():d;}catch(RuntimeException ex){return d;}}
    private static double n(JsonObject j,String k,double d,double min,double max){try{return j.getAsJsonPrimitive(k).isNumber()?HudConfig.clamp(j.get(k).getAsDouble(),min,max,d):d;}catch(RuntimeException ex){return d;}}
    @SuppressWarnings("unchecked") private static <T extends Enum<T>> T e(JsonObject j,String k,T d){try{return (T)Enum.valueOf(d==null?InventoryPart.class:(Class)d.getDeclaringClass(),j.get(k).getAsString());}catch(RuntimeException ex){return d;}}
    public JsonObject write(JsonObject previous){
        var j=previous==null?new JsonObject():previous.deepCopy();j.addProperty("enabled",enabled);j.addProperty("snapGrid",snapGrid);j.addProperty("snapComponents",snapComponents);j.addProperty("step",step);j.addProperty("safeArea",safeArea);
        var raw=object(j,"panels");if(raw==null)raw=new JsonObject();
        for(var id:InventoryPart.values()){var p=panel(id);var o=object(raw,id.key());if(o==null)o=new JsonObject();o.addProperty("anchor",p.anchor.name());o.addProperty("relative",p.relative==null?"SCREEN":p.relative.name());o.addProperty("x",p.x);o.addProperty("y",p.y);o.addProperty("width",p.width);o.addProperty("height",p.height);o.addProperty("scale",p.scale);o.addProperty("padding",p.padding);o.addProperty("visible",p.visible);o.addProperty("z",p.z);raw.add(id.key(),o);}j.add("panels",raw);return j;
    }
}
