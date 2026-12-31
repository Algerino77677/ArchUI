package dev.hudinfo.ui;
import dev.hudinfo.theme.InterfacePalette;import com.google.gson.*;import java.util.*;import dev.hudinfo.config.HudConfig;
/** Optional values in the existing Studio library. No widget theme or profile capsules are changed. */
final class StudioAppearance {
 static final List<String> PRESETS=java.util.stream.Stream.concat(dev.hudinfo.theme.ApprovedPalettes.ALL.stream().map(p->p.id().equals("dark")?"PURPLE":p.id().toUpperCase(Locale.ROOT)),java.util.stream.Stream.of("VANILLA","CUSTOM")).toList();
 static final List<String> FIELDS=List.of("background","surface","accent","text","muted","line");
 private static final List<InterfacePalette> COLORS=dev.hudinfo.theme.ApprovedPalettes.ALL.stream().map(dev.hudinfo.theme.ApprovedPalettes.Palette::resolved).toList();
 static net.minecraft.network.chat.Component[] labels(){return java.util.stream.Stream.concat(dev.hudinfo.theme.ApprovedPalettes.ALL.stream().map(p->net.minecraft.network.chat.Component.translatable(p.nameKey())),java.util.stream.Stream.of(net.minecraft.network.chat.Component.translatable("hudinfo.palette.vanilla.name"),net.minecraft.network.chat.Component.translatable("hudinfo.palette.custom.name"))).toArray(net.minecraft.network.chat.Component[]::new);}
 static InterfacePalette presetPalette(int index){return index<COLORS.size()?COLORS.get(index):InterfacePalette.DEFAULT;}
 static String get(InterfacePalette p,String key){return switch(key){case "background"->p.background();case "surface"->p.surface();case "accent"->p.accent();case "text"->p.text();case "muted"->p.muted();case "line"->p.line();default->throw new IllegalArgumentException(key);};}
 private static JsonObject object(JsonElement v){return v instanceof JsonObject o?o:null;}
 private static JsonObject library(HudConfig c){if(c.uiStudio==null||c.uiStudio.isJsonNull()){var j=new JsonObject();j.addProperty("schemaVersion",1);j.add("profiles",new JsonObject());c.uiStudio=j;}if(!(c.uiStudio instanceof JsonObject j))throw new IllegalStateException("Opaque Studio library");return j;}
 static boolean editable(HudConfig c){return c.uiStudio==null||c.uiStudio.isJsonNull()||c.uiStudio.isJsonObject();}
 private static JsonObject active(HudConfig c){var library=object(c.uiStudio);return library==null?null:object(library.get("menuAppearance"));}
 static InterfacePalette read(HudConfig c){return InterfacePalette.read(c);}
 private static JsonObject json(InterfacePalette p){var j=new JsonObject();for(String key:FIELDS)j.addProperty(key,get(p,key));return j;}
 static void preset(HudConfig c,int index){if(index!=21){library(c).remove("menuPaletteMode");library(c).remove("menuThemeName");}if(index==20){library(c).remove("menuAppearance");c.theme=dev.hudinfo.theme.ThemeId.VANILLA;}else if(index==21){library(c).add("menuAppearance",json(read(c)));c.theme=dev.hudinfo.theme.ThemeId.CUSTOM;library(c).addProperty("menuThemeName","Custom");library(c).addProperty("menuPaletteMode","CUSTOM");}else{library(c).add("menuAppearance",json(COLORS.get(index)));c.theme=dev.hudinfo.theme.ThemeId.CUSTOM;c.customStyle=dev.hudinfo.theme.ApprovedPalettes.ALL.get(index).style();}}
 static void color(HudConfig c,String key,String value){if(!FIELDS.contains(key)||!value.matches("[0-9A-Fa-f]{6}"))throw new IllegalArgumentException();var j=active(c);j=j==null?json(read(c)):j.deepCopy();j.addProperty(key,value.toUpperCase(Locale.ROOT));library(c).add("menuAppearance",j);}
 static List<String> saved(HudConfig c){var l=object(c.uiStudio);var j=l==null?null:object(l.get("menuThemes"));return j==null?List.of():j.keySet().stream().filter(k->object(j.get(k))!=null).sorted().limit(64).toList();}
 static void rename(HudConfig c,String name){if(name.length()>48)throw new IllegalArgumentException();library(c).addProperty("menuThemeName",name);}
 static int presetIndex(HudConfig c){var lib=object(c.uiStudio);if(lib!=null&&lib.has("menuPaletteMode")&&lib.get("menuPaletteMode").isJsonPrimitive()&&"CUSTOM".equals(lib.get("menuPaletteMode").getAsString())&&InterfacePalette.configured(c))return 21;if(c.theme==dev.hudinfo.theme.ThemeId.VANILLA&&!InterfacePalette.configured(c))return 20;int i=COLORS.indexOf(read(c));return i<0?21:i;}
 static void save(HudConfig c,String name){name=name.strip();if(name.isEmpty()||name.length()>48)throw new IllegalArgumentException("Theme name");var l=library(c);JsonObject all=object(l.get("menuThemes"));if(all==null){if(l.has("menuThemes"))throw new IllegalStateException("Opaque menu themes");all=new JsonObject();l.add("menuThemes",all);}if(all.size()>=64&&!all.has(name))throw new IllegalStateException("Theme limit");all.add(name,json(read(c)));l.addProperty("menuThemeName",name);}
 static String name(HudConfig c, LibraryScreen catalog) {
     var l = object(c.uiStudio);
     if (l != null && l.get("menuThemeName") instanceof JsonPrimitive name && name.isString())
         return name.getAsString();
     String applied = catalog == null ? null : catalog.appliedThemeName(c);
     if (applied == null) return labels()[presetIndex(c)].getString();
     return prefix(applied, 48);
 }
 static String prefix(String text, int limit) {
     if (text.length() <= limit) return text;
     int end = Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit;
     return text.substring(0, end);
 }
 static void select(HudConfig c,String name){var l=library(c);var all=object(l.get("menuThemes"));if(all==null||!(all.get(name) instanceof JsonObject j))throw new IllegalArgumentException();l.remove("menuPaletteMode");l.add("menuAppearance",j.deepCopy());l.addProperty("menuThemeName",name);}
}
