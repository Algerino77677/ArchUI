package dev.hudinfo.theme;
import com.google.gson.*;import dev.hudinfo.config.*;import java.util.*;
/** Sparse leaves overlay the existing shared theme; no renderer or alternate effective-value model. */
public final class InfoCardStyle {
 public static final List<String> KEYS=List.of("background","text","accent","border","backgroundOpacity","textScale","padding","borderWidth","textShadow");private static final Gson GSON=new Gson();
 public static JsonObject section(HudConfig c,String scope,boolean create){if(scope.equals("LOCAL")){var m=c.modules.get("block_info");if(m==null&&!create)return null;var j=(m==null?c.module("block_info"):m).settings;return child(j,"infoCardStyle",create);}if(scope.equals("GROUP")){var module=c.modules.get("block_info");int group=module==null||module.layout.group==null?0:module.layout.group;if(group<=0)return null;if(c.indicatorTheme==null){if(!create)return null;c.indicatorTheme=new JsonObject();}var groups=child(c.indicatorTheme,"infoCardGroups",create);return groups==null?null:child(groups,Integer.toString(group),create);}return null;}
 private static JsonObject child(JsonObject j,String key,boolean create){if(j.has(key)&&j.get(key).isJsonObject())return j.getAsJsonObject(key);if(!create)return null;var value=new JsonObject();j.add(key,value);return value;}
 public static String source(HudConfig c,String key){for(String scope:List.of("LOCAL","GROUP")){var j=section(c,scope,false);if(j!=null&&j.has(key))return scope;}return "GLOBAL";}
 public static JsonElement value(HudConfig c,String scope,String key){var j=section(c,scope,false);if(j!=null&&j.has(key))return j.get(key);if(scope.equals("LOCAL")){var g=section(c,"GROUP",false);if(g!=null&&g.has(key))return g.get(key);}return GSON.toJsonTree(base(c,c.modules.getOrDefault("block_info",new HudConfig.Module()))).getAsJsonObject().get(key);}
 public static ThemeStyle base(HudConfig c,HudConfig.Module m){if(m.styleOverride!=null)return m.styleOverride;var id=m.themeOverride==null?c.theme:m.themeOverride;return switch(id){case VANILLA->ThemeStyle.vanilla();case MODERN->ThemeStyle.modern();case CUSTOM->c.customStyle;};}
 public static ThemeStyle resolve(HudConfig c,HudConfig.Module m,ThemeStyle base){var json=GSON.toJsonTree(base).getAsJsonObject();for(String scope:List.of("GROUP","LOCAL")){var j=section(c,scope,false);if(j!=null)for(String key:KEYS)if(j.has(key))json.add(key,j.get(key));}var style=GSON.fromJson(json,ThemeStyle.class);style.validate();return style;}
 private InfoCardStyle(){}
}
