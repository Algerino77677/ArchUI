package dev.hudinfo.config;

import com.google.gson.*;
import java.util.Set;

/** Bridges the existing v2 model and lossless JSON. Unknown fields remain inert data. */
public final class ConfigDocument {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> ROOT = Set.of("schemaVersion","enabled","showDemoHud","theme","customStyle","modules","uiStudio","vanillaHud","indicatorTheme","indicatorLayout");
    private static final Set<String> MODULE = Set.of("enabled","layout","themeOverride","styleOverride","settings","indicatorTheme","indicatorLayout","context");
    private static final Set<String> LAYOUT = Set.of("anchor","x","y","scale","fitSmallScreens","opacity","zIndex","group");
    private static final Set<String> STYLE = Set.of("background","text","accent","border","backgroundOpacity","textOpacity","indicatorOpacity","padding","textScale","borderWidth","textShadow");
    private static final java.util.List<String> LIST_SCREENS=java.util.List.of("multiplayer_screen","statistics_screen");
    private ConfigDocument() {}
    public static HudConfig read(JsonObject root) {
        // Gson can keep the input's JsonElement objects as mutable module settings.
        return readDetached(root.deepCopy());
    }

    static HudConfig copy(HudConfig config) {
        // write creates a fresh tree. It has no other reader and can go straight to the decoder.
        return readDetached(write(config));
    }

