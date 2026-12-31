package dev.hudinfo.studio;

import com.google.gson.*;
import dev.hudinfo.config.HudConfig;
import java.util.*;

/** Sparse, value-only overrides. Absence preserves the renderer used before Stage 7.3. */
public record IndicatorStyle(Mode mode, boolean vertical, boolean reverse, int width, int height,
        double backgroundOpacity, double fillOpacity, Border border, int thickness, int radius,
        String color, String warning, String critical, String textColor, Align textAlign, Align iconAlign,
        double textScale, int padding, int gap, int segments, boolean showText, boolean showIcon) {
    private static final Gson GSON = new Gson();
    private static final java.util.regex.Pattern RGB = java.util.regex.Pattern.compile("[0-9A-Fa-f]{6}");
    public enum Mode { LEGACY, HORIZONTAL, VERTICAL, SEGMENTED, NUMERIC, ICON_NUMERIC, CIRCULAR }
    public enum Border { NONE, SOLID, BEVELLED }
    public enum Align { START, CENTER, END }
    public static final Set<String> THEME=Set.of("mode","reverse","backgroundOpacity","fillOpacity","border","thickness","radius","color","warning","critical","textColor","textAlign","iconAlign","textScale","padding","gap","segments","showText","showIcon");
    public static final Set<String> LAYOUT=Set.of("width","height","vertical");
    public static final IndicatorStyle LEGACY=read(null,null,null,null);
    /** Explicit numeric text wins; AUTO retains severity and normal renderer colors. */
    public String valueTextColor(int severity,String normal) {
        return !textColor.equals("AUTO") ? textColor : severity >= 2 ? critical : severity == 1 ? warning : normal;
    }
    public String legacyColor(int severity,int explicitColors,String fallback){int bit=severity>=2?4:severity==1?2:1;return (explicitColors&bit)==0?fallback:severity>=2?critical:severity==1?warning:color;}
    private static final java.util.List<String> COLOR_KEYS=java.util.List.of("color","warning","critical");
    private static boolean explicitColor(JsonObject j,String key){var value=j==null?null:j.get(key);return value!=null&&value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString()&&value.getAsString().matches("[0-9a-fA-F]{6}");}
    public static int explicitColors(JsonObject global,JsonObject local){int bits=0,i=1;for(String key:COLOR_KEYS){if(explicitColor(global,key)||explicitColor(local,key))bits|=i;i<<=1;}return bits;}
    public boolean active(){return mode!=Mode.LEGACY;}
    public boolean bar(){return switch(mode){case HORIZONTAL,VERTICAL,SEGMENTED,CIRCULAR->true;default->false;};}
    public boolean upright(){return mode==Mode.VERTICAL || mode==Mode.SEGMENTED&&vertical;}
    public static boolean supported(String id){return id.startsWith("equipment_")&&!id.equals("equipment_info")||Set.of("entity_info","crop_info","effect_info").contains(id);}
    public static boolean icon(String id){return id.startsWith("equipment_")||id.equals("effect_info");}
    public static IndicatorStyle resolve(HudConfig config,String id){var m=config.module(id);var s=supported(id)?read(config.indicatorTheme,m.indicatorTheme,config.indicatorLayout,m.indicatorLayout):LEGACY;return s.mode==Mode.ICON_NUMERIC&&!icon(id)?s.withMode(Mode.NUMERIC):s;}
    public IndicatorStyle withMode(Mode value){return new IndicatorStyle(value,vertical,reverse,width,height,backgroundOpacity,fillOpacity,border,thickness,radius,color,warning,critical,textColor,textAlign,iconAlign,textScale,padding,gap,segments,showText,showIcon);}
    public static IndicatorStyle read(JsonObject globalTheme,JsonObject localTheme,JsonObject globalLayout,JsonObject localLayout){
        var t=merge(globalTheme,localTheme);var l=merge(globalLayout,localLayout);
        var mode=en(t,"mode",Mode.LEGACY);
        return new IndicatorStyle(mode,bool(l,"vertical",false),bool(t,"reverse",false),integer(l,"width",mode==Mode.VERTICAL?18:96,8,240),integer(l,"height",mode==Mode.VERTICAL?72:12,4,120),
            num(t,"backgroundOpacity",.35,0,1),num(t,"fillOpacity",1,0,1),en(t,"border",Border.SOLID),integer(t,"thickness",1,1,3),integer(t,"radius",0,0,12),
            color(t,"color","7EE787"),color(t,"warning","FFD166"),color(t,"critical","FF6868"),color(t,"textColor","AUTO"),en(t,"textAlign",Align.CENTER),en(t,"iconAlign",Align.START),num(t,"textScale",1,.5,2),integer(t,"padding",2,0,12),integer(t,"gap",3,0,12),integer(t,"segments",10,1,40),bool(t,"showText",true),bool(t,"showIcon",true));
    }
    public static JsonObject normalize(JsonObject source,boolean theme){
        if(source==null)return null;var s=read(theme?source:null,null,theme?null:source,null);var all=GSON.toJsonTree(s).getAsJsonObject();
        var out=source.deepCopy();for(String key:theme?THEME:LAYOUT)if(out.has(key))out.add(key,all.get(key));return out;
    }
    public static boolean hasLocalOverride(HudConfig config, String id, String key) {
        var module = config.modules.get(id);
        if (module == null) return false;
        JsonObject local = LAYOUT.contains(key) ? module.indicatorLayout : module.indicatorTheme;
        return localValue(local, key) != null;
    }

    private static JsonElement localValue(JsonObject local, String key) {
        return local == null ? null : local.get(key);
    }

    private static JsonObject merge(JsonObject global, JsonObject local) {
        var merged = global == null ? new JsonObject() : global.deepCopy();
        if (local != null) local.keySet().forEach(key -> merged.add(key, localValue(local, key)));
        return merged;
    }
    public static double num(JsonObject j,String k,double fallback,double min,double max){try{var v=j==null?null:j.get(k);return v!=null&&v.isJsonPrimitive()&&v.getAsJsonPrimitive().isNumber()?HudConfig.clamp(v.getAsDouble(),min,max,fallback):fallback;}catch(RuntimeException e){return fallback;}}
    public static int integer(JsonObject j,String k,int fallback,int min,int max){return (int)num(j,k,fallback,min,max);}
    public static boolean bool(JsonObject j,String k,boolean fallback){try{var v=j==null?null:j.get(k);return v!=null&&v.isJsonPrimitive()&&v.getAsJsonPrimitive().isBoolean()?v.getAsBoolean():fallback;}catch(RuntimeException e){return fallback;}}
    public static <E extends Enum<E>> E en(JsonObject j,String k,E fallback){if(j==null||!j.has(k))return fallback;try{return Enum.valueOf(fallback.getDeclaringClass(),j.get(k).getAsString());}catch(RuntimeException e){return fallback;}}
    private static String color(JsonObject j,String k,String fallback){if(j==null||!j.has(k))return fallback;try{String v=j.get(k).getAsString();return RGB.matcher(v).matches()?v.toUpperCase(Locale.ROOT):fallback;}catch(RuntimeException e){return fallback;}}
}
