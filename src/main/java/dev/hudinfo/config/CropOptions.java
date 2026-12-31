package dev.hudinfo.config;

import com.google.gson.JsonObject;

public record CropOptions(Mode mode, double maximumDistance, double hideDelay, boolean showName,
        boolean showStage, boolean showPercentage, boolean showBar, boolean showMaturity,
        boolean showTime, boolean showConditions, boolean diagnostics,EstimateMode estimateMode,
        Integer assumedRandomTickSpeed,boolean showAssumptions) {
    public enum Mode { MINIMAL, COMPACT, DETAILED }
    public enum EstimateMode { STANDARD, CUSTOM, STRICT }
    public boolean conditionalEstimate(){return estimateMode!=EstimateMode.STRICT;}
    public Integer effectiveRandomTickSpeed(){return switch(estimateMode){case STANDARD->Integer.valueOf(3);case CUSTOM->assumedRandomTickSpeed;case STRICT->null;};}
    public static final String[] TOGGLES = {"showName", "showStage", "showPercentage", "showBar",
        "showMaturity", "showTime", "showConditions", "diagnostics"};
    public static CropOptions defaults() { return read(null); }
    public static CropOptions read(JsonObject json) {
        Mode mode = Mode.COMPACT;
        try { mode = Mode.valueOf(json.get("displayMode").getAsString()); } catch (RuntimeException ignored) {}
        return new CropOptions(mode, number(json,"maximumDistance",6,1,64), number(json,"hideDelay",0,0,3),
            flag(json,0,true),flag(json,1,true),flag(json,2,true),flag(json,3,true),flag(json,4,true),
            flag(json,5,true),flag(json,6,true),flag(json,7,false),estimateMode(json),assumedSpeed(json),flag(json,"showAssumptions",true));
    }
    private static EstimateMode estimateMode(JsonObject json){
        if(json!=null && json.has("estimateMode")){
            try{return EstimateMode.valueOf(json.get("estimateMode").getAsString());}catch(RuntimeException ignored){return EstimateMode.STRICT;}
        }
        // Preserve an explicit setting from the initial 5.2 draft; existing 5.1 files use the requested new default.
        if(json!=null && json.has("conditionalEstimate"))return flag(json,"conditionalEstimate",false)?EstimateMode.CUSTOM:EstimateMode.STRICT;
        return EstimateMode.STANDARD;
    }
    private static Integer assumedSpeed(JsonObject json){
        try { var value=json.getAsJsonPrimitive("assumedRandomTickSpeed");double number=value.getAsDouble();
            return value.isNumber() && Double.isFinite(number) && number>=0 && number<=4096 && number==Math.rint(number)?(int)number:null;
        }catch(RuntimeException ignored){return null;}
    }
    private static boolean flag(JsonObject json,int index,boolean fallback) {
        return flag(json,TOGGLES[index],fallback);
    }
    private static boolean flag(JsonObject json,String key,boolean fallback) {
        return json != null && json.has(key) && json.get(key).isJsonPrimitive() && json.getAsJsonPrimitive(key).isBoolean()
            ? json.get(key).getAsBoolean() : fallback;
    }
    private static double number(JsonObject json,String key,double fallback,double min,double max) {
        try {
            return json.getAsJsonPrimitive(key).isNumber() ? HudConfig.clamp(json.get(key).getAsDouble(),min,max,fallback) : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }
    public long delayMillis() { return Math.round(hideDelay * 1000); }
    public JsonObject write(JsonObject previous) {
        var json = previous == null ? new JsonObject() : previous.deepCopy();
        json.addProperty("displayMode",mode.name()); json.addProperty("maximumDistance",maximumDistance); json.addProperty("hideDelay",hideDelay);
        boolean[] flags = {showName,showStage,showPercentage,showBar,showMaturity,showTime,showConditions,diagnostics};
        for (int i=0;i<flags.length;i++) json.addProperty(TOGGLES[i],flags[i]);
        json.remove("conditionalEstimate");json.addProperty("estimateMode",estimateMode.name());json.addProperty("assumedRandomTickSpeed",assumedRandomTickSpeed);json.addProperty("showAssumptions",showAssumptions);
        return json;
    }
}
