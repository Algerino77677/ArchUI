package dev.hudinfo.studio;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.theme.ThemeStyle;
import java.io.IOException;
import java.util.*;

/** Independent value-only capsules. Existing runtime layouts/renderers remain unchanged. */
public final class ProfileState {
    private final JsonObject data;
    private ProfileState(JsonObject data){this.data=data.deepCopy();}
    public JsonObject json(){return data.deepCopy();}
    public static ProfileState capture(HudConfig config){
        var raw=ConfigDocument.write(config);raw.remove("uiStudio");
        var theme=new JsonObject();theme.add("global",raw.remove("theme"));theme.add("customStyle",raw.remove("customStyle"));
        if(raw.has("indicatorTheme"))theme.add("indicators",raw.remove("indicatorTheme"));
        var localThemes=new JsonObject();var hud=new JsonObject();var modules=raw.remove("modules").getAsJsonObject();var creative=new JsonObject();var containers=new JsonObject();var screenBehavior=new JsonObject();
        for(var e:modules.entrySet()){
            var m=e.getValue().getAsJsonObject();var t=new JsonObject();
            for(String key:List.of("themeOverride","styleOverride","indicatorTheme"))if(m.has(key))t.add(key,m.remove(key));
            var l=m.remove("layout").getAsJsonObject();
            if(dev.hudinfo.menu.MenuOptions.isMenu(e.getKey())){var settings=m.getAsJsonObject("settings");for(String scope:List.of("theme","layout")){var capsule=new JsonObject();for(var field:dev.hudinfo.menu.MenuOptions.FIELDS)if(dev.hudinfo.menu.MenuOptions.supports(e.getKey(),field)&&field.scope().equals(scope)&&settings.has(field.key()))capsule.add(field.key(),settings.remove(field.key()));if(scope.equals("layout")&&settings.has("buttons"))capsule.add("buttons",settings.remove("buttons"));if(!capsule.isEmpty())(scope.equals("theme")?t:l).add("menu",capsule);}}

            if(e.getKey().equals("block_info")){var settings=m.getAsJsonObject("settings");if(settings.get("targetPlacement") instanceof JsonObject position){var geometry=new JsonObject();for(String key:List.of("anchor","x","y"))if(position.has(key))geometry.add(key,position.remove(key));if(!geometry.isEmpty())l.add("targetPlacement",geometry);if(position.isEmpty())settings.remove("targetPlacement");}if(settings.has("snapshotOpacity"))t.add("snapshotOpacity",settings.remove("snapshotOpacity"));if(settings.has("snapshotScale"))l.add("snapshotScale",settings.remove("snapshotScale"));if(settings.has("infoCardStyle"))t.add("infoCardStyle",settings.remove("infoCardStyle"));}
            if(e.getKey().equals("item_tooltip")){var settings=m.getAsJsonObject("settings");var tt=new JsonObject();var tl=new JsonObject();for(var key:dev.hudinfo.tooltip.TooltipOptions.THEME)if(settings.has(key))tt.add(key,settings.remove(key));for(var key:dev.hudinfo.tooltip.TooltipOptions.LAYOUT)if(settings.has(key))tl.add(key,settings.remove(key));if(!tt.isEmpty())t.add("tooltip",tt);if(!tl.isEmpty())l.add("tooltip",tl);}
if(m.has("indicatorLayout"))l.add("indicators",m.remove("indicatorLayout"));t.add("opacity",l.remove("opacity"));l.add("visible",m.remove("enabled"));
            if(e.getKey().equals("equipment_armor")){
                var panel=dev.hudinfo.vanilla.StatusOptions.child(m.getAsJsonObject("settings"),"panelLayout");
                if(panel!=null){var geometry=new JsonObject();for(String field:List.of("layout","columns","reverse","order"))if(panel.has(field))geometry.add(field,panel.remove(field));if(!geometry.isEmpty())l.add("equipmentPanel",geometry);if(panel.isEmpty())m.getAsJsonObject("settings").remove("panelLayout");}
            }
            if(e.getKey().equals("inventory_ui") && m.getAsJsonObject("settings").has("grid"))l.add("grid",m.getAsJsonObject("settings").remove("grid"));
            if(e.getKey().equals("inventory_ui") && m.getAsJsonObject("settings").has("nativeSlots"))l.add("nativeSlots",m.getAsJsonObject("settings").remove("nativeSlots"));
            if(e.getKey().equals("inventory_ui") && m.getAsJsonObject("settings").has("nativeWidgets"))l.add("nativeWidgets",m.getAsJsonObject("settings").remove("nativeWidgets"));
            if(e.getKey().equals("inventory_ui")){var p=ContainerInteractionOptions.section(m.getAsJsonObject("settings"));if(p!=null){var geometry=new JsonObject();for(String key:List.of("scale","x","y"))if(p.has(key))geometry.add(key,p.remove(key));l.add("pinnedPreview",geometry);}}
            if(e.getKey().equals("inventory_ui")){var p=ContainerPreviewOptions.section(m.getAsJsonObject("settings"));if(p!=null){var geometry=new JsonObject();for(String key:List.of("scale","browserLayout","storageLayout"))if(p.has(key))geometry.add(key,p.remove(key));l.add("containerPreview",geometry);if(p.has("opacity"))t.add("containerPreviewOpacity",p.remove("opacity"));if(p.has("storageTheme"))t.add("storageTheme",p.remove("storageTheme"));}}
            if(e.getKey().equals("inventory_ui")){var settings=m.getAsJsonObject("settings");if(settings.has("presentation"))l.add("presentation",settings.remove("presentation"));if(settings.has("inventoryStudio"))l.add("studio",settings.remove("inventoryStudio"));if(settings.has("inventoryMode"))l.add("mode",settings.remove("inventoryMode"));if(settings.has("panelThemes"))t.add("inventoryPanels",settings.remove("panelThemes"));}
            if(e.getKey().equals("inventory_ui")&&m.getAsJsonObject("settings").has("creative")){
                creative=m.getAsJsonObject("settings").remove("creative").getAsJsonObject();var cb=ScreenProfileSections.takeBehavior(creative);if(!cb.isEmpty())screenBehavior.add("creativeInventory",cb);var ct=ScreenProfileSections.takeTheme(creative);
                if(!ct.isEmpty())theme.add("creativeInventory",ct);
            }
            if(e.getKey().equals("inventory_ui")&&m.getAsJsonObject("settings").has("containers")){containers=m.getAsJsonObject("settings").remove("containers").getAsJsonObject();var cb=ScreenProfileSections.takeContainers(containers);if(!cb.isEmpty())screenBehavior.add("containerScreens",cb);var ct=dev.hudinfo.inventory.container.ContainerProfiles.takeTheme(containers);if(!ct.isEmpty())theme.add("containerScreens",ct);}
            localThemes.add(e.getKey(),t);hud.add(e.getKey(),l);
        }
        theme.add("components",localThemes);
        var screens=new JsonObject();if(hud.has("inventory_ui"))screens.add("inventory_ui",hud.remove("inventory_ui"));if(!creative.isEmpty())screens.add("creative_inventory",creative);if(!containers.isEmpty())screens.add("container_screens",containers);
        var layout=new JsonObject();layout.add("hud",hud);layout.add("screens",screens);layout.add("vanilla",raw.has("vanillaHud")?raw.remove("vanillaHud"):new JsonObject());
        if(raw.has("indicatorLayout"))layout.add("indicators",raw.remove("indicatorLayout"));
        var behavior=new JsonObject();behavior.add("enabled",raw.remove("enabled"));behavior.add("showDemoHud",raw.remove("showDemoHud"));raw.remove("schemaVersion");
        screenBehavior.entrySet().forEach(e->behavior.add(e.getKey(),e.getValue())); dev.hudinfo.vanilla.StatusProfiles.capture(layout.getAsJsonObject("vanilla"),theme,behavior);
        PointerProfiles.capture(layout.getAsJsonObject("vanilla"),theme,behavior);
        var result=new JsonObject();result.add("theme",theme);result.add("layout",layout);result.add("modules",modules);result.add("behavior",behavior);result.add("extensions",raw);
        return new ProfileState(result);
    }
    private static ProfileState parse(JsonObject value) throws IOException {
        return new ProfileState(BoundedJson.check(value,BoundedJson.PROFILE_BYTES));
    }
    public static ProfileState read(JsonObject value)throws IOException{
        var result = parse(value);
        result.materialize();
        return result;
    }
    static HudConfig checkedConfig(JsonObject value) throws IOException {
        return parse(value).materialize();
    }
    /** Known screen layouts are materialized; unknown screen/native areas remain opaque. */
    public HudConfig materialize()throws IOException{
        JsonObject theme=object(data,"theme"),layout=object(data,"layout"),modules=object(data,"modules"),behavior=object(data,"behavior");
        for(String key:List.of("creativeInventory","containerScreens")){if(behavior.has(key))ScreenProfileSections.validateScope(object(behavior,key),key.equals("containerScreens"),false);if(theme.has(key))ScreenProfileSections.validateScope(object(theme,key),key.equals("containerScreens"),true);}
        JsonObject hud=object(layout,"hud").deepCopy(),locals=object(theme,"components"),screens=object(layout,"screens");var vanilla=dev.hudinfo.vanilla.StatusProfiles.materialize(object(layout,"vanilla"),theme,behavior);dev.hudinfo.vanilla.VanillaOptions.validate(vanilla);
        PointerProfiles.restore(vanilla,theme,PointerOptions.THEME);
        PointerProfiles.restore(vanilla,behavior,PointerOptions.BEHAVIOR);
        if(screens.has("inventory_ui")){
            if(hud.has("inventory_ui"))throw new IOException("Duplicate InventoryUI layout");
            hud.add("inventory_ui",object(screens,"inventory_ui"));
        }
        if(modules.size()>128 || !hud.keySet().equals(modules.keySet()) || !locals.keySet().equals(modules.keySet()))throw new IOException("Incomplete component capsules");
        var raw=object(data,"extensions").deepCopy();
        for(String key:List.of("uiStudio","vanillaHud","schemaVersion","theme","customStyle","modules","enabled","showDemoHud","indicatorTheme","indicatorLayout"))if(raw.has(key))throw new IOException("Reserved extension key");
        if(!vanilla.isEmpty())raw.add("vanillaHud",vanilla.deepCopy());
        if(theme.has("indicators"))raw.add("indicatorTheme",object(theme,"indicators"));if(layout.has("indicators"))raw.add("indicatorLayout",object(layout,"indicators"));
        raw.addProperty("schemaVersion",HudConfig.VERSION);raw.add("theme",required(theme,"global"));raw.add("customStyle",object(theme,"customStyle"));
        raw.add("enabled",required(behavior,"enabled"));raw.add("showDemoHud",required(behavior,"showDemoHud"));
        var flattened=new JsonObject();
        for(var e:modules.entrySet()){
            if(!e.getKey().matches("[a-z0-9_.:-]{1,96}"))throw new IOException("Invalid component id");
            JsonObject m=object(modules,e.getKey()).deepCopy(),l=object(hud,e.getKey()).deepCopy(),t=object(locals,e.getKey());
            for(String key:List.of("layout","enabled","themeOverride","styleOverride","indicatorTheme","indicatorLayout"))if(m.has(key))throw new IOException("Reserved module field");
            if(dev.hudinfo.menu.MenuOptions.isMenu(e.getKey())){var settings=object(m,"settings");for(var capsule:List.of(t.has("menu")?object(t,"menu"):new JsonObject(),l.has("menu")?object(l,"menu"):new JsonObject()))for(var leaf:capsule.entrySet()){if(settings.has(leaf.getKey()))throw new IOException("Duplicate menu property");settings.add(leaf.getKey(),leaf.getValue().deepCopy());}l.remove("menu");}
            if(e.getKey().equals("block_info")&&l.has("targetPlacement")){var settings=object(m,"settings");JsonObject position=settings.get("targetPlacement") instanceof JsonObject j?j:new JsonObject();if(settings.has("targetPlacement")&&!settings.get("targetPlacement").isJsonObject())throw new IOException("Opaque target placement");for(var field:object(l,"targetPlacement").entrySet()){if(position.has(field.getKey()))throw new IOException("Duplicate target position");position.add(field.getKey(),field.getValue());}settings.add("targetPlacement",position);l.remove("targetPlacement");}
            if(e.getKey().equals("equipment_armor")&&l.has("equipmentPanel")){
                var settings=object(m,"settings");var panel=dev.hudinfo.vanilla.StatusOptions.child(settings,"panelLayout");
                if(panel==null){panel=new JsonObject();settings.add("panelLayout",panel);}
                for(var field:object(l,"equipmentPanel").entrySet()){if(panel.has(field.getKey()))throw new IOException("Duplicate equipment layout");panel.add(field.getKey(),field.getValue());}l.remove("equipmentPanel");
            }
            if(e.getKey().equals("inventory_ui") && l.has("grid")){if(object(m,"settings").has("grid"))throw new IOException("Duplicate grid layout");object(m,"settings").add("grid",l.remove("grid"));}
            if(e.getKey().equals("inventory_ui") && l.has("nativeSlots")){if(object(m,"settings").has("nativeSlots"))throw new IOException("Duplicate native slot layout");object(m,"settings").add("nativeSlots",l.remove("nativeSlots"));}
            if(e.getKey().equals("inventory_ui") && l.has("nativeWidgets")){if(object(m,"settings").has("nativeWidgets"))throw new IOException("Duplicate native widget layout");object(m,"settings").add("nativeWidgets",l.remove("nativeWidgets"));}
            if(e.getKey().equals("inventory_ui")&&l.has("pinnedPreview")){var p=ContainerInteractionOptions.section(object(m,"settings"));if(p==null){p=new JsonObject();object(m,"settings").add("containerInteraction",p);}var geometry=object(l,"pinnedPreview");for(String key:List.of("scale","x","y"))if(geometry.has(key)){if(p.has(key))throw new IOException("Duplicate pinned preview layout");p.add(key,geometry.get(key));}l.remove("pinnedPreview");}
            if(e.getKey().equals("inventory_ui")&&(l.has("containerPreview")||t.has("containerPreviewOpacity")||t.has("storageTheme"))){var p=ContainerPreviewOptions.section(object(m,"settings"));if(p==null){p=new JsonObject();object(m,"settings").add("containerPreview",p);}if(l.has("containerPreview")){var geometry=object(l,"containerPreview");for(String key:List.of("scale","browserLayout","storageLayout"))if(geometry.has(key)){if(p.has(key))throw new IOException("Duplicate container preview layout");p.add(key,geometry.get(key));}l.remove("containerPreview");}if(t.has("storageTheme")){if(p.has("storageTheme"))throw new IOException("Duplicate storage theme");p.add("storageTheme",t.get("storageTheme"));}if(t.has("containerPreviewOpacity")){if(p.has("opacity"))throw new IOException("Duplicate container preview opacity");p.add("opacity",t.get("containerPreviewOpacity"));}}
            if(e.getKey().equals("inventory_ui")){var settings=object(m,"settings");if(l.has("presentation")){if(settings.has("presentation"))throw new IOException("Duplicate Survival presentation");settings.add("presentation",l.remove("presentation"));}if(l.has("studio")){if(settings.has("inventoryStudio"))throw new IOException("Duplicate inventory studio");settings.add("inventoryStudio",l.remove("studio"));}if(l.has("mode")){if(settings.has("inventoryMode"))throw new IOException("Duplicate inventory mode");settings.add("inventoryMode",l.remove("mode"));}if(t.has("inventoryPanels")){if(settings.has("panelThemes"))throw new IOException("Duplicate panel themes");settings.add("panelThemes",t.get("inventoryPanels"));}}
            if(e.getKey().equals("inventory_ui")&&(screens.has("creative_inventory")||theme.has("creativeInventory")||behavior.has("creativeInventory"))){
                var settings=object(m,"settings");if(settings.has("creative"))throw new IOException("Duplicate Creative settings");
                var c=screens.has("creative_inventory")?object(screens,"creative_inventory").deepCopy():new JsonObject();
                if(theme.has("creativeInventory"))ScreenProfileSections.restore(c,object(theme,"creativeInventory"));
                if(behavior.has("creativeInventory"))ScreenProfileSections.restore(c,object(behavior,"creativeInventory")); settings.add("creative",c);
            }
            if(e.getKey().equals("inventory_ui")&&(screens.has("container_screens")||theme.has("containerScreens")||behavior.has("containerScreens"))){var settings=object(m,"settings");if(settings.has("containers"))throw new IOException("Duplicate container settings");var c=screens.has("container_screens")?object(screens,"container_screens").deepCopy():new JsonObject();dev.hudinfo.inventory.container.ContainerProfiles.restore(c,theme.has("containerScreens")?object(theme,"containerScreens"):new JsonObject());if(behavior.has("containerScreens"))ScreenProfileSections.restore(c,object(behavior,"containerScreens"));settings.add("containers",c);}
            if(e.getKey().equals("block_info")){if(t.has("snapshotOpacity"))object(m,"settings").add("snapshotOpacity",t.get("snapshotOpacity"));if(l.has("snapshotScale"))object(m,"settings").add("snapshotScale",l.remove("snapshotScale"));}
            if(e.getKey().equals("block_info")&&t.has("infoCardStyle"))object(m,"settings").add("infoCardStyle",t.get("infoCardStyle"));
            if(e.getKey().equals("item_tooltip")){var settings=object(m,"settings");for(var section:List.of(t.has("tooltip")?object(t,"tooltip"):new JsonObject(),l.has("tooltip")?object(l,"tooltip"):new JsonObject()))for(var leaf:section.entrySet()){if(settings.has(leaf.getKey()))throw new IOException("Duplicate tooltip property");settings.add(leaf.getKey(),leaf.getValue());}l.remove("tooltip");}
            if(l.has("indicators"))m.add("indicatorLayout",l.remove("indicators"));
            m.add("enabled",required(l,"visible"));l.remove("visible");l.add("opacity",required(t,"opacity"));m.add("layout",l);
            for(String key:List.of("themeOverride","styleOverride","indicatorTheme"))if(t.has(key))m.add(key,t.get(key));
            object(m,"settings");flattened.add(e.getKey(),m);
        }
        raw.add("modules",flattened);return validateConfig(raw);
    }
    /** Full widget recipes retain components not mentioned by the recipe, then retain the current theme.
     * Partial-scope compatibility remains strict; no unknown capsule is interpreted or discarded. */
    public ProfileState forFullApply(ProfileState current)throws IOException {
        var recipe=composition();var live=current.composition();
        var modules=object(recipe,"modules");
        var supplied = Set.copyOf(modules.keySet());
        for(var entry:object(live,"modules").entrySet())if(!modules.has(entry.getKey())){
            String id=entry.getKey();modules.add(id,entry.getValue().deepCopy());
            object(object(recipe,"theme"),"components").add(id,required(object(object(live,"theme"),"components"),id).deepCopy());
            String area=id.equals("inventory_ui")?"screens":"hud";
            object(object(recipe,"layout"),area).add(id,required(object(object(live,"layout"),area),id).deepCopy());
        }
        // New external instances are never enabled by a recipe which did not explicitly own them.
        for(var entry:object(live,"modules").entrySet())if(dev.hudinfo.widget.WidgetOptions.custom(entry.getKey())){
            var oldLayout=object(object(object(live,"layout"),"hud"),entry.getKey());
            if(!supplied.contains(entry.getKey())||!oldLayout.get("visible").getAsBoolean())object(object(object(recipe,"layout"),"hud"),entry.getKey()).addProperty("visible",false);
        }
        return read(recipe).applyTheme(live);
    }

