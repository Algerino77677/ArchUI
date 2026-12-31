package dev.hudinfo.config;

import com.google.gson.*;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.inventory.studio.*;
import java.util.*;

/** Additive Chest presentation preferences; legacy CUSTOM_GRID keeps its original meaning. */
public record ContainerPresentationOptions(boolean enabled,boolean switchVisible,double x,double y,double scale) {
    public static final String KEY="presentation";
    private static JsonObject section(JsonObject root){return root!=null&&root.has(KEY)&&root.get(KEY).isJsonObject()?root.getAsJsonObject(KEY):new JsonObject();}
    public static JsonObject edit(JsonObject root){var value=section(root);root.add(KEY,value);return value;}
    public static ContainerPresentationOptions read(JsonObject root){var j=section(root);return new ContainerPresentationOptions(bool(j,"enabled",false),bool(j,"switchVisible",true),number(j,"switchX",0,-1,1),number(j,"switchY",0,-1,1),number(j,"switchScale",1,.5,2));}
    public static boolean requiresTransaction(HudConfig previous,HudConfig incoming){var ps=previous.module("inventory_ui").settings;var ns=incoming.module("inventory_ui").settings;var pc=CreativeOptions.section(ps);var nc=CreativeOptions.section(ns);if((CreativeOptions.presentation(pc)||CreativeOptions.presentation(nc))&&!java.util.Objects.equals(pc,nc))return true;if((read(ps).enabled()||read(ns).enabled())&&!ps.equals(ns))return true;for(var descriptor:dev.hudinfo.inventory.container.ContainerPresentationDescriptor.all()){var old=ContainerScreenOptions.effective(ps,descriptor.id());var next=ContainerScreenOptions.effective(ns,descriptor.id());if((read(old).enabled()||read(next).enabled())&&!old.equals(next))return true;}return false;}
    private static boolean bool(JsonObject j,String key,boolean fallback){try{return j.has(key)?j.get(key).getAsBoolean():fallback;}catch(RuntimeException ex){return fallback;}}
    private static double number(JsonObject j,String key,double fallback,double min,double max){if(j==null||!j.has(key)||j.get(key).isJsonNull())return fallback;try{double n=j.get(key).getAsDouble();return Double.isFinite(n)?Math.clamp(n,min,max):fallback;}catch(RuntimeException ex){return fallback;}}
    public static boolean valid(JsonObject root){if(root==null||!root.has(KEY))return true;if(!root.get(KEY).isJsonObject())return false;var j=section(root);if(!CreativeOptions.valid(j))return false;
        for(String key:List.of("background","border","slotColor","inputColor","resultColor"))if(j.has(key)&&(!j.get(key).isJsonPrimitive()||!j.getAsJsonPrimitive(key).isString()||!j.get(key).getAsString().matches("[0-9a-fA-F]{6}")))return false;
        for(String key:List.of("borderWidth","backgroundOpacity"))if(j.has(key)){try{double n=j.get(key).getAsDouble();if(!j.getAsJsonPrimitive(key).isNumber()||!Double.isFinite(n)||n<0||n>(key.equals("borderWidth")?3:1))return false;}catch(RuntimeException invalid){return false;}}
        if(j.has("backgroundType")&&(!j.get("backgroundType").isJsonPrimitive()||!j.getAsJsonPrimitive("backgroundType").isString()||!List.of("SOLID","TRANSPARENT").contains(j.get("backgroundType").getAsString())))return false;
        if(j.has("progressStyle")&&(!j.get("progressStyle").isJsonPrimitive()||!j.getAsJsonPrimitive("progressStyle").isString()||!List.of("NATIVE","HORIZONTAL","VERTICAL","SEGMENTED","NUMERIC").contains(j.get("progressStyle").getAsString())))return false;
        if(j.has("titleAlign")&&(!j.get("titleAlign").isJsonPrimitive()||!j.getAsJsonPrimitive("titleAlign").isString()||!List.of("START","CENTER","END").contains(j.get("titleAlign").getAsString())))return false;for(String key:List.of("enabled","switchVisible"))if(j.has(key)&&(!j.get(key).isJsonPrimitive()||!j.getAsJsonPrimitive(key).isBoolean()))return false;for(String key:List.of("switchX","switchY","switchScale"))if(j.has(key)){try{double n=j.get(key).getAsDouble();double min=key.equals("switchScale")?.5:-1,max=key.equals("switchScale")?2:1;if(!j.getAsJsonPrimitive(key).isNumber()||!Double.isFinite(n)||n<min||n>max)return false;}catch(RuntimeException ex){return false;}}return true;}
    /** A single centered title is the anchor for a compact, fixed-size two-column composition. */
    public static InventoryStudioOptions defaults(){return defaults("storage_27");}
    public static InventoryStudioOptions defaults(String id){
        var map=new EnumMap<InventoryPart,InventoryStudioOptions.Panel>(InventoryPart.class);
        map.put(InventoryPart.COUNTER,new InventoryStudioOptions.Panel(Anchor.TOP,null,0,.03,392,32,1,4,true,10));
        map.put(InventoryPart.SEARCH,p(InventoryPart.COUNTER,0,1.25,188,24));map.put(InventoryPart.CATEGORIES,p(InventoryPart.SEARCH,0,4/3.,188,28));
        map.put(InventoryPart.GRID,p(InventoryPart.CATEGORIES,0,8/7.,188,110));map.put(InventoryPart.SORT,p(InventoryPart.GRID,0,1.1,188,24));
        map.put(InventoryPart.ITEM_INFO,p(InventoryPart.SORT,0,4/3.,188,44));map.put(InventoryPart.PREVIEW,p(InventoryPart.COUNTER,51/98.,1.25,188,80));
        map.put(InventoryPart.PINNED,p(InventoryPart.PREVIEW,0,1.1,188,100));
        if(!id.equals("storage_27")){
            var grid=map.get(InventoryPart.GRID);
            map.put(InventoryPart.GRID,new InventoryStudioOptions.Panel(grid.anchor(),grid.relative(),grid.x(),grid.y(),grid.width(),id.equals("storage_54")?164:110,grid.scale(),grid.padding(),true,grid.z()));
            var old=map.get(InventoryPart.ITEM_INFO);
            map.put(InventoryPart.ITEM_INFO,new InventoryStudioOptions.Panel(old.anchor(),old.relative(),old.x(),old.y(),old.width(),old.height(),old.scale(),old.padding(),false,old.z()));
        }
        return new InventoryStudioOptions(true,true,true,4,4,map);
    }
    public static JsonElement visual(JsonObject settings,String field,dev.hudinfo.theme.ThemeStyle inherited){
        var j=section(settings);if(j.has(field))return j.get(field).deepCopy();
        return switch(field){
            case "background"->new JsonPrimitive(inherited.background);case "border"->new JsonPrimitive(inherited.border);
            case "borderWidth"->new JsonPrimitive(inherited.borderWidth);case "backgroundOpacity"->new JsonPrimitive(inherited.backgroundOpacity);
            case "slotColor","inputColor","resultColor"->new JsonPrimitive(inherited.border);case "backgroundType"->new JsonPrimitive("SOLID");case "progressStyle"->new JsonPrimitive("NATIVE");case "titleAlign"->new JsonPrimitive("START");
            default->throw new IllegalArgumentException(field);
        };
    }
    public static dev.hudinfo.theme.ThemeStyle style(JsonObject settings,dev.hudinfo.theme.ThemeStyle inherited){
        var s=new dev.hudinfo.theme.ThemeStyle();s.background=visual(settings,"background",inherited).getAsString();
        s.border=visual(settings,"border",inherited).getAsString();s.borderWidth=visual(settings,"borderWidth",inherited).getAsInt();
        s.backgroundOpacity=visual(settings,"backgroundType",inherited).getAsString().equals("TRANSPARENT")?0:visual(settings,"backgroundOpacity",inherited).getAsDouble();
        s.text=inherited.text;s.accent=inherited.accent;s.padding=inherited.padding;s.textScale=inherited.textScale;
        s.textOpacity=inherited.textOpacity;s.indicatorOpacity=inherited.indicatorOpacity;s.textShadow=inherited.textShadow;s.validate();return s;
    }
    private static InventoryStudioOptions.Panel p(InventoryPart relative,double x,double y,int width,int height){return new InventoryStudioOptions.Panel(Anchor.TOP_LEFT,relative,x,y,width,height,1,4,true,10);}
}
