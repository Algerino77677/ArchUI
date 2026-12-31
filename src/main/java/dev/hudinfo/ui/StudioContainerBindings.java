package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry;
import java.util.*;

/** Container settings bindings include their real local/group and legacy/presentation storage context. */
final class StudioContainerBindings {
    record Field(String key,String control,int page,StudioBindings.Kind kind,double min,double max,double step,List<String> choices) {}
    static final List<Field> FIELDS=List.of(
        field("moduleEnabled","hudinfo.inventory.module_enabled",0,StudioBindings.Kind.BOOLEAN,0,0,0,List.of()),
        field("inventoryMode","@inventory_mode",0,StudioBindings.Kind.CHOICE,0,0,0,List.of("VANILLA","VANILLA_EXTENDED","CUSTOM_GRID")),
        bool("enableSearch",0),bool("showCategories",0),bool("enableSorting",0),
        number("grid.cellSize","hudinfo.inventory.grid.cellSize",1,18,40,1),number("grid.columns","hudinfo.inventory.grid.columns",1,2,12,1),
        number("grid.spacing","hudinfo.inventory.grid.spacing",1,0,12,1),
        field("themeOverride","hudinfo.inventory.theme",1,StudioBindings.Kind.CHOICE,0,0,0,List.of("INHERIT","VANILLA","MODERN","CUSTOM")),
        number("opacity","hudinfo.inventory.opacity",2,.15,1,.05),bool("showProgress",2),
        field("presentation.switchVisible","hudinfo.presentation.switch.visible",3,StudioBindings.Kind.BOOLEAN,0,0,0,List.of()),
        number("presentation.switchScale","hudinfo.presentation.switch.scale",3,.5,2,.05),
        number("presentation.switchX","hudinfo.presentation.switch.x",3,-1,1,.005),number("presentation.switchY","hudinfo.presentation.switch.y",3,-1,1,.005),
        field("presentation.backgroundType","hudinfo.gui2.backgroundType",1,StudioBindings.Kind.CHOICE,0,0,0,List.of("SOLID","TRANSPARENT")),
        field("presentation.background","hudinfo.gui2.background",1,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        field("presentation.border","hudinfo.gui2.border",1,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        number("presentation.borderWidth","hudinfo.gui2.borderWidth",1,0,3,1),
        number("presentation.backgroundOpacity","hudinfo.gui2.backgroundOpacity",1,0,1,.05),
        field("presentation.slotColor","hudinfo.gui2.slotColor",1,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        field("presentation.inputColor","hudinfo.gui2.inputColor",1,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        field("presentation.resultColor","hudinfo.gui2.resultColor",1,StudioBindings.Kind.COLOR,0,0,0,List.of()),
        field("presentation.titleAlign","hudinfo.gui2.titleAlign",1,StudioBindings.Kind.CHOICE,0,0,0,List.of("START","CENTER","END")),
        field("presentation.progressStyle","hudinfo.gui2.progressStyle",1,StudioBindings.Kind.CHOICE,0,0,0,List.of("NATIVE","HORIZONTAL","VERTICAL","SEGMENTED","NUMERIC")));
    private static Field field(String key,String control,int page,StudioBindings.Kind kind,double min,double max,double step,List<String> choices){return new Field(key,control,page,kind,min,max,step,choices);}
    private static Field bool(String key,int page){return field(key,"hudinfo.inventory.option."+key,page,StudioBindings.Kind.BOOLEAN,0,0,0,List.of());}
    private static Field number(String key,String control,int page,double min,double max,double step){return field(key,control,page,StudioBindings.Kind.NUMBER,min,max,step,List.of());}
    static String group(String id){return ContainerScreenAdapterRegistry.byId(id).orElseThrow().group();}
    static String owner(String id,boolean group){return group?"containerGroup."+group(id):"container."+id;}
    private static JsonObject base(HudConfig d){var m=d.modules.get("inventory_ui");return m==null?null:m.settings;}
    static JsonObject effective(HudConfig d,String id,boolean group){return group?ContainerScreenOptions.group(base(d),id):ContainerScreenOptions.effective(base(d),id);}
    private static JsonObject local(HudConfig d,String id,boolean group,boolean create){
        if(create)return group?ContainerScreenOptions.editGroup(d.module("inventory_ui").settings,id):ContainerScreenOptions.edit(d.module("inventory_ui").settings,id);
        var root=ContainerScreenOptions.section(base(d));return group?child(child(root,"groups"),group(id)):child(root,id);
    }
    private static JsonObject child(JsonObject value,String key){return value!=null&&value.get(key) instanceof JsonObject j?j:null;}
    private static JsonElement value(JsonObject root,String path){JsonElement current=root;for(String key:path.split("[.]")){if(!(current instanceof JsonObject j))return null;current=j.get(key);}return current;}
    private static void put(JsonObject root,String path,JsonElement value){var keys=path.split("[.]");for(int i=0;i<keys.length-1;i++){var next=child(root,keys[i]);if(next==null){if(value==null)return;next=new JsonObject();root.add(keys[i],next);}root=next;}if(value==null)root.remove(keys[keys.length-1]);else root.add(keys[keys.length-1],value.deepCopy());}
    static List<Field> fields(String id,boolean group){return FIELDS.stream().filter(f->
        (!f.key().equals("showProgress")||Set.of("furnace","blast_furnace","smoker","brewing").contains(id))
        &&(!f.control().startsWith("hudinfo.gui2.")||dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(id).isPresent())
        &&(!List.of("presentation.inputColor","presentation.resultColor").contains(f.key())||!ContainerScreenAdapterRegistry.byId(id).orElseThrow().storage())
        &&(!f.key().equals("presentation.resultColor")||ContainerScreenAdapterRegistry.byId(id).orElseThrow().roles().containsValue(ContainerScreenAdapterRegistry.Role.OUTPUT))
        &&(!f.key().equals("presentation.progressStyle")||Set.of("furnace","blast_furnace","smoker","brewing").contains(id))).toList();}
    static List<Field> availableFields(HudConfig draft,String id,boolean group){boolean station=dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(id).map(v->v.station()).orElse(false)&&ContainerScreenOptions.presentationActive(effective(draft,id,group),id);return fields(id,group).stream().filter(f->!station||!f.key().startsWith("grid.")).toList();}
    static String address(HudConfig d,String id,boolean group,String key){return key.startsWith("grid.")&&ContainerScreenOptions.presentationActive(effective(d,id,group),id)?"presentation."+key:key;}
    static StudioBindings.Binding binding(HudConfig draft,String id,boolean group,Field field){
        String address=address(draft,id,group,field.key());
        if(field.key().equals("moduleEnabled"))return StudioInventoryBindings.binding(false,"moduleEnabled");
        String owner=owner(id,group),prefix="modules.inventory_ui.settings.containers."+(group?"groups."+group(id):id)+".";
        return new StudioBindings.Binding(owner+"."+address,prefix+address,field.control(),field.kind(),field.min(),field.max(),field.step(),field.choices(),
            d->{var effective=effective(d,id,group);String key=field.key();
                if(key.equals("opacity"))return new JsonPrimitive(dev.hudinfo.studio.IndicatorStyle.num(effective,"opacity",1,.15,1));
                if(key.equals("themeOverride")){var theme=value(effective,key);return theme==null?new JsonPrimitive("INHERIT"):theme.deepCopy();}
                if(key.equals("showProgress"))return new JsonPrimitive(ContainerScreenOptions.showProgress(effective));
                if(field.control().startsWith("hudinfo.gui2.")){
                    var module=new HudConfig.Module();try{module.themeOverride=dev.hudinfo.theme.ThemeId.valueOf(effective.get("themeOverride").getAsString());}catch(RuntimeException ignored){}
                    var style=dev.hudinfo.HudInfoClient.instance().themes().resolve(d,module);
                    return ContainerPresentationOptions.visual(effective,key.substring("presentation.".length()),style);
                }
                if(key.startsWith("presentation.")){var p=ContainerPresentationOptions.read(effective);return switch(key){case "presentation.switchVisible"->new JsonPrimitive(p.switchVisible());case "presentation.switchScale"->new JsonPrimitive(p.scale());case "presentation.switchX"->new JsonPrimitive(p.x());default->new JsonPrimitive(p.y());};}
                return value(ContainerScreenOptions.read(effective,id).write(null),key).deepCopy();},
            (d,v)->{var edited=local(d,id,group,true);put(edited,address,field.key().equals("themeOverride")&&v.getAsString().equals("INHERIT")?null:v);
                if(field.key().equals("inventoryMode")){edited.addProperty("interactiveSlots",true);if(dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(id).isPresent())ContainerPresentationOptions.edit(edited).addProperty("enabled",true);d.enabled=true;}},
            d->{if(value(local(d,id,group,false),address)!=null)return group?StudioBindings.Source.GROUP:StudioBindings.Source.LOCAL;
                return !group&&value(ContainerScreenOptions.group(base(d),id),address)!=null?StudioBindings.Source.GROUP:field.key().equals("themeOverride")?StudioBindings.Source.GLOBAL:StudioBindings.Source.DEFAULT;},
            d->{var edited=local(d,id,group,false);if(edited!=null)put(edited,address,null);});
    }
    static StudioBindings.Binding binding(HudConfig d,String id,boolean group,String key){return binding(d,id,group,FIELDS.stream().filter(f->f.key().equals(key)).findFirst().orElseThrow());}
    private StudioContainerBindings(){}
}
