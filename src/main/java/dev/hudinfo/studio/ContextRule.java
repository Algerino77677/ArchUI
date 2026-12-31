package dev.hudinfo.studio;

import com.google.gson.*;
import java.util.*;

/** Finite predicates over client snapshots, never an expression interpreter. */
public record ContextRule(Rule rule,double threshold,Priority priority,boolean optional) {
    private static final Gson GSON=new Gson();
    public enum Rule { ALWAYS, HOLDING_ITEM, TARGET_ENTITY, TARGET_CROP, EFFECT_ACTIVE, HEALTH_BELOW, DURABILITY_BELOW, INVENTORY_OPEN }
    public enum Priority { SECONDARY, TARGET, WARNING, CRITICAL_DURABILITY, CRITICAL_HEALTH }
    public record Facts(boolean holding,boolean entity,boolean crop,boolean effect,Double health,Double durability,boolean inventory){}
    public static final ContextRule DEFAULT=new ContextRule(Rule.ALWAYS,25,Priority.SECONDARY,false);
    public static List<Rule> compatible(String id){
        if(dev.hudinfo.widget.WidgetOptions.custom(id))return List.of(Rule.values());
        if(id.startsWith("native."))return List.of(Rule.ALWAYS,Rule.HOLDING_ITEM,Rule.HEALTH_BELOW,Rule.DURABILITY_BELOW,Rule.EFFECT_ACTIVE,Rule.INVENTORY_OPEN);
        if(id.startsWith("equipment_")&&!id.equals("equipment_info"))return List.of(Rule.ALWAYS,Rule.HOLDING_ITEM,Rule.HEALTH_BELOW,Rule.DURABILITY_BELOW,Rule.INVENTORY_OPEN);
        if(id.equals("entity_info"))return List.of(Rule.ALWAYS,Rule.TARGET_ENTITY,Rule.HEALTH_BELOW);
        if(id.equals("block_info")||id.equals("environment_info"))return List.of(Rule.ALWAYS,Rule.HEALTH_BELOW);
        if(id.equals("crop_info"))return List.of(Rule.ALWAYS,Rule.TARGET_CROP,Rule.HEALTH_BELOW);
        if(id.equals("effect_info"))return List.of(Rule.ALWAYS,Rule.EFFECT_ACTIVE,Rule.HEALTH_BELOW,Rule.INVENTORY_OPEN);
        if(id.startsWith("food_"))return List.of(Rule.ALWAYS,Rule.HOLDING_ITEM,Rule.HEALTH_BELOW);
        return List.of(Rule.ALWAYS);
    }
    public static ContextRule read(JsonObject j,String id){var r=IndicatorStyle.en(j,"rule",Rule.ALWAYS);if(!compatible(id).contains(r))r=Rule.ALWAYS;return new ContextRule(r,IndicatorStyle.num(j,"threshold",25,0,100),IndicatorStyle.en(j,"priority",Priority.SECONDARY),IndicatorStyle.bool(j,"optional",id.equals("food_hunger_preview")));}
    public static JsonObject normalize(JsonObject j,String id){if(j==null)return null;var r=read(j,id);var normalized=GSON.toJsonTree(r).getAsJsonObject();var copy=j.deepCopy();for(String k:List.of("rule","threshold","priority","optional"))if(j.has(k))copy.add(k,normalized.get(k));return copy;}
    public boolean allows(Facts f){return switch(rule){case ALWAYS->true;case HOLDING_ITEM->f.holding;case TARGET_ENTITY->f.entity;case TARGET_CROP->f.crop;case EFFECT_ACTIVE->f.effect;case HEALTH_BELOW->below(f.health);case DURABILITY_BELOW->below(f.durability);case INVENTORY_OPEN->f.inventory;};}
    private boolean below(Double v){return v!=null&&Double.isFinite(v)&&v>=0&&v<=threshold;}
}
