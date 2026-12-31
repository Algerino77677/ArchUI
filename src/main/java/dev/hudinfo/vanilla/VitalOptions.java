package dev.hudinfo.vanilla;

import com.google.gson.JsonObject;
import dev.hudinfo.config.HudConfig;

/** Sparse, additive status layout. Attribute points are separate from item durability. */
public record VitalOptions(Mode mode, int rows, int columns, int threshold, int rowGap, int iconGap,
                           boolean upward, Align horizontal, Align vertical, Format format, double iconScale) {
    public static final java.util.Set<String> FIELDS=java.util.Set.of("mode","rows","columns","threshold","rowGap","iconGap","upward","horizontal","vertical","format","absorptionColor","secondaryColor","portraitPanel","portrait","livePortrait","groupArmor","groupAir","health","absorption","secondary","padding","gap","reverseChildren","iconScale","groupFrame","backgroundColor","frameColor","backgroundOpacity","absorptionMode","absorptionWarning","absorptionCritical");
    public enum Mode { STANDARD, FULL_ROWS, COMPRESSED, HYBRID, BAR, NUMERIC }
    public enum AbsorptionMode { FOLLOW, NUMERIC, ROWS }
    public VitalOptions withMode(Mode mode){return new VitalOptions(mode,rows,columns,threshold,rowGap,iconGap,upward,horizontal,vertical,format,iconScale);}
    public enum Align { START, CENTER, END }
    public enum Format { CURRENT, CURRENT_MAX, PERCENT }
    public static JsonObject section(HudConfig config, VanillaPart part) {
        return StatusOptions.child(StatusOptions.section(config,part),"vital");
    }
    public static JsonObject edit(HudConfig config, VanillaPart part) {
        return StatusOptions.edit(config,part,"vital");
    }
    public static VitalOptions read(HudConfig config, VanillaPart part) {
        var json=section(config,part);
        return new VitalOptions(en(json,"mode",Mode.STANDARD),integer(json,"rows",3,1,64),
            integer(json,"columns",10,1,40),integer(json,"threshold",5,1,64),
            integer(json,"rowGap",2,0,16),integer(json,"iconGap",0,0,16),
            flag(json,"upward",false),en(json,"horizontal",Align.START),en(json,"vertical",Align.END),
            en(json,"format",Format.CURRENT_MAX),number(json,"iconScale",1,.5,3));
    }
    public static <T extends Enum<T>> T en(JsonObject json,String key,T fallback) {
        if(json==null||!json.has(key))return fallback;
        try { return Enum.valueOf(fallback.getDeclaringClass(),json.get(key).getAsString()); }
        catch(RuntimeException ex) { return fallback; }
    }
    public static int integer(JsonObject json,String key,int fallback,int min,int max) {
        if(json==null||!json.has(key))return fallback;
        try { return Math.clamp(json.get(key).getAsInt(),min,max); }
        catch(RuntimeException ex) { return fallback; }
    }
    public static double number(JsonObject json,String key,double fallback,double min,double max) {
        if(json==null||!json.has(key))return fallback;
        try{double value=json.get(key).getAsDouble();return Double.isFinite(value)?Math.clamp(value,min,max):fallback;}
        catch(RuntimeException ex){return fallback;}
    }
    public static boolean flag(JsonObject json,String key,boolean fallback) {
        return json!=null && json.has(key) && json.get(key).isJsonPrimitive() && json.getAsJsonPrimitive(key).isBoolean()
            ? json.get(key).getAsBoolean():fallback;
    }
}
