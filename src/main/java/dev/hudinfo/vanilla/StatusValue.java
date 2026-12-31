package dev.hudinfo.vanilla;

/** Detached local-player values. No player/world/render context or invented interpolation. */
public record StatusValue(double value,double maximum,double absorption,double toughness,boolean natural,String icon,boolean valid) {
    public static boolean finite(double value,double maximum){return Double.isFinite(value)&&Double.isFinite(maximum)&&value>=0&&maximum>0;}
    public double fraction(){return valid&&Double.isFinite(value)&&Double.isFinite(maximum)&&maximum>0?Math.clamp(value/maximum,0,1):Double.NaN;}
    public static StatusValue demo(VanillaPart p){return switch(p){
        case HEALTH->new StatusValue(18,20,8,0,true,"hud/heart/full",true);
        case ARMOR->new StatusValue(12,20,0,2,true,"hud/armor_full",true);
        case HUNGER->new StatusValue(14,20,0,0,true,"hud/food_full",true);
        case AIR->new StatusValue(120,300,0,0,true,"hud/air",true);
        case EXPERIENCE->new StatusValue(.45,1,0,0,true,"hud/experience_bar_progress",true);
        case LEVEL->new StatusValue(12,Double.NaN,0,0,true,"hud/experience_bar_progress",true);
        default->new StatusValue(0,0,0,0,false,"",false);
    };}
}
