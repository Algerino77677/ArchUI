package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.theme.ThemeId;
import java.util.*;

/** Inventory preferences use the same resolver and storage as the existing inventory renderer. */
final class StudioInventoryBindings {
    record Field(String key,String control,int page,StudioBindings.Kind kind,double min,double max,double step,List<String> choices) {}
    static final List<Field> FIELDS=List.of(
        new Field("moduleEnabled","hudinfo.inventory.module_enabled",0,StudioBindings.Kind.BOOLEAN,0,0,0,List.of()),
        choice("inventoryMode","@inventory_mode",0,"VANILLA_EXTENDED","CUSTOM_GRID","VANILLA"),
        bool("nativeItemTooltips",0),bool("showCategories",0),bool("enableSearch",0),bool("enableSorting",0),bool("showItemCount",0),
        choice("sortingMode","hudinfo.inventory.sortingMode",0,"NAME","COUNT","TYPE","DURABILITY"),
        choice("direction","hudinfo.inventory.direction",1,"HORIZONTAL","VERTICAL"),
        num("iconScale","hudinfo.inventory.icon_scale",1,.75,1.5,.05),num("panelScale","hudinfo.inventory.panel_scale",1,.5,2,.05),
        num("opacity","hudinfo.inventory.opacity",1,.15,1,.05),choice("themeOverride","hudinfo.inventory.theme",1,"INHERIT","VANILLA","MODERN","CUSTOM"),
        bool("interactiveSlots",0),num("grid.cellSize","hudinfo.inventory.grid.cellSize",4,18,40,1),num("grid.columns","hudinfo.inventory.grid.columns",4,2,12,1),num("grid.spacing","hudinfo.inventory.grid.spacing",4,0,12,1),
        num("grid.paddingX","hudinfo.inventory.grid.paddingX",5,4,24,1),num("grid.paddingY","hudinfo.inventory.grid.paddingY",5,4,24,1),
        choice("grid.side","hudinfo.inventory.side",5,"AUTO","LEFT","RIGHT"),num("grid.offsetX","hudinfo.inventory.grid.offsetX",5,0,1,.05),num("grid.offsetY","hudinfo.inventory.grid.offsetY",5,0,1,.05),
        num("grid.maximumHeight","hudinfo.inventory.grid.maximumHeight",6,120,600,10),
        new Field("containerPreview.enabled","hudinfo.preview.enabled",6,StudioBindings.Kind.BOOLEAN,0,0,0,List.of()),
        new Field("presentation.switchVisible","hudinfo.presentation.switch.visible",7,StudioBindings.Kind.BOOLEAN,0,0,0,List.of()),
        new Field("presentation.backgroundType","hudinfo.gui2.backgroundType",7,StudioBindings.Kind.CHOICE,0,0,0,List.of("SOLID","TRANSPARENT")),
        new Field("presentation.background","hudinfo.gui2.background",7,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        new Field("presentation.border","hudinfo.gui2.border",7,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        num("presentation.borderWidth","hudinfo.gui2.borderWidth",7,0,3,1),num("presentation.backgroundOpacity","hudinfo.gui2.backgroundOpacity",7,0,1,.05),
        new Field("presentation.slotColor","hudinfo.gui2.slotColor",7,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        new Field("presentation.inputColor","hudinfo.creative.search_frame",7,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        new Field("presentation.resultColor","hudinfo.creative.tab_accent",7,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        num("presentation.tabPadding","hudinfo.creative.tab_padding",7,0,4,1),
        num("presentation.switchScale","hudinfo.presentation.switch.scale",7,.5,2,.05),num("presentation.switchX","hudinfo.presentation.switch.x",7,-1,1,.005),num("presentation.switchY","hudinfo.presentation.switch.y",7,-1,1,.005));
    private static Field bool(String key,int page){return new Field(key,"hudinfo.inventory.option."+key,page,StudioBindings.Kind.BOOLEAN,0,0,0,List.of());}
    private static Field num(String key,String control,int page,double min,double max,double step){return new Field(key,control,page,StudioBindings.Kind.NUMBER,min,max,step,List.of());}
    private static Field choice(String key,String control,int page,String... choices){return new Field(key,control,page,StudioBindings.Kind.CHOICE,0,0,0,List.of(choices));}
    static JsonObject settings(HudConfig d,boolean creative){var m=d.modules.get("inventory_ui");return m==null?null:creative?CreativeOptions.section(m.settings):m.settings;}
    static InventoryOptions options(HudConfig d,boolean creative){return creative?CreativeOptions.read(settings(d,true)):InventoryOptions.read(settings(d,false));}
    static boolean available(HudConfig d,boolean creative,Field f){
        var j=settings(d,creative);var o=options(d,creative);if(creative&&CreativeOptions.presentation(j)&&(f.key().startsWith("grid.")||Set.of("showCategories","enableSearch","enableSorting","showItemCount","sortingMode","direction","iconScale","panelScale","interactiveSlots").contains(f.key())))return false;boolean own=!creative&&o.mode()==InventoryOptions.Mode.CUSTOM_GRID&&ContainerPresentationOptions.read(j).enabled();
        if(f.key().startsWith("presentation.")&&!f.key().startsWith("presentation.switch"))return creative&&CreativeOptions.presentation(j);
        if(f.key().equals("nativeItemTooltips"))return !creative;
        if(f.key().equals("containerPreview.enabled"))return creative;
        if(own&&(f.key().startsWith("grid.")||Set.of("direction","iconScale","panelScale","interactiveSlots").contains(f.key())))return false;
        boolean studio=o.mode()==InventoryOptions.Mode.CUSTOM_GRID&&InventoryStudioOptions.read(InventoryStudioOptions.section(j)).enabled();
        if((creative||studio)&&Set.of("panelScale","grid.side","grid.paddingX","grid.paddingY","grid.offsetX","grid.offsetY","grid.maximumHeight").contains(f.key()))return false;
        var m=d.modules.get("inventory_ui");return !f.key().equals("themeOverride")||creative||m==null||m.styleOverride==null;
    }
    static JsonElement value(JsonObject root,String path){JsonElement v=root;for(String key:path.split("[.]")){if(!(v instanceof JsonObject j))return null;v=j.get(key);}return v;}
    static void put(JsonObject root,String path,JsonElement value){var keys=path.split("[.]");for(int i=0;i<keys.length-1;i++){if(!(root.get(keys[i]) instanceof JsonObject)){if(value==null)return;root.add(keys[i],new JsonObject());}root=root.getAsJsonObject(keys[i]);}if(value==null)root.remove(keys[keys.length-1]);else root.add(keys[keys.length-1],value.deepCopy());}
    static StudioBindings.Binding binding(boolean creative,Field f){
        if(f.key().equals("moduleEnabled"))return new StudioBindings.Binding("inventory.moduleEnabled","modules.inventory_ui.enabled",f.control(),f.kind(),0,0,0,List.of(),d->new JsonPrimitive(d.module("inventory_ui").enabled),(d,v)->d.module("inventory_ui").enabled=v.getAsBoolean(),d->StudioBindings.Source.LOCAL,d->d.module("inventory_ui").enabled=false);
        String key=f.key(),base="modules.inventory_ui.",path=base+(!creative&&key.equals("panelScale")?"layout.scale":!creative&&key.equals("opacity")?"layout.opacity":!creative&&key.equals("themeOverride")?key:"settings."+(creative?"creative.":"")+key);
        return new StudioBindings.Binding("inventory."+(creative?"creative.":"survival.")+key,path,f.control(),f.kind(),f.min(),f.max(),f.step(),f.choices(),
            d->{var j=settings(d,creative);var m=d.modules.getOrDefault("inventory_ui",new HudConfig.Module());
                if(key.equals("panelScale"))return new JsonPrimitive(m.layout.scale);
                if(key.equals("opacity"))return new JsonPrimitive(creative?dev.hudinfo.studio.IndicatorStyle.num(j,key,1,.15,1):m.layout.opacity);
                if(key.equals("themeOverride")){var raw=creative?value(j,key):m.themeOverride==null?null:new JsonPrimitive(m.themeOverride.name());return raw==null?new JsonPrimitive("INHERIT"):raw.deepCopy();}
                if(key.equals("containerPreview.enabled"))return new JsonPrimitive(ContainerPreviewOptions.read(ContainerPreviewOptions.section(j)).enabled());
                if(key.startsWith("presentation.")&&!key.startsWith("presentation.switch")){
                    var inherited=new HudConfig.Module();try{inherited.themeOverride=ThemeId.valueOf(j.getAsJsonObject("panelThemes").get("grid").getAsString());}catch(RuntimeException ignored){try{inherited.themeOverride=ThemeId.valueOf(j.get("themeOverride").getAsString());}catch(RuntimeException absent){}}
                    return CreativeOptions.visual(j,key.substring("presentation.".length()),dev.hudinfo.HudInfoClient.instance().themes().resolve(d,inherited));
                }
                if(key.startsWith("presentation.")){var p=ContainerPresentationOptions.read(j);return switch(key){case "presentation.switchVisible"->new JsonPrimitive(p.switchVisible());case "presentation.switchScale"->new JsonPrimitive(p.scale());case "presentation.switchX"->new JsonPrimitive(p.x());default->new JsonPrimitive(p.y());};}
                if(key.equals("nativeItemTooltips"))return new JsonPrimitive(InventoryOptions.nativeItemTooltips(j));
                return value(options(d,creative).write(null),key).deepCopy();},
            (d,v)->{var m=d.module("inventory_ui");if(!creative&&key.equals("panelScale"))m.layout.scale=v.getAsDouble();else if(!creative&&key.equals("opacity"))m.layout.opacity=v.getAsDouble();else if(!creative&&key.equals("themeOverride"))m.themeOverride=v.getAsString().equals("INHERIT")?null:ThemeId.valueOf(v.getAsString());
                else {var target=creative?CreativeOptions.edit(m.settings):m.settings;put(target,key,key.equals("themeOverride")&&v.getAsString().equals("INHERIT")?null:v);if(creative&&key.equals("inventoryMode")&&v.getAsString().equals("CUSTOM_GRID")){ContainerPresentationOptions.edit(target).addProperty("enabled",true);d.enabled=true;}}},
            d->{if(!creative&&Set.of("panelScale","opacity").contains(key))return StudioBindings.Source.LOCAL;
                if(!creative&&key.equals("themeOverride")){var m=d.modules.get("inventory_ui");return m==null||m.themeOverride==null?StudioBindings.Source.GLOBAL:StudioBindings.Source.LOCAL;}
                return value(settings(d,creative),key)==null?key.equals("themeOverride")?StudioBindings.Source.GLOBAL:StudioBindings.Source.DEFAULT:StudioBindings.Source.LOCAL;},
            d->{var m=d.modules.get("inventory_ui");if(m==null)return;if(!creative&&key.equals("panelScale"))m.layout.scale=1;else if(!creative&&key.equals("opacity"))m.layout.opacity=1;else if(!creative&&key.equals("themeOverride"))m.themeOverride=null;else{var j=settings(d,creative);if(j!=null)put(j,key,null);}});
    }
    static StudioBindings.Binding binding(boolean creative,String key){return binding(creative,FIELDS.stream().filter(f->f.key().equals(key)).findFirst().orElseThrow());}
    private StudioInventoryBindings(){}
}
