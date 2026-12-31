package dev.hudinfo.theme;
import com.google.gson.JsonObject;
import dev.hudinfo.config.HudConfig;
/** Read-only interface tokens from the existing Studio library; no second store/schema. */
public record InterfacePalette(String background,String surface,String accent,String text,String muted,String line) {
 public static final InterfacePalette DEFAULT=new InterfacePalette("10131D","1B2030","9870E8","E8EAF2","B8BED2","3E455D");
 public static boolean configured(HudConfig config){return config.uiStudio instanceof JsonObject library&&library.get("menuAppearance") instanceof JsonObject;}
 public static InterfacePalette read(HudConfig config){
  if(!(config.uiStudio instanceof JsonObject library)||!(library.get("menuAppearance") instanceof JsonObject value))return DEFAULT;
  var p=DEFAULT;return new InterfacePalette(color(value,"background",p.background),color(value,"surface",p.surface),color(value,"accent",p.accent),color(value,"text",p.text),color(value,"muted",p.muted),color(value,"line",p.line));
 }
 private static String color(JsonObject value,String key,String fallback){try{var v=value.get(key);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())return fallback;String text=v.getAsString();return text.matches("[0-9A-Fa-f]{6}")?text.toUpperCase(java.util.Locale.ROOT):fallback;}catch(RuntimeException invalid){return fallback;}}
}