    /** Enablement belongs to Behavior; native/panel visibility and geometry belong to Layout. */
    public ProfileState withTheme(ProfileState other)throws IOException{
        return applyTheme(other.composition());
    }
    private ProfileState applyTheme(JsonObject source) throws IOException {
        var copy=composition();compatible(copy,source);
        var theme=object(source,"theme").deepCopy();var locals=object(theme,"components");
        object(object(copy,"theme"),"components").entrySet().forEach(e->{if(!locals.has(e.getKey()))locals.add(e.getKey(),e.getValue());});
        copy.add("theme",theme);return read(copy);
    }
    public ProfileState withLayout(ProfileState other)throws IOException{
        var copy=composition();var source=other.composition();compatible(copy,source);
        var layout=object(source,"layout").deepCopy();var old=object(copy,"layout");
        for(String area:List.of("hud","screens"))for(var e:object(old,area).entrySet()){
            var target=object(layout,area);if(!target.has(e.getKey())){if(!Set.of("creative_inventory","container_screens").contains(e.getKey()))target.add(e.getKey(),e.getValue());}
            else if(object(copy,"modules").has(e.getKey()))object(target,e.getKey()).add("visible",object(object(old,area),e.getKey()).get("visible"));
        }
        var original=copy.deepCopy();copy.add("layout",layout);ScreenProfileSections.guardNewLayouts(original,copy);return read(copy);
    }
    public ProfileState withBehavior(ProfileState other)throws IOException{
        var copy=composition();var source=other.composition();compatible(copy,source);
        var incoming=object(source,"behavior").deepCopy();for(String key:List.of("creativeInventory","containerScreens"))if(!incoming.has(key)&&object(copy,"behavior").has(key))incoming.add(key,object(copy,"behavior").get(key)); ScreenProfileSections.retainInteraction(object(copy,"behavior"),incoming);copy.add("behavior",incoming);
        object(source,"modules").entrySet().forEach(e->objectUnchecked(copy,"modules").add(e.getKey(),e.getValue()));
        for(String area:List.of("hud","screens"))for(var e:object(object(source,"layout"),area).entrySet())
            if(object(source,"modules").has(e.getKey()))object(object(object(copy,"layout"),area),e.getKey()).add("visible",object(object(object(source,"layout"),area),e.getKey()).get("visible"));
        return read(copy);
    }
    private static void compatible(JsonObject target,JsonObject source)throws IOException{
        if(!object(target,"modules").keySet().containsAll(object(source,"modules").keySet()))throw new IOException("Preset contains unsupported components for partial application");
    }
    // Normalize old capsules only in memory, preserving opaque fields and the catalog on disk.
    private JsonObject composition() throws IOException {
        var value = materialize();
        return updated(value,value).json();
    }
    /** Save supported working values without discarding opaque future profile/area fields. */
    public ProfileState updated(HudConfig current)throws IOException{
        return updated(materialize(),current);
    }
    private ProfileState updated(HudConfig original, HudConfig current) throws IOException {
        JsonObject fresh=capture(ConfigDocument.retainUnknown(original,current)).json(),result=json();
        for(String section:List.of("modules","extensions"))result.add(section,fresh.get(section));
        JsonObject theme=object(result,"theme"),newTheme=object(fresh,"theme");
        for(String key:List.of("global","customStyle","indicators","creativeInventory","containerScreens","nativeIndicators","pointers")){theme.remove(key);if(newTheme.has(key))theme.add(key,newTheme.get(key));}
        JsonObject local=object(newTheme,"components"),oldLocal=object(theme,"components");
        for(var e:local.entrySet())if(oldLocal.has(e.getKey())){
            var previous=object(oldLocal,e.getKey()).deepCopy();for(String key:List.of("themeOverride","styleOverride","opacity","indicatorTheme"))previous.remove(key);if(e.getKey().equals("inventory_ui")){previous.remove("inventoryPanels");previous.remove("containerPreviewOpacity");previous.remove("storageTheme");}
            e.getValue().getAsJsonObject().entrySet().forEach(v->previous.add(v.getKey(),v.getValue()));e.setValue(previous);
        }
        theme.add("components",local);object(result,"layout").add("hud",object(fresh,"layout").get("hud"));
        object(result,"layout").remove("indicators");if(object(fresh,"layout").has("indicators"))object(result,"layout").add("indicators",object(fresh,"layout").get("indicators"));
        object(result,"layout").add("vanilla",object(fresh,"layout").get("vanilla"));
        var newScreens=object(object(fresh,"layout"),"screens");
        object(object(result,"layout"),"screens").remove("container_screens");if(newScreens.has("container_screens"))object(object(result,"layout"),"screens").add("container_screens",newScreens.get("container_screens"));
        object(object(result,"layout"),"screens").remove("creative_inventory");if(newScreens.has("creative_inventory"))object(object(result,"layout"),"screens").add("creative_inventory",newScreens.get("creative_inventory"));
        if(newScreens.has("inventory_ui"))object(object(result,"layout"),"screens").add("inventory_ui",newScreens.get("inventory_ui"));
        for(String key:List.of("nativeIndicators","creativeInventory","containerScreens","pointers"))object(result,"behavior").remove(key);object(fresh,"behavior").entrySet().forEach(e->objectUnchecked(result,"behavior").add(e.getKey(),e.getValue()));return read(result);
    }
    private static JsonObject objectUnchecked(JsonObject parent,String key){return parent.getAsJsonObject(key);}
    // Type references are private read-only schema data. Neither a user profile nor any live game object is retained.
    private static final class Types {
        private static final Gson JSON = new Gson();
        private static final JsonObject ROOT;
        private static final JsonObject UNKNOWN = module(JSON.toJsonTree(new HudConfig.Module()).getAsJsonObject());
        private static final Map<String,JsonObject> MODULES;
        static {
            var defaults = new HudConfig();
            defaults.validate();
            ROOT = ConfigDocument.write(defaults);
            var templates = new HashMap<String,JsonObject>();
            for (var e : ROOT.getAsJsonObject("modules").entrySet())
                templates.put(e.getKey(),module(e.getValue().getAsJsonObject().deepCopy()));
            MODULES = Map.copyOf(templates);
        }
        private static JsonObject module(JsonObject fields) {
            fields.addProperty("themeOverride","VANILLA");
            fields.add("styleOverride", JSON.toJsonTree(ThemeStyle.modern()));
            return fields;
        }
    }
    private static HudConfig validateConfig(JsonObject raw)throws IOException{
        try{
            types(raw,Types.ROOT);
            for(var e:raw.getAsJsonObject("modules").entrySet()){
                types(e.getValue().getAsJsonObject(),Types.MODULES.getOrDefault(e.getKey(),Types.UNKNOWN));
                dev.hudinfo.menu.MenuVisibility.validate(object(e.getValue().getAsJsonObject(),"settings"),e.getKey());
            }
            HudConfig value=ConfigDocument.read(raw);if(value.modules.containsKey("inventory_ui")){var settings=value.module("inventory_ui").settings;if(!ContainerScreenOptions.valid(settings.get("containers")))throw new IOException("Invalid container settings");if(!CreativeOptions.valid(settings.get("creative")))throw new IOException("Invalid Creative settings");var studio=InventoryStudioOptions.section(settings);if(settings.has("inventoryStudio")&&studio==null||!InventoryStudioOptions.validData(studio))throw new IOException("Invalid inventory studio coordinates");if(!ContainerPresentationOptions.valid(settings))throw new IOException("Invalid Survival presentation");if(!NativeWidgetOptions.valid(settings.get("nativeWidgets")))throw new IOException("Invalid native widget coordinates");if(!NativeSlotOptions.valid(settings.get("nativeSlots")))throw new IOException("Invalid native slot coordinates");}value.validate();unchanged(raw,ConfigDocument.write(value));return value;
        }catch(RuntimeException ex){throw new IOException("Invalid profile settings",ex);}
    }
    private static void types(JsonObject input,JsonObject reference)throws IOException{
        for(var e:input.entrySet())if(reference.has(e.getKey())){
            JsonElement actual=e.getValue(),expected=reference.get(e.getKey());
            if(actual.isJsonNull() && Set.of("themeOverride","styleOverride").contains(e.getKey()))continue;
            if(expected.isJsonObject()){if(!actual.isJsonObject())throw new IOException("Expected object: "+e.getKey());types(actual.getAsJsonObject(),expected.getAsJsonObject());}
            else if(expected.isJsonPrimitive()){
                if(!actual.isJsonPrimitive())throw new IOException("Expected primitive: "+e.getKey());
                JsonPrimitive a=actual.getAsJsonPrimitive(),b=expected.getAsJsonPrimitive();
                if(a.isBoolean()!=b.isBoolean() || a.isNumber()!=b.isNumber() || a.isString()!=b.isString())throw new IOException("Wrong type: "+e.getKey());
            }
        }
    }
    private static void unchanged(JsonObject raw,JsonObject normalized)throws IOException{
        for(var e:raw.entrySet()){
            if(e.getValue().isJsonNull() && Set.of("themeOverride","styleOverride").contains(e.getKey()) && !normalized.has(e.getKey()))continue;
            if(!normalized.has(e.getKey()))throw new IOException("Unsupported value: "+e.getKey());
            if(e.getValue().isJsonObject() && normalized.get(e.getKey()).isJsonObject())unchanged(e.getValue().getAsJsonObject(),normalized.getAsJsonObject(e.getKey()));
            else if(!e.getValue().equals(normalized.get(e.getKey())))throw new IOException("Out-of-range or unsupported value: "+e.getKey());
        }
    }
    static JsonObject object(JsonObject parent,String key)throws IOException{var value=required(parent,key);if(!value.isJsonObject())throw new IOException("Expected object: "+key);return value.getAsJsonObject();}
    static JsonElement required(JsonObject parent,String key)throws IOException{if(!parent.has(key))throw new IOException("Missing field: "+key);return parent.get(key);}
}

