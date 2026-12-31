package dev.hudinfo.menu;
import com.google.gson.*;import dev.hudinfo.config.HudConfig;import java.util.*;
/** Stable native semantic roles only. Unknown controls always retain native presentation. */
public final class MenuVisibility {
 public enum State { SHOW,HIDE,DISABLE }
 public static final Set<String> ROLES=Set.of("menu.singleplayer","menu.multiplayer","menu.online","menu.options","menu.quit","menu.returnToGame","gui.advancements","gui.stats","menu.sendFeedback","menu.reportBugs","menu.shareToLan","menu.returnToMenu","menu.disconnect","menu.playerReporting","native.friends");
 private MenuVisibility(){}
 public static boolean supports(String id){return "main_menu".equals(id)||"pause_menu".equals(id);}
 private static State read(JsonObject j,String key,State fallback){try{return j!=null&&j.has(key)?State.valueOf(j.get(key).getAsString()):fallback;}catch(RuntimeException e){return State.SHOW;}}
 public static boolean supportsRole(String id,String role){return supports(id)&&(ROLES.contains(role)||NativeMenus.knownRole(id,role));}
 public static State group(HudConfig c,String id){var m=c.modules.get(id);return read(m==null?null:m.settings,"visibilityDefault",State.SHOW);}
 public static State state(HudConfig c,String id,String role){if(!supports(id)||!supportsRole(id,role))return State.SHOW;return read(MenuOptions.button(c,id,role,false),"visibility",group(c,id));}
 public static State stateForSettings(String id,JsonObject settings,String role){if(!supports(id)||!supportsRole(id,role))return State.SHOW;var buttons=MenuOptions.child(settings,"buttons",false);return read(buttons==null?null:MenuOptions.child(buttons,role,false),"visibility",read(settings,"visibilityDefault",State.SHOW));}
 public static void validate(JsonObject settings,String id)throws java.io.IOException {if(!supports(id)||settings==null)return;check(settings,"visibilityDefault");var buttons=MenuOptions.child(settings,"buttons",false);if(buttons!=null)for(var e:buttons.entrySet())if(supportsRole(id,e.getKey())&&e.getValue().isJsonObject())check(e.getValue().getAsJsonObject(),"visibility");}
 private static void check(JsonObject j,String key)throws java.io.IOException{if(j.has(key)){var v=j.get(key);if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString()||!Arrays.stream(State.values()).anyMatch(s->s.name().equals(v.getAsString())))throw new java.io.IOException("Invalid menu visibility: "+key);}}
}
