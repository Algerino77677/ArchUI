package dev.hudinfo.studio;

import com.google.gson.*;
import java.io.IOException;
import java.util.List;

/** Optional screen adapters; no screen ownership, parsing or work in the render loop. */
public final class ScreenProfileSections {
    private ScreenProfileSections(){}
    private static final List<String> BEHAVIOR=List.of("showCategories","enableSearch","enableSorting","sortingMode","showItemCount","disabledCategories","interactiveSlots");
    public static JsonObject takeTheme(JsonObject screen){var result=new JsonObject();for(String key:List.of("themeOverride","panelThemes","opacity"))if(screen.has(key))result.add(key,screen.remove(key));if(screen.get("presentation") instanceof JsonObject p){var visual=new JsonObject();for(String key:List.of("backgroundType","background","border","borderWidth","backgroundOpacity","slotColor","inputColor","resultColor","progressStyle","tabPadding"))if(p.has(key))visual.add(key,p.remove(key));if(!visual.isEmpty())result.add("presentation",visual);if(p.isEmpty())screen.remove("presentation");}
        if(screen.has("containerPreview")&&screen.get("containerPreview").isJsonObject()){var preview=screen.getAsJsonObject("containerPreview");if(preview.has("opacity")){var theme=new JsonObject();theme.add("opacity",preview.remove("opacity"));result.add("containerPreview",theme);}}return result;}
    public static JsonObject takeBehavior(JsonObject screen){
        var result=new JsonObject();for(String key:BEHAVIOR)if(screen.has(key))result.add(key,screen.remove(key));
        if(screen.has("containerPreview")&&screen.get("containerPreview").isJsonObject()){
            var preview=screen.getAsJsonObject("containerPreview");var values=new JsonObject();
            for(String key:List.copyOf(preview.keySet()))if(!key.equals("scale")&&!key.equals("opacity")&&!key.equals("browserLayout"))values.add(key,preview.remove(key));
            if(!values.isEmpty())result.add("containerPreview",values);
        }
        return result;
    }
    public static JsonObject takeContainers(JsonObject containers){
        var result=new JsonObject();for(var entry:containers.entrySet())if(entry.getValue().isJsonObject()){
            var values=entry.getKey().equals("groups")?takeContainers(entry.getValue().getAsJsonObject()):takeBehavior(entry.getValue().getAsJsonObject());
            if(!values.isEmpty())result.add(entry.getKey(),values);
        }return result;
    }
    public static void restore(JsonObject target,JsonObject values)throws IOException{
        for(var entry:values.entrySet()){
            if(target.has(entry.getKey())){
                if(!entry.getValue().isJsonObject()||!target.get(entry.getKey()).isJsonObject())throw new IOException("Duplicate screen profile field: "+entry.getKey());
                restore(target.getAsJsonObject(entry.getKey()),entry.getValue().getAsJsonObject());
            }else target.add(entry.getKey(),entry.getValue().deepCopy());
        }
    }
    public static void validateScope(JsonObject values,boolean containers,boolean theme)throws IOException{
        if(containers){for(var e:values.entrySet()){if(!e.getValue().isJsonObject())throw new IOException("Invalid scoped container settings");validateScope(e.getValue().getAsJsonObject(),e.getKey().equals("groups"),theme);}return;}
        for(String key:List.of("inventoryMode","inventoryStudio","grid","nativeSlots","nativeWidgets","direction","iconScale","containerInteraction"))if(values.has(key))throw new IOException("Layout field in screen scope: "+key);
        if(values.has("presentation")){
            if(!theme||!(values.get("presentation") instanceof JsonObject p)||p.keySet().stream().anyMatch(k->!List.of("backgroundType","background","border","borderWidth","backgroundOpacity","slotColor","inputColor","resultColor","progressStyle","tabPadding").contains(k)))throw new IOException("Wrong presentation profile scope");
        }
        for(String key:theme?BEHAVIOR:List.of("themeOverride","panelThemes","opacity"))if(values.has(key))throw new IOException("Wrong screen profile scope: "+key);
        if(values.has("containerPreview")){
            if(!values.get("containerPreview").isJsonObject())throw new IOException("Invalid scoped preview");var preview=values.getAsJsonObject("containerPreview");
            for(var e:preview.entrySet())if(theme?!e.getKey().equals("opacity"):e.getKey().equals("scale")||e.getKey().equals("opacity")||e.getKey().equals("browserLayout"))throw new IOException("Wrong preview profile scope");
        }
    }
    public static void retainInteraction(JsonObject previous,JsonObject incoming){
        if(previous.has("interactiveSlots")&&!incoming.has("interactiveSlots"))incoming.add("interactiveSlots",previous.get("interactiveSlots"));
        for(var e:previous.entrySet())if(e.getValue().isJsonObject()&&incoming.has(e.getKey())&&incoming.get(e.getKey()).isJsonObject())retainInteraction(e.getValue().getAsJsonObject(),incoming.getAsJsonObject(e.getKey()));
    }
    public static void guardNewLayouts(JsonObject original,JsonObject composed)throws IOException{
        var oldScreens=ProfileState.object(ProfileState.object(original,"layout"),"screens");var screens=ProfileState.object(ProfileState.object(composed,"layout"),"screens");
        var oldBehavior=ProfileState.object(original,"behavior");var behavior=ProfileState.object(composed,"behavior");
        if(screens.has("creative_inventory")&&!oldScreens.has("creative_inventory")&&!oldBehavior.has("creativeInventory")){
            var flags=new JsonObject();flags.addProperty("interactiveSlots",false);behavior.add("creativeInventory",flags);
        }
        if(screens.has("container_screens")){
            var previous=oldScreens.has("container_screens")?oldScreens.getAsJsonObject("container_screens"):new JsonObject();
            var flags=behavior.has("containerScreens")?behavior.getAsJsonObject("containerScreens"):new JsonObject();
            guardContainers(previous,screens.getAsJsonObject("container_screens"),flags);
            if(!flags.isEmpty())behavior.add("containerScreens",flags);
        }
        // An existing Vanilla capsule with no permission flag is also not an opt-in.
        var oldConfig=ProfileState.read(original).materialize();var nextConfig=ProfileState.read(composed).materialize();
        var oldSettings=oldConfig.module("inventory_ui").settings;var nextSettings=nextConfig.module("inventory_ui").settings;
        var oldCreative=dev.hudinfo.config.CreativeOptions.section(oldSettings);var nextCreative=dev.hudinfo.config.CreativeOptions.section(nextSettings);
        if(dev.hudinfo.config.CreativeOptions.read(oldCreative).mode()==dev.hudinfo.config.InventoryOptions.Mode.VANILLA&&(oldCreative==null||!oldCreative.has("interactiveSlots"))&&dev.hudinfo.config.CreativeOptions.read(nextCreative).interactive()&&dev.hudinfo.config.CreativeOptions.read(nextCreative).mode()==dev.hudinfo.config.InventoryOptions.Mode.CUSTOM_GRID){var flags=behavior.has("creativeInventory")?behavior.getAsJsonObject("creativeInventory"):new JsonObject();flags.addProperty("interactiveSlots",false);behavior.add("creativeInventory",flags);}
        for(var descriptor:dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.all()){
            var old=dev.hudinfo.config.ContainerScreenOptions.effective(oldSettings,descriptor.id());var next=dev.hudinfo.config.ContainerScreenOptions.effective(nextSettings,descriptor.id());
            if(dev.hudinfo.config.ContainerScreenOptions.read(old).mode()==dev.hudinfo.config.InventoryOptions.Mode.VANILLA&&!old.has("interactiveSlots")&&dev.hudinfo.config.ContainerScreenOptions.read(next).interactive()&&dev.hudinfo.config.ContainerScreenOptions.read(next).mode()==dev.hudinfo.config.InventoryOptions.Mode.CUSTOM_GRID){var flags=behavior.has("containerScreens")?behavior.getAsJsonObject("containerScreens"):new JsonObject();var local=flags.has(descriptor.id())?flags.getAsJsonObject(descriptor.id()):new JsonObject();local.addProperty("interactiveSlots",false);flags.add(descriptor.id(),local);behavior.add("containerScreens",flags);}
        }
    }
    private static void guardContainers(JsonObject previous,JsonObject next,JsonObject flags){
        for(var e:next.entrySet())if(e.getValue().isJsonObject()){
            if(e.getKey().equals("groups")){
                var old=previous.has("groups")&&previous.get("groups").isJsonObject()?previous.getAsJsonObject("groups"):new JsonObject();
                var groups=flags.has("groups")?flags.getAsJsonObject("groups"):new JsonObject();guardContainers(old,e.getValue().getAsJsonObject(),groups);if(!groups.isEmpty())flags.add("groups",groups);
            }else if(!previous.has(e.getKey())&&!flags.has(e.getKey())){var safe=new JsonObject();safe.addProperty("interactiveSlots",false);flags.add(e.getKey(),safe);}
        }
    }
}
