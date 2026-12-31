package dev.hudinfo.config;

import com.google.gson.*;
import dev.hudinfo.inventory.studio.InventoryPart;
import java.util.*;

/** Optional, independent Creative preferences. Reading an old config never enables Creative UI. */
public final class CreativeOptions {
    private CreativeOptions(){}
    public static JsonObject section(JsonObject settings){return settings!=null&&settings.has("creative")&&settings.get("creative").isJsonObject()?settings.getAsJsonObject("creative"):null;}
    public static boolean presentation(JsonObject settings){try{return settings!=null&&settings.has("inventoryMode")&&"CUSTOM_GRID".equals(settings.get("inventoryMode").getAsString())&&ContainerPresentationOptions.read(settings).enabled();}catch(RuntimeException invalid){return false;}}
    public static double presentationNumber(JsonObject settings,String key,double fallback,double min,double max){var j=settings!=null&&settings.get("presentation") instanceof JsonObject p?p:null;try{return j==null||!j.has(key)?fallback:HudConfig.clamp(j.get(key).getAsDouble(),min,max,fallback);}catch(RuntimeException ex){return fallback;}}
    public static JsonElement visual(JsonObject settings,String key,dev.hudinfo.theme.ThemeStyle inherited){var p=settings!=null&&settings.get("presentation") instanceof JsonObject j?j:null;if(p!=null&&p.has(key))return p.get(key).deepCopy();return key.equals("resultColor")?new JsonPrimitive(inherited.accent):key.equals("tabPadding")?new JsonPrimitive(1):ContainerPresentationOptions.visual(settings,key,inherited);}
    public static boolean active(JsonObject settings){var j=section(settings);if(j==null||!j.has("inventoryMode"))return false;try{String mode=j.get("inventoryMode").getAsString();return mode.equals("CUSTOM_GRID")||mode.equals("VANILLA_EXTENDED");}catch(RuntimeException ex){return false;}}
    public static JsonObject edit(JsonObject settings){var j=section(settings);if(j==null){j=new JsonObject();j.addProperty("inventoryMode","VANILLA");settings.add("creative",j);}return j;}
    public static InventoryOptions read(JsonObject j){if(j==null||!j.has("inventoryMode")){j=j==null?new JsonObject():j.deepCopy();j.addProperty("inventoryMode","VANILLA");}if(!j.has("interactiveSlots")){j=j.deepCopy();j.addProperty("interactiveSlots",true);}return InventoryOptions.read(j);}
    public static InventoryStudioOptions studio(JsonObject j){
        var raw=InventoryStudioOptions.section(j);
        var o=InventoryStudioOptions.read(raw);var p=o.panel(InventoryPart.PINNED);
        return o.changed(InventoryPart.PINNED,new InventoryStudioOptions.Panel(p.anchor(),p.relative(),p.x(),p.y(),p.width(),p.height(),p.scale(),p.padding(),false,p.z()));
    }
    public static boolean valid(JsonElement value){
        if(value==null)return true;if(!value.isJsonObject())return false;var j=value.getAsJsonObject();
        if(!NativeWidgetOptions.valid(j.get("nativeWidgets")))return false;
        if(j.has("inventoryStudio")&&!j.get("inventoryStudio").isJsonObject())return false;
        if(!InventoryStudioOptions.validData(InventoryStudioOptions.section(j)))return false;
        var normalized=read(j).write(j);
        if(!unchanged(j,normalized))return false;
        if(j.has("themeOverride"))try{dev.hudinfo.theme.ThemeId.valueOf(j.get("themeOverride").getAsString());}catch(RuntimeException ex){return false;}
        if(j.has("opacity"))try{var n=j.getAsJsonPrimitive("opacity");if(!n.isNumber()||!Double.isFinite(n.getAsDouble())||n.getAsDouble()<.15||n.getAsDouble()>1)return false;}catch(RuntimeException ex){return false;}
        if(j.has("panelThemes"))try{for(var e:j.getAsJsonObject("panelThemes").entrySet())if(Arrays.stream(InventoryPart.values()).anyMatch(p->p.key().equals(e.getKey())))dev.hudinfo.theme.ThemeId.valueOf(e.getValue().getAsString());}catch(RuntimeException ex){return false;}
        return true;
    }
    private static boolean unchanged(JsonObject value,JsonObject normalized){for(var e:value.entrySet()){var n=normalized.get(e.getKey());if(e.getValue().isJsonObject()&&n!=null&&n.isJsonObject()){if(!unchanged(e.getValue().getAsJsonObject(),n.getAsJsonObject()))return false;}else if(!e.getValue().equals(n))return false;}return true;}
}