    private static HudConfig readDetached(JsonObject root) {
        HudConfig result = GSON.fromJson(root, HudConfig.class);
        // A sparse list module is initialized by Gson as a generic top-left HUD module.
        // Honor the same centered default as a fresh list. Any supplied layout belongs to the user.
        if(result.modules!=null && root.get("modules") instanceof JsonObject saved) {
            for(String id : LIST_SCREENS) {
                var module=result.modules.get(id);
                if(module!=null && saved.get(id) instanceof JsonObject raw && !raw.has("layout"))
                    module.layout=HudConfig.defaultMenu(id).layout;
            }
        }
        result.sourceDocument = root.deepCopy();
        return result;
    }
    public static JsonObject write(HudConfig config) {
        JsonObject known = GSON.toJsonTree(config).getAsJsonObject();
        // Preserve explicit nulls in this opaque extension: dropping an invalid field could turn
        // a fail-open entry into a valid Visible=false entry when copying/saving an editor draft.
        if(config.vanillaHud!=null)known.add("vanillaHud",config.vanillaHud.deepCopy());
        if(config.uiStudio!=null)known.add("uiStudio",config.uiStudio.deepCopy());
        JsonObject old = config.sourceDocument == null ? new JsonObject() : config.sourceDocument;
        JsonObject result = merge(old, known, ROOT);
        result.add("customStyle", merge(object(old,"customStyle"), object(known,"customStyle"), STYLE));
        JsonObject modules = object(known,"modules");
        JsonObject oldModules = object(old,"modules");
        for (var entry : modules.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject value = entry.getValue().getAsJsonObject(), previous = object(oldModules,entry.getKey());
            JsonObject merged = merge(previous,value,MODULE);
            if (value.has("layout")) merged.add("layout",merge(object(previous,"layout"),object(value,"layout"),LAYOUT));
            if (value.has("styleOverride")) merged.add("styleOverride",merge(object(previous,"styleOverride"),object(value,"styleOverride"),STYLE));
            result.getAsJsonObject("modules").add(entry.getKey(),merged);
        }
        return result;
    }
    private static JsonObject merge(JsonObject old,JsonObject known,Set<String> managed) {
        var result=old.deepCopy();managed.forEach(result::remove);
        known.entrySet().forEach(e->result.add(e.getKey(),e.getValue().deepCopy()));return result;
    }
    private static JsonObject object(JsonObject parent,String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }
    public static String text(HudConfig config) { return new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(write(config)); }
    /** Applying an older profile cannot erase fields introduced by an unavailable/newer component. */
    public static HudConfig retainUnknown(HudConfig previous,HudConfig next) {
        JsonObject old=write(previous),result=write(next);carry(old,result,ROOT);
        carryIndicators(old,result);
        var vanilla=dev.hudinfo.vanilla.VanillaOptions.retainUnknown(previous.vanillaHud,next.vanillaHud);
        if(!vanilla.isEmpty())result.add("vanillaHud",vanilla);
        carry(object(old,"customStyle"),object(result,"customStyle"),STYLE);
        var defaults=new HudConfig();defaults.validate();var templates=write(defaults).getAsJsonObject("modules");
        JsonObject oldModules=object(old,"modules"),newModules=object(result,"modules");
        for(var entry:oldModules.entrySet()){
            if(!entry.getValue().isJsonObject())continue;
            if(!newModules.has(entry.getKey())){newModules.add(entry.getKey(),entry.getValue().deepCopy());continue;}
            JsonObject a=entry.getValue().getAsJsonObject(),b=object(newModules,entry.getKey());carry(a,b,MODULE);
            carryIndicators(a,b);
            carrySection(a,b,"context",Set.of("rule","threshold","priority","optional"));
            carry(object(a,"layout"),object(b,"layout"),LAYOUT);
            if(b.has("styleOverride"))carry(object(a,"styleOverride"),object(b,"styleOverride"),STYLE);
            Set<String> settings=templates.has(entry.getKey())?object(templates.getAsJsonObject(entry.getKey()),"settings").keySet():Set.of();
            var inventorySchema=entry.getKey().equals("inventory_ui")?inventoryShape(object(templates.getAsJsonObject("inventory_ui"),"settings")):null;
            if(inventorySchema!=null)settings=inventorySchema.keySet();
            // Optional settings written by built-in widget profiles can be absent
            // from a new HudConfig. They still belong to the selected profile.
            Set<String> sparse = switch (entry.getKey()) {
                case "food_info" -> Set.of("forecastHand", dev.hudinfo.food.FoodMeter.SETTING);
                case "interaction_info" -> Set.of("showWorldOffers", "displayMode");
                case "equipment_armor" -> Set.of("panelLayout");
                case "effect_info" -> Set.of("harmfulOnly");
                default -> Set.of();
            };
            if (!sparse.isEmpty()) {
                settings = new java.util.HashSet<>(settings);
                settings.addAll(sparse);
            }
            if (entry.getKey().equals("item_tooltip"))settings=dev.hudinfo.tooltip.TooltipOptions.FIELDS.stream().map(f->f.key()).collect(java.util.stream.Collectors.toSet());
            if (entry.getKey().equals("block_info")){var known=new java.util.HashSet<>(dev.hudinfo.config.ContainerInfoOptions.FLAGS);known.addAll(dev.hudinfo.config.ContainerInfoOptions.CHOICES.keySet());known.addAll(dev.hudinfo.config.ContainerInfoOptions.NUMBERS.keySet());known.addAll(Set.of("displayMode","infoCardStyle","hiveInfo","sectionStats","sectionState","showUnavailable","sectionOrder","contextDemo","targetPlacement"));settings=known;}
            if (entry.getKey().equals("environment_info")) settings = Set.of("displayMode", "blockLight", "skyLight", "showCoordinates", "showDiagnostics");
            if(dev.hudinfo.menu.MenuOptions.isMenu(entry.getKey())){var known=new java.util.HashSet<>(dev.hudinfo.menu.MenuOptions.FIELDS.stream().filter(f->dev.hudinfo.menu.MenuOptions.supports(entry.getKey(),f)).map(dev.hudinfo.menu.MenuOptions.Field::key).toList());known.add("buttons");
                // Legacy loading presets wrote this known, currently unsupported layout leaf.
                // It must not survive Restore Previous as an opaque extension.
                if(entry.getKey().equals("loading_screen"))known.add("arrangement");settings=known;}
            carry(object(a,"settings"),object(b,"settings"),settings);
            if(dev.hudinfo.menu.MenuOptions.isMenu(entry.getKey())){var oldButtons=object(object(a,"settings"),"buttons");var newSettings=object(b,"settings");var newButtons=object(newSettings,"buttons");for(var role:oldButtons.keySet())carrySection(oldButtons,newButtons,role,Set.of("x","y","width","height","visibility"));if(!newButtons.isEmpty())newSettings.add("buttons",newButtons);}
            if(entry.getKey().equals("block_info")){
                var priorSettings=object(a,"settings");
                var nextSettings=object(b,"settings");
                carrySection(priorSettings,nextSettings,"infoCardStyle",new java.util.HashSet<>(dev.hudinfo.theme.InfoCardStyle.KEYS));
                carryTargetPlacement(priorSettings,nextSettings);
            }
            if(entry.getKey().equals("equipment_armor"))
                carrySection(object(a,"settings"),object(b,"settings"),"panelLayout",Set.of("layout","columns","allSlots","showEmpty","duplicates","reverse","order","format"));
            if(inventorySchema!=null)carryByShape(object(a,"settings"),object(b,"settings"),inventorySchema);
        }
        return read(result);
    }
    // Geometry and the shared switch belong to different profile sections. Restoring
    // an absent placement must not bring either one back from the outgoing profile.
    private static void carryTargetPlacement(JsonObject old, JsonObject next) {
        String key = "targetPlacement";
        JsonElement prior = old.get(key);
        if (prior == null) return;
        JsonElement replacement = next.get(key);
        if (!(prior instanceof JsonObject settings)) {
            if (replacement == null) next.add(key, prior.deepCopy());
            else if (!prior.equals(replacement)) throw new IllegalArgumentException("Opaque target placement");
            return;
        }
        Set<String> known = Set.of("shared", "anchor", "x", "y");
        if (replacement != null && !replacement.isJsonObject()) {
            if (!known.containsAll(settings.keySet())) throw new IllegalArgumentException("Opaque target placement");
            return;
        }
        carrySection(old, next, key, known);
    }

