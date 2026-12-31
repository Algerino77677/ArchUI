package dev.hudinfo.config;
import com.google.gson.*;import java.util.*;
/** Additive sparse Browser preferences; session contents never enter configuration. */
public record KnownStorageOptions(boolean enabled,boolean detailed,boolean icons,boolean age,int rows,String layout,String order,String searchStyle,String entryStyle,String liveColor,String historyColor,String unavailableColor){
 public static final List<String> FLAGS=List.of("knownEnabled","knownDetailed","knownIcons","knownAge");
 public static final Map<String,List<String>> CHOICES=Map.of("knownLayout",List.of("SIDE","STACK"),"knownOrder",List.of("STATUS_FIRST","COUNTS_FIRST"),"knownSearchStyle",List.of("COMPACT","DETAILED"),"knownEntryStyle",List.of("CARD","PLAIN"));
 public static JsonObject values(JsonObject settings){return ContainerBrowserOptions.object(ContainerPreviewOptions.section(settings),"browser");}
 public static KnownStorageOptions read(JsonObject settings){var b=values(settings);var t=ContainerBrowserOptions.object(ContainerPreviewOptions.section(settings),"storageTheme");var l=ContainerBrowserOptions.object(ContainerPreviewOptions.section(settings),"storageLayout");return new KnownStorageOptions(flag(b,"knownEnabled",true),flag(b,"knownDetailed",false),flag(b,"knownIcons",true),flag(b,"knownAge",true),(int)number(l,"knownRows",6,2,12),choice(l,"knownLayout"),choice(b,"knownOrder"),choice(b,"knownSearchStyle"),choice(t,"knownEntryStyle"),color(t,"liveColor","7EE787"),color(t,"historyColor","FFD166"),color(t,"unavailableColor","AAAAAA"));}
 public static KnownStorageOptions read(JsonObject settings,dev.hudinfo.theme.ThemeStyle style){var o=read(settings);var t=ContainerBrowserOptions.object(ContainerPreviewOptions.section(settings),"storageTheme");return new KnownStorageOptions(o.enabled,o.detailed,o.icons,o.age,o.rows,o.layout,o.order,o.searchStyle,o.entryStyle,color(t,"liveColor",style.accent),color(t,"historyColor",style.text),color(t,"unavailableColor",style.text));}
 public static boolean flag(JsonObject j,String k,boolean d){try{return j.get(k).getAsBoolean();}catch(RuntimeException e){return d;}}
 public static int iconSize(JsonObject settings){return (int)number(ContainerBrowserOptions.object(ContainerPreviewOptions.section(settings),"storageLayout"),"knownIconSize",16,12,24);}
 private static double number(JsonObject j,String k,double d,double a,double b){try{return HudConfig.clamp(j.get(k).getAsDouble(),a,b,d);}catch(RuntimeException e){return d;}}
 public static String choice(JsonObject j,String k){var all=CHOICES.get(k);try{var v=j.get(k).getAsString();return all.contains(v)?v:all.getFirst();}catch(RuntimeException e){return all.getFirst();}}
 private static String color(JsonObject j,String k,String d){try{String s=j.get(k).getAsString();return s.matches("[0-9a-fA-F]{6}")?s:d;}catch(RuntimeException e){return d;}}
}
