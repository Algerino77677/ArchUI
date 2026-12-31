package dev.hudinfo.config;

import com.google.gson.JsonObject;

public record FoodOptions(Mode mode, WorldMode worldMode, boolean showTooltip, boolean showMainHand, boolean showOffHand,
        boolean showHunger, boolean showSaturation, boolean showCurrent, boolean showPredicted,
        boolean showEffects, boolean showProbability, boolean showPreview, boolean showIcon, boolean showName,
        ForecastHand forecastHand) {
    public enum Mode { MINIMAL, COMPACT, DETAILED, CONTEXTUAL }
    public enum WorldMode { COMPACT, CONTEXTUAL, HIDDEN, DETAILED }
    public enum ForecastHand { AUTO, MAIN_HAND, OFF_HAND }
    public static final String[] TOGGLES={"showTooltip","showMainHand","showOffHand","showHunger","showSaturation","showCurrent","showPredicted","showEffects","showProbability","showPreview","showIcon","showName"};
    public static FoodOptions defaults() { return read(null); }
    public static FoodOptions read(JsonObject j) {
        Mode mode=Mode.COMPACT;
        try { mode=Mode.valueOf(j.get("displayMode").getAsString()); } catch(RuntimeException ignored) {}
        WorldMode worldMode=WorldMode.COMPACT;
        try { worldMode=WorldMode.valueOf(j.get("worldMode").getAsString()); } catch(RuntimeException ignored) {}
        ForecastHand forecastHand=ForecastHand.AUTO;
        try { forecastHand=ForecastHand.valueOf(j.get("forecastHand").getAsString()); } catch(RuntimeException ignored) {}
        return new FoodOptions(mode,worldMode,flag(j,0,true),flag(j,1,true),flag(j,2,false),flag(j,3,true),flag(j,4,true),
            flag(j,5,true),flag(j,6,true),flag(j,7,true),flag(j,8,true),flag(j,9,false),flag(j,10,true),flag(j,11,true),forecastHand);
    }
    private static boolean flag(JsonObject j,int i,boolean fallback) {
        return j!=null && j.has(TOGGLES[i]) && j.get(TOGGLES[i]).isJsonPrimitive() && j.getAsJsonPrimitive(TOGGLES[i]).isBoolean() ? j.get(TOGGLES[i]).getAsBoolean() : fallback;
    }
    public JsonObject write(JsonObject previous) {
        var j=previous==null?new JsonObject():previous.deepCopy();
        boolean[] flags={showTooltip,showMainHand,showOffHand,showHunger,showSaturation,showCurrent,showPredicted,showEffects,showProbability,showPreview,showIcon,showName};
        for(int i=0;i<flags.length;i++)j.addProperty(TOGGLES[i],flags[i]);j.addProperty("displayMode",mode.name());if(j.has("worldMode")||worldMode!=WorldMode.COMPACT)j.addProperty("worldMode",worldMode.name());
        if(j.has("forecastHand")||forecastHand!=ForecastHand.AUTO)j.addProperty("forecastHand",forecastHand.name());
        return j;
    }
}