    /** Retain only unrecognized leaves. Known fields are replaced by the chosen profile, never merged. */
    private static void carryByShape(JsonObject old,JsonObject next,JsonObject shape){
        for(var e:old.entrySet()){
            if(!shape.has(e.getKey())){if(!next.has(e.getKey()))next.add(e.getKey(),e.getValue().deepCopy());}
            else if(e.getValue().isJsonObject()&&shape.get(e.getKey()).isJsonObject()){
                var target=object(next,e.getKey());
                carryByShape(e.getValue().getAsJsonObject(),target,shape.getAsJsonObject(e.getKey()));
                if(!target.isEmpty())next.add(e.getKey(),target);
            }
        }
    }
    private static JsonObject fields(String... keys){var shape=new JsonObject();for(String key:keys)shape.addProperty(key,true);return shape;}
    private static final class ScreenShape {
        static final JsonObject SCREEN=create();
        static final JsonObject CONTAINERS=containers();
        private static JsonObject create(){
            var shape=InventoryOptions.read(null).write(null);
            var studio=InventoryStudioOptions.read(null).write(null);
            var slots=NativeSlotOptions.read(null).write(null);
            var widgets=new JsonObject();for(String role:NativeWidgetOptions.ROLES)widgets.add(role,fields("enabled","anchor","relative","x","y","scale"));
            var panels=new JsonObject();for(var part:dev.hudinfo.inventory.studio.InventoryPart.values())panels.addProperty(part.key(),true);
            shape.add("inventoryStudio",studio);shape.add("nativeSlots",slots);shape.add("nativeWidgets",widgets);shape.add("panelThemes",panels);
            for(String key:new String[]{"themeOverride","opacity","panelScale"})shape.addProperty(key,true);
            var preview=ContainerPreviewOptions.read(null).write(null);
            preview.add("browser",fields("enabled","navigation","hover","pinned","order"));
            var browserLayout=new JsonObject();for(String role:new String[]{ContainerBrowserOptions.HOVER,ContainerBrowserOptions.PINNED})
                browserLayout.add(role,fields("enabled","anchor","x","y","width","height","scale","columns","cellSize","spacing"));
            preview.add("browserLayout",browserLayout);shape.add("containerPreview",preview);
            var presentation=fields("enabled","switchVisible","switchX","switchY","switchScale","backgroundType","background","border","borderWidth","backgroundOpacity","slotColor","inputColor","resultColor","progressStyle","titleAlign","tabPadding","inventoryMode","themeOverride","opacity");
            presentation.add("inventoryStudio",studio);presentation.add("grid",InventoryGridOptions.read(null).write(null));
            presentation.add("nativeWidgets",widgets);presentation.add("panelThemes",panels);
            shape.add("presentation",presentation);return shape;
        }
        private static JsonObject containers(){
            var result=new JsonObject();var groups=new JsonObject();
            for(var adapter:dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.all()){
                result.add(adapter.id(),SCREEN);groups.add(adapter.group(),SCREEN);
            }
            result.add("groups",groups);return result;
        }
    }
    private static JsonObject inventoryShape(JsonObject defaults){
        var shape=defaults.deepCopy();ScreenShape.SCREEN.entrySet().forEach(e->shape.add(e.getKey(),e.getValue()));
        shape.addProperty("nativeItemTooltips",true);
        shape.add("containerInteraction",ContainerInteractionOptions.read(null).write(null));
        shape.add("creative",ScreenShape.SCREEN);shape.add("containers",ScreenShape.CONTAINERS);return shape;
    }

