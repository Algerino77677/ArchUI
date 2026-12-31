package dev.hudinfo.config;

import com.google.gson.JsonObject;

/** Independent of grid interaction. No persistent hover, cursor or server state. */
public record ContainerPreviewOptions(boolean enabled,boolean shulker,boolean bundle,boolean other,
        Mode mode,boolean counts,boolean capacity,boolean emptySlots,boolean totalCount,boolean tooltip,
        int maximumItems,int nestedDepth,double scale,double opacity,Trigger trigger) {
    public enum Mode { COMPACT, DETAILED }
    public enum Trigger { HOVER, SHIFT_HOVER }
    public static JsonObject section(JsonObject settings){return settings!=null && settings.has("containerPreview") && settings.get("containerPreview").isJsonObject()?settings.getAsJsonObject("containerPreview"):null;}
    public static ContainerPreviewOptions read(JsonObject j){return new ContainerPreviewOptions(b(j,"enabled",false),b(j,"shulker",true),b(j,"bundle",true),b(j,"other",true),e(j,"mode",Mode.COMPACT),b(j,"counts",true),b(j,"capacity",true),b(j,"emptySlots",true),b(j,"totalCount",true),b(j,"tooltip",true),(int)n(j,"maximumItems",54,1,128),(int)n(j,"nestedDepth",1,0,3),n(j,"scale",1,.5,2),n(j,"opacity",1,0,1),e(j,"trigger",Trigger.HOVER));}
    private static boolean b(JsonObject j,String k,boolean d){try{return j.getAsJsonPrimitive(k).isBoolean()?j.get(k).getAsBoolean():d;}catch(RuntimeException ex){return d;}}
    private static double n(JsonObject j,String k,double d,double min,double max){try{return j.getAsJsonPrimitive(k).isNumber()?HudConfig.clamp(j.get(k).getAsDouble(),min,max,d):d;}catch(RuntimeException ex){return d;}}
    private static <T extends Enum<T>> T e(JsonObject j,String k,T d){try{return Enum.valueOf(d.getDeclaringClass(),j.get(k).getAsString());}catch(RuntimeException ex){return d;}}
    public JsonObject write(JsonObject previous){var j=previous==null?new JsonObject():previous.deepCopy();j.addProperty("enabled",enabled);j.addProperty("shulker",shulker);j.addProperty("bundle",bundle);j.addProperty("other",other);j.addProperty("mode",mode.name());j.addProperty("counts",counts);j.addProperty("capacity",capacity);j.addProperty("emptySlots",emptySlots);j.addProperty("totalCount",totalCount);j.addProperty("tooltip",tooltip);j.addProperty("maximumItems",maximumItems);j.addProperty("nestedDepth",nestedDepth);j.addProperty("scale",scale);j.addProperty("opacity",opacity);j.addProperty("trigger",trigger.name());return j;}
}
