package dev.hudinfo.config;
import com.google.gson.*;import dev.hudinfo.hud.Anchor;import java.util.*;
/** Optional common position in Block Info settings. Per-component positions remain untouched. */
public final class SharedTargetPlacement {
 public static final Set<String> IDS=Set.of("block_info","crop_info","entity_info","interaction_info");
 private static final Map<HudConfig,Cache> cache=new WeakHashMap<>();private record Cache(int signature,HudConfig.Layout layout){}
 private SharedTargetPlacement(){}
 private static JsonObject section(HudConfig c){var m=c.modules.get("block_info");return m!=null&&m.settings.get("targetPlacement") instanceof JsonObject j?j:null;}
 public static boolean editable(HudConfig c){var m=c.modules.get("block_info");var v=m==null?null:m.settings.get("targetPlacement");return v==null||v.isJsonObject();}
 public static boolean enabled(HudConfig c){var j=section(c);try{return j!=null&&j.get("shared").getAsBoolean();}catch(RuntimeException e){return false;}}
 public static boolean active(HudConfig c,String id){return id!=null&&IDS.contains(id)&&enabled(c);}
 public static HudConfig.Layout position(HudConfig c,String id){return active(c,id)?shared(c):c.module(id).layout;}
 public static HudConfig.Layout shared(HudConfig c){var j=section(c);int signature=j==null?0:j.hashCode();var old=cache.get(c);if(old!=null&&old.signature==signature)return old.layout;var l=new HudConfig.Layout();l.anchor=Anchor.TOP;l.x=0;l.y=.04;if(j!=null){try{l.anchor=Anchor.valueOf(j.get("anchor").getAsString());}catch(RuntimeException ignored){}l.x=number(j,"x",0);l.y=number(j,"y",.04);}cache.put(c,new Cache(signature,l));return l;}
 private static double number(JsonObject j,String key,double fallback){try{double v=j.get(key).getAsDouble();return Double.isFinite(v)?Math.clamp(v,-1,1):fallback;}catch(RuntimeException e){return fallback;}}
 private static JsonObject edit(HudConfig c){var settings=c.module("block_info").settings;var old=settings.get("targetPlacement");if(old!=null&&!old.isJsonObject())throw new IllegalStateException("Opaque target placement");if(old instanceof JsonObject j)return j;var j=new JsonObject();settings.add("targetPlacement",j);return j;}
 public static void enabled(HudConfig c,boolean value){edit(c).addProperty("shared",value);cache.remove(c);}
 public static void write(HudConfig c,HudConfig.Layout l){var j=edit(c);j.addProperty("anchor",l.anchor.name());j.addProperty("x",l.x);j.addProperty("y",l.y);cache.remove(c);}
}
