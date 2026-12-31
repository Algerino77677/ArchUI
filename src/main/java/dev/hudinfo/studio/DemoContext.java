package dev.hudinfo.studio;

/** Demo filtering is editor-only and never becomes a gameplay visibility rule. */
public enum DemoContext {
    NORMAL, PROFILE, COMBAT, TOOLS, FOOD, CROPS, EFFECTS, ALL, TARGET, ENVIRONMENT;
    public boolean includes(String id){if(dev.hudinfo.widget.WidgetOptions.custom(id))return true;return switch(this){
        case ALL->true;
        case PROFILE->!id.startsWith("demo_");
        case NORMAL->id.equals("equipment_main_hand")||id.equals("equipment_armor")||id.equals("environment_info")||id.equals("block_info");
        case COMBAT->id.startsWith("equipment_")||id.equals("entity_info")||id.equals("effect_info");
        case TOOLS->id.equals("equipment_main_hand")||id.equals("equipment_off_hand");
        case FOOD->id.startsWith("food_");
        case CROPS->id.equals("crop_info");
        case EFFECTS->id.equals("effect_info");
        case TARGET->id.equals("entity_info")||id.equals("block_info")||id.equals("interaction_info");
        case ENVIRONMENT->id.equals("environment_info")||id.equals("block_info")||id.equals("crop_info");
    };}
    public DemoContext next(){return values()[(ordinal()+1)%values().length];}
    public static DemoContext forId(String id){for(var c:values())if(c.includes(id))return c;return ALL;}
}