    private static void carryIndicators(JsonObject old,JsonObject next){var managed=new java.util.HashSet<>(dev.hudinfo.studio.IndicatorStyle.THEME);managed.addAll(Set.of("tooltip","tooltipGroups","infoCardGroups","menuGroups"));carrySection(old,next,"indicatorTheme",managed);var a=object(old,"indicatorTheme");var b=object(next,"indicatorTheme");carrySection(a,b,"tooltip",dev.hudinfo.tooltip.TooltipOptions.THEME);var ga=object(a,"tooltipGroups");var gb=object(b,"tooltipGroups");carry(ga,gb,Set.of("0","1","2","3"));for(String id:java.util.List.of("0","1","2","3"))carrySection(ga,gb,id,dev.hudinfo.tooltip.TooltipOptions.THEME);if(!gb.isEmpty())b.add("tooltipGroups",gb);var ca=object(a,"infoCardGroups");var cb=object(b,"infoCardGroups");carry(ca,cb,Set.of("1","2","3"));for(String id:java.util.List.of("1","2","3"))carrySection(ca,cb,id,new java.util.HashSet<>(dev.hudinfo.theme.InfoCardStyle.KEYS));if(!cb.isEmpty())b.add("infoCardGroups",cb);var ma=object(a,"menuGroups");var mb=object(b,"menuGroups");carry(ma,mb,Set.of("1","2","3"));for(String id:java.util.List.of("1","2","3"))carrySection(ma,mb,id,dev.hudinfo.menu.MenuOptions.FIELDS.stream().filter(f->f.scope().equals("theme")).map(dev.hudinfo.menu.MenuOptions.Field::key).collect(java.util.stream.Collectors.toSet()));if(!mb.isEmpty())b.add("menuGroups",mb);if(!b.isEmpty())next.add("indicatorTheme",b);carrySection(old,next,"indicatorLayout",dev.hudinfo.studio.IndicatorStyle.LAYOUT);}
    private static void carrySection(JsonObject old,JsonObject next,String key,Set<String> known){var target=object(next,key);carry(object(old,key),target,known);if(!target.isEmpty())next.add(key,target);}
    private static void carry(JsonObject old,JsonObject next,Set<String> known){
        for(var e:old.entrySet())if(!known.contains(e.getKey())&&!next.has(e.getKey()))next.add(e.getKey(),e.getValue().deepCopy());
    }
}
