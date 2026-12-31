package dev.hudinfo.config;

import com.google.gson.*;
import dev.hudinfo.hud.Anchor;
import java.util.*;

/** Optional geometry only. Native actions remain gated by the existing screen behavior. */
public final class NativeWidgetOptions {
    private NativeWidgetOptions(){}
    public enum Relative { SCREEN, SURFACE }
    public record Placement(boolean enabled,Anchor anchor,Relative relative,double x,double y,double scale){}
    public static final List<String> ROLES=List.of("surface","inputs","output","fuel","bottles","ingredient","catalog","player","armor","offhand","hotbar","trash","recipe_book");
    public static JsonObject section(JsonObject settings){return object(settings,"nativeWidgets");}
    private static JsonObject object(JsonObject j,String key){return j!=null&&j.has(key)&&j.get(key).isJsonObject()?j.getAsJsonObject(key):null;}
    public static Placement defaults(String role){return role.equals("recipe_book")?new Placement(false,Anchor.BOTTOM_LEFT,Relative.SCREEN,.31,0,.5):role.equals("surface")?new Placement(false,Anchor.CENTER,Relative.SCREEN,0,0,1):new Placement(false,Anchor.TOP_LEFT,Relative.SCREEN,role.equals("fuel")?.65:role.equals("output")?.55:role.equals("ingredient")?.47:role.equals("offhand")?.51:role.equals("trash")?.63:.35,role.equals("player")?.36:role.equals("hotbar")?.30:.02,1);}
    public static Placement read(JsonObject settings,String role){var d=defaults(role);var j=object(section(settings),role);if(j==null)return d;try{return new Placement(j.has("enabled")?j.get("enabled").getAsBoolean():d.enabled(),j.has("anchor")?Anchor.valueOf(j.get("anchor").getAsString()):d.anchor(),j.has("relative")?Relative.valueOf(j.get("relative").getAsString()):d.relative(),j.has("x")?j.get("x").getAsDouble():d.x(),j.has("y")?j.get("y").getAsDouble():d.y(),j.has("scale")?j.get("scale").getAsDouble():d.scale());}catch(RuntimeException ex){return d;}}
    public static JsonObject edit(JsonObject settings,String role){var root=section(settings);if(root==null){root=new JsonObject();settings.add("nativeWidgets",root);}var j=object(root,role);if(j==null){j=new JsonObject();root.add(role,j);}return j;}
    public static void reset(JsonObject settings,String role){var root=section(settings);if(root!=null)root.remove(role);}
    public static boolean valid(JsonElement value){if(value==null)return true;if(!value.isJsonObject())return false;var root=value.getAsJsonObject();try{for(String role:ROLES)if(root.has(role)){
        if(!root.get(role).isJsonObject())return false;var j=root.getAsJsonObject(role);
        if(j.has("enabled")&&(!j.get("enabled").isJsonPrimitive()||!j.getAsJsonPrimitive("enabled").isBoolean()))return false;
        for(String key:List.of("anchor","relative"))if(j.has(key)&&(!j.get(key).isJsonPrimitive()||!j.getAsJsonPrimitive(key).isString()))return false;
        if(j.has("anchor"))Anchor.valueOf(j.get("anchor").getAsString());if(j.has("relative"))Relative.valueOf(j.get("relative").getAsString());
        if((role.equals("surface")||role.equals("recipe_book"))&&j.has("relative")&&!j.get("relative").getAsString().equals("SCREEN"))return false;
        for(String key:List.of("x","y","scale"))if(j.has(key)){var n=j.getAsJsonPrimitive(key);double d=n.getAsDouble();if(!n.isNumber()||!Double.isFinite(d)||d<(key.equals("scale")?.5:-2)||d>2)return false;}
    }return true;}catch(RuntimeException ex){return false;}}
}
