package dev.hudinfo.config;

import com.google.gson.JsonObject;

/** Persistent preferences only. A pinned source or pending operation is never serialized. */
public record ContainerInteractionOptions(boolean pinned, int pinKey, boolean actions, boolean preferVanilla,
        boolean closeOnChange, boolean showActions, double scale, double x, double y) {
    public static JsonObject section(JsonObject settings) {return settings!=null && settings.has("containerInteraction") && settings.get("containerInteraction").isJsonObject()?settings.getAsJsonObject("containerInteraction"):null;}
    public static ContainerInteractionOptions read(JsonObject j) {return new ContainerInteractionOptions(b(j,"pinned",true),pinKey(j),b(j,"actions",false),b(j,"preferVanilla",true),b(j,"closeOnChange",true),b(j,"showActions",true),n(j,"scale",1,.5,2),n(j,"x",0,0,1),n(j,"y",.3,0,1));}
    /** Serialized sentinel; native SDL key 0 was historically clamped in saved options. */
    public static final int UNBOUND_PIN = -1;

    public static int pinKey(JsonObject section) {
        double value = n(section, "pinKey", 19, -Double.MAX_VALUE, Double.MAX_VALUE);
        return value == UNBOUND_PIN ? UNBOUND_PIN : (int) HudConfig.clamp(value, 4, 512, 19);
    }

    private static boolean b(JsonObject j,String k,boolean d){try{return j.getAsJsonPrimitive(k).isBoolean()?j.get(k).getAsBoolean():d;}catch(RuntimeException ex){return d;}}
    private static double n(JsonObject j,String k,double d,double min,double max){try{return j.getAsJsonPrimitive(k).isNumber()?HudConfig.clamp(j.get(k).getAsDouble(),min,max,d):d;}catch(RuntimeException ex){return d;}}
    public JsonObject write(JsonObject old){var j=old==null?new JsonObject():old.deepCopy();j.addProperty("pinned",pinned);j.addProperty("pinKey",pinKey);j.addProperty("actions",actions);j.addProperty("preferVanilla",preferVanilla);j.addProperty("closeOnChange",closeOnChange);j.addProperty("showActions",showActions);j.addProperty("scale",scale);j.addProperty("x",x);j.addProperty("y",y);return j;}
}
