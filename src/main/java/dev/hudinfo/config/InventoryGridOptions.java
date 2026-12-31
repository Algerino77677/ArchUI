package dev.hudinfo.config;

import com.google.gson.JsonObject;

/** Bounded screen-space layout; original menu slots never move. */
public record InventoryGridOptions(int cellSize,int columns,int spacing,int paddingX,int paddingY,
        Side side,double offsetX,double offsetY,int maximumHeight) {
    public enum Side { AUTO, LEFT, RIGHT }
    public static InventoryGridOptions read(JsonObject j){
        return new InventoryGridOptions(n(j,"cellSize",22,18,40),n(j,"columns",6,2,12),n(j,"spacing",2,0,12),
            n(j,"paddingX",4,4,24),n(j,"paddingY",4,4,24),side(j),d(j,"offsetX",1,0,1),d(j,"offsetY",.5,0,1),n(j,"maximumHeight",260,120,600));
    }
    private static Side side(JsonObject j){if(j==null||!j.has("side")||j.get("side").isJsonNull())return Side.AUTO;try{return Side.valueOf(j.get("side").getAsString());}catch(RuntimeException e){return Side.AUTO;}}
    private static int n(JsonObject j,String key,int value,int min,int max){return (int)d(j,key,value,min,max);}
    private static double d(JsonObject j,String key,double value,double min,double max){if(j==null||!j.has(key)||j.get(key).isJsonNull())return value;try{return j.getAsJsonPrimitive(key).isNumber()?HudConfig.clamp(j.get(key).getAsDouble(),min,max,value):value;}catch(RuntimeException e){return value;}}
    public JsonObject write(JsonObject previous){var j=previous==null?new JsonObject():previous.deepCopy();j.addProperty("cellSize",cellSize);j.addProperty("columns",columns);j.addProperty("spacing",spacing);j.addProperty("paddingX",paddingX);j.addProperty("paddingY",paddingY);j.addProperty("side",side.name());j.addProperty("offsetX",offsetX);j.addProperty("offsetY",offsetY);j.addProperty("maximumHeight",maximumHeight);return j;}
}
