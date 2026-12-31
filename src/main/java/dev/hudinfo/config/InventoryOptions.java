package dev.hudinfo.config;

import com.google.gson.*;
import java.util.*;

/** Persisted view preferences only; never inventory operations. */
public record InventoryOptions(boolean categories, Direction direction, double iconScale, boolean search,
        boolean sorting, Sort sort, boolean count, Set<String> disabledCategories, Mode mode, boolean interactive, InventoryGridOptions grid) {
    public enum Mode { VANILLA_EXTENDED, CUSTOM_GRID, VANILLA }
    public enum Direction { HORIZONTAL, VERTICAL }
    public enum Sort { NAME, COUNT, TYPE, DURABILITY }
    public InventoryOptions { disabledCategories=Set.copyOf(disabledCategories); }
    public static InventoryOptions read(JsonObject j) {
        var disabled=new LinkedHashSet<String>();
        if(j!=null && j.has("disabledCategories") && j.get("disabledCategories").isJsonArray())
            for(var v:j.getAsJsonArray("disabledCategories"))if(disabled.size()<128 && v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && v.getAsString().matches("[a-z0-9_.:-]{1,96}"))disabled.add(v.getAsString());
        disabled.remove("all");
        return new InventoryOptions(flag(j,"showCategories",true),choice(j,"direction",Direction.HORIZONTAL),number(j,"iconScale",1,.75,1.5),
            flag(j,"enableSearch",true),flag(j,"enableSorting",true),choice(j,"sortingMode",Sort.NAME),flag(j,"showItemCount",true),disabled,
            choice(j,"inventoryMode",Mode.VANILLA_EXTENDED),flag(j,"interactiveSlots",false),InventoryGridOptions.read(gridJson(j)));
    }
    public InventoryOptions withMode(Mode mode) {
        return new InventoryOptions(categories, direction, iconScale, search, sorting, sort, count, disabledCategories, mode, interactive, grid);
    }
    private static JsonObject gridJson(JsonObject j){return j!=null && j.has("grid") && j.get("grid").isJsonObject()?j.getAsJsonObject("grid"):null;}
    private static boolean flag(JsonObject j,String key,boolean fallback){if(j==null||!j.has(key)||j.get(key).isJsonNull())return fallback;try{return j.getAsJsonPrimitive(key).isBoolean()?j.get(key).getAsBoolean():fallback;}catch(RuntimeException ex){return fallback;}}
    private static double number(JsonObject j,String key,double fallback,double min,double max){if(j==null||!j.has(key)||j.get(key).isJsonNull())return fallback;try{return j.getAsJsonPrimitive(key).isNumber()?HudConfig.clamp(j.get(key).getAsDouble(),min,max,fallback):fallback;}catch(RuntimeException ex){return fallback;}}
    private static <T extends Enum<T>> T choice(JsonObject j,String key,T fallback){if(j==null||!j.has(key)||j.get(key).isJsonNull())return fallback;try{return Enum.valueOf(fallback.getDeclaringClass(),j.get(key).getAsString());}catch(RuntimeException ex){return fallback;}}
    /** Scope is inventory item tooltip additions, independent of visual mode. */
    public static boolean nativeItemTooltips(JsonObject settings) {
        return dev.hudinfo.studio.IndicatorStyle.bool(settings, "nativeItemTooltips", false);
    }

    public JsonObject write(JsonObject previous){
        var j=previous==null?new JsonObject():previous.deepCopy();
        j.addProperty("showCategories",categories);j.addProperty("direction",direction.name());j.addProperty("iconScale",iconScale);
        j.addProperty("enableSearch",search);j.addProperty("enableSorting",sorting);j.addProperty("sortingMode",sort.name());j.addProperty("showItemCount",count);
        j.addProperty("inventoryMode",mode.name());j.addProperty("interactiveSlots",interactive);j.add("grid",grid.write(gridJson(previous)));
        var a=new JsonArray();disabledCategories.stream().sorted().forEach(a::add);j.add("disabledCategories",a);return j;
    }
}
