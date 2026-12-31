package dev.hudinfo.studio;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;

/** Declarative metadata only. Required resources must already be selected by the user. */
public final class StylePackage {
    private StylePackage(){}
    public static final Set<String> COMPONENTS=Set.of("game_hud","native_hud","information_modules","survival_inventory","creative_inventory","container_screens","container_preview","pinned_preview","bundle_interaction","native_inventory_slots");
    public static void validate(JsonElement value)throws IOException{
        if(value==null)return;if(!value.isJsonObject())throw new IOException("Invalid style package metadata");var j=value.getAsJsonObject();
        text(j,"author",96);text(j,"description",512);text(j,"version",32);
        if(j.has("minecraft")&&!text(j,"minecraft",32).equals("26.3"))throw new IOException("Style package requires another Minecraft version");
        var components=strings(j,"components",COMPONENTS.size(),96);if(components.isEmpty()||!COMPONENTS.containsAll(components))throw new IOException("Style package requires unsupported components");
        if(j.has("requiredResources"))strings(j,"requiredResources",32,128);
    }
    private static String text(JsonObject j,String key,int limit)throws IOException{
        var v=j.get(key);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())throw new IOException("Expected style text: "+key);
        var s=v.getAsString();if(s.isBlank()||s.length()>limit||s.codePoints().anyMatch(Character::isISOControl))throw new IOException("Invalid style text: "+key);return s;
    }
    private static Set<String> strings(JsonObject j,String key,int max,int length)throws IOException{
        var v=j.get(key);if(v==null||!v.isJsonArray()||v.getAsJsonArray().size()>max)throw new IOException("Invalid style list: "+key);
        var result=new LinkedHashSet<String>();for(var item:v.getAsJsonArray()){
            if(!item.isJsonPrimitive()||!item.getAsJsonPrimitive().isString())throw new IOException("Invalid style list entry");var s=item.getAsString();
            if(s.isBlank()||s.length()>length||s.codePoints().anyMatch(Character::isISOControl)||s.contains("://")||!result.add(s))throw new IOException("Invalid or duplicate style list entry");
        }return result;
    }
    public static void compatible(JsonElement value,Set<String> selectedResources)throws IOException{
        validate(value);if(value==null)return;var j=value.getAsJsonObject();if(j.has("requiredResources"))for(String id:strings(j,"requiredResources",32,128))if(!selectedResources.contains(id))throw new IOException("Style package requires selected resource: "+id);
    }
}
