package dev.hudinfo.vanilla;

import com.google.gson.*;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.studio.IndicatorStyle;
import java.io.IOException;
import java.util.*;

/** Optional custom renderer policy; absence keeps the Stage 6.1 native adapter exactly as it was. */
public record StatusOptions(boolean custom,IndicatorStyle style,Visibility visibility,double warning,double critical,
        boolean saturationUnavailable,boolean toughness,double armorScale,boolean damageBlink,double opacity,int group) {
    public enum Visibility { NATIVE, ALWAYS, BELOW_WARNING }
    public static final Set<String> BEHAVIOR=Set.of("custom","followNativeHealth","visibility","warning","critical","saturationUnavailable","toughness","armorScale","damageBlink","rule","threshold");
    public static boolean supported(VanillaPart p){return p!=VanillaPart.EFFECTS&&!p.panel()&&p!=VanillaPart.HOTBAR&&p!=VanillaPart.ITEM_NAME;}
    public static boolean supported(VanillaPart p,IndicatorStyle.Mode m){return supported(p)&&(p!=VanillaPart.LEVEL||m==IndicatorStyle.Mode.NUMERIC||m==IndicatorStyle.Mode.ICON_NUMERIC||m==IndicatorStyle.Mode.LEGACY);}
    public static JsonObject section(HudConfig c,VanillaPart p){
        return c!=null&&c.vanillaHud instanceof JsonObject root ? child(child(root,p.id),"status") : null;
    }
    /** A renderer switch from the automatically placed vanilla bar keeps its native origin.
     * Authored profile compositions keep their existing geometry; manual positioning always wins. */
    public static void chooseCustom(HudConfig config,VanillaPart part,boolean enabled) {
        var behavior=edit(config,part,"behavior");
        if (part==VanillaPart.HEALTH) {
            if (!enabled) behavior.remove("followNativeHealth");
            else if (!IndicatorStyle.bool(behavior,"custom",false) && !VanillaOptions.read(config,part).positioned())
                behavior.addProperty("followNativeHealth",true);
        }
        behavior.addProperty("custom",enabled);
    }
    static boolean followsHealth(HudConfig config) {
        return IndicatorStyle.bool(child(section(config,VanillaPart.HEALTH),"behavior"),"followNativeHealth",false);
    }

    public static JsonObject edit(HudConfig c,VanillaPart p,String section){
        if(c.vanillaHud==null||!c.vanillaHud.isJsonObject())c.vanillaHud=new JsonObject();var root=c.vanillaHud.getAsJsonObject();
        if(!root.has(p.id)||!root.get(p.id).isJsonObject())root.add(p.id,new JsonObject());var entry=root.getAsJsonObject(p.id);
        if(!entry.has("status")||!entry.get("status").isJsonObject())entry.add("status",new JsonObject());var status=entry.getAsJsonObject("status");
        if(!status.has(section)||!status.get(section).isJsonObject())status.add(section,new JsonObject());return status.getAsJsonObject(section);
    }
    public static void reset(HudConfig c,VanillaPart p){if(section(c,p)!=null)c.vanillaHud.getAsJsonObject().getAsJsonObject(p.id).remove("status");}
    public static StatusOptions read(HudConfig c,VanillaPart p){
        var j=section(c,p);try{validate(j,p);}catch(IOException|RuntimeException ex){j=null;}
        JsonObject t=child(j,"theme"),l=child(j,"layout"),b=child(j,"behavior");
        var style=IndicatorStyle.read(c.indicatorTheme,t,c.indicatorLayout,l);
        if(style.mode()==IndicatorStyle.Mode.LEGACY)style=style.withMode(p==VanillaPart.LEVEL?IndicatorStyle.Mode.NUMERIC:IndicatorStyle.Mode.HORIZONTAL);
        if(!supported(p,style.mode()))style=style.withMode(IndicatorStyle.Mode.NUMERIC);
        return new StatusOptions(supported(p)&&IndicatorStyle.bool(b,"custom",false),style,IndicatorStyle.en(b,"visibility",Visibility.NATIVE),
            IndicatorStyle.num(b,"warning",30,0,100),IndicatorStyle.num(b,"critical",15,0,100),IndicatorStyle.bool(b,"saturationUnavailable",false),
            IndicatorStyle.bool(b,"toughness",false),IndicatorStyle.num(b,"armorScale",20,1,1024),IndicatorStyle.bool(b,"damageBlink",true),IndicatorStyle.num(t,"opacity",1,0,1),IndicatorStyle.integer(l,"group",0,0,3));
    }
    public static JsonObject child(JsonObject j,String key){return j!=null&&j.has(key)&&j.get(key).isJsonObject()?j.getAsJsonObject(key):null;}
    public static void validate(JsonElement value,VanillaPart part)throws IOException{
        if(value==null)return;if(!value.isJsonObject())throw new IOException("Invalid status renderer");var j=value.getAsJsonObject();
        for(String key:List.of("theme","layout","behavior","vital"))if(j.has(key)&&!j.get(key).isJsonObject())throw new IOException("Invalid status "+key);
        for(boolean theme:new boolean[]{true,false}){var s=child(j,theme?"theme":"layout");if(s!=null){var normalized=IndicatorStyle.normalize(s,theme);for(var key:theme?IndicatorStyle.THEME:IndicatorStyle.LAYOUT)if(s.has(key)&&!s.get(key).equals(normalized.get(key)))throw new IOException("Invalid indicator "+key);}}
        JsonObject t=child(j,"theme"),l=child(j,"layout"),b=child(j,"behavior");
        if(t!=null&&t.has("mode")&&!supported(part,IndicatorStyle.en(t,"mode",IndicatorStyle.Mode.LEGACY)))throw new IOException("Unsupported status style");
        number(t,"opacity",1,0,1);number(l,"group",0,0,3);if(l!=null&&l.has("group")&&l.get("group").getAsDouble()%1!=0)throw new IOException("Invalid group");
        for(String key:List.of("custom","followNativeHealth","saturationUnavailable","toughness","damageBlink"))if(b!=null&&b.has(key)&&(!b.get(key).isJsonPrimitive()||!b.getAsJsonPrimitive(key).isBoolean()))throw new IOException("Invalid "+key);
        if(b!=null&&b.has("visibility"))try{Visibility.valueOf(b.get("visibility").getAsString());}catch(RuntimeException ex){throw new IOException("Invalid visibility",ex);}
        if(b!=null&&b.has("rule")){var raw=b.get("rule");if(!raw.isJsonPrimitive()||!raw.getAsJsonPrimitive().isString()||!dev.hudinfo.studio.ContextRule.compatible("native."+part.id).stream().anyMatch(r->r.name().equals(raw.getAsString())))throw new IOException("Invalid native visibility rule");}number(b,"threshold",25,0,100);
        double low=number(b,"warning",30,0,100),critical=number(b,"critical",15,0,100);if(critical>low)throw new IOException("Critical exceeds warning");number(b,"armorScale",20,1,1024);
    }
    private static double number(JsonObject j,String key,double fallback,double min,double max)throws IOException{if(j==null||!j.has(key))return fallback;var v=j.get(key);if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IOException("Invalid "+key);double n=v.getAsDouble();if(!Double.isFinite(n)||n<min||n>max)throw new IOException("Invalid "+key);return n;}
    public int severity(VanillaPart part,double fraction) {
        if (part!=VanillaPart.EXPERIENCE) return severity(fraction);
        // XP arrives as a float. Compare with the same representable endpoints:
        // for instance, 121/220 arrives as 0.550000011920929 when widened to double.
        if (!Double.isFinite(fraction)) return 0;
        if (fraction <= (float)(critical / 100.0)) return 2;
        return fraction <= (float)(warning / 100.0) ? 1 : 0;
    }
    public int severity(double fraction) {
        if (!Double.isFinite(fraction)) return 0;
        // Compare on the same scale so inclusive thresholds also hold at e.g. 11/20.
        if (fraction <= critical / 100.0) return 2;
        return fraction <= warning / 100.0 ? 1 : 0;
    }
    public static JsonObject retainUnknown(JsonObject old,JsonObject next){return retainUnknown(old,next,null);}
    public static JsonObject retainUnknown(JsonObject old,JsonObject next,VanillaPart owner){
        var result=next==null?new JsonObject():next.deepCopy();if(old==null)return result;
        for(var e:old.entrySet()){String key=e.getKey();if(!Set.of("theme","layout","behavior","vital").contains(key)){if(!result.has(key))result.add(key,e.getValue().deepCopy());continue;}
            if(!e.getValue().isJsonObject())continue;var target=child(result,key);if(target==null)target=new JsonObject();
            for(var f:e.getValue().getAsJsonObject().entrySet()){boolean panelField=NativePanelOptions.fields(VanillaPart.BOSS_BAR).stream().anyMatch(v->v.scope().equals(key)&&v.key().equals(f.getKey()))||NativePanelOptions.fields(VanillaPart.SCOREBOARD).stream().anyMatch(v->v.scope().equals(key)&&v.key().equals(f.getKey()));panelField=panelField||(NativeMessages.known(key,f.getKey())||owner!=null&&owner.tab()&&NativeTabList.known(key,f.getKey())||owner!=null&&owner.contextual()&&NativeContextHud.known(owner,key,f.getKey()));boolean known=panelField|| (key.equals("vital")?VitalOptions.FIELDS.contains(f.getKey()):key.equals("behavior")?BEHAVIOR.contains(f.getKey()):key.equals("theme")?IndicatorStyle.THEME.contains(f.getKey())||f.getKey().equals("opacity"):IndicatorStyle.LAYOUT.contains(f.getKey())||f.getKey().equals("group"));if(!known&&!target.has(f.getKey()))target.add(f.getKey(),f.getValue().deepCopy());}if(!target.isEmpty())result.add(key,target);
        }return result;
    }
}
