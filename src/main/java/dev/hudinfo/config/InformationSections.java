package dev.hudinfo.config;
import com.google.gson.JsonObject;import java.util.List;
/** Sparse leaves owned by existing Entity/Block settings. Reading never creates sections. */
public final class InformationSections {
 public static final List<String> TOGGLES=List.of("horseInfo","beeInfo","hiveInfo","sectionBasic","sectionHealth","sectionStats","sectionEquipment","sectionState","showUnavailable");
 public static final List<String> ORDERS=List.of("STATS_EQUIPMENT_STATE","STATE_STATS_EQUIPMENT","EQUIPMENT_STATE_STATS");
 public static final List<String> BLOCK_ORDERS=List.of("STATS_STATE","STATE_STATS");
 public static final List<String> ENTITY_DEMOS=List.of("HORSE","HORSE_PARTIAL","COMPARISON","BEE","COW","ZOMBIE","VILLAGER","IRON_GOLEM");public static final List<String> BLOCK_DEMOS=List.of("BLOCK","ORE_CORRECT_TOOL","ORE_WRONG_TOOL","FURNACE","LIVE_CHEST","LAST_KNOWN","UNKNOWN","NO_DATA","HIVE_EMPTY","HIVE_FULL","HIVE_UNKNOWN");
 private static final List<String> EXTRA=List.of("sectionOrder","contextDemo","displayMode","maximumDistance","hideDelay","extendedAttributes","showTargetEffects");
 public static int fingerprint(JsonObject v){int hash=1;for(String key:TOGGLES)hash=31*hash+leaf(v,key);for(String key:EXTRA)hash=31*hash+leaf(v,key);for(String key:EntityOptions.TOGGLES)hash=31*hash+leaf(v,key);return hash;}
 private static int leaf(JsonObject v,String key){var e=v==null?null:v.get(key);return e!=null&&e.isJsonPrimitive()?e.hashCode():0;}
 private final JsonObject values;public InformationSections(JsonObject v){values=v==null?new JsonObject():v;}
 public boolean flag(String key){try{return !values.has(key)||!values.get(key).isJsonPrimitive()||!values.getAsJsonPrimitive(key).isBoolean()||values.get(key).getAsBoolean();}catch(RuntimeException e){return true;}}
 public String choice(String key,List<String> choices){try{var v=values.get(key).getAsString();return choices.contains(v)?v:choices.getFirst();}catch(RuntimeException e){return choices.getFirst();}}
 public String order(boolean block){return choice("sectionOrder",block?BLOCK_ORDERS:ORDERS);}public String order(){return choice("sectionOrder",ORDERS);}public String demo(boolean block){return choice("contextDemo",block?BLOCK_DEMOS:ENTITY_DEMOS);}
}
