package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.vanilla.*;
import java.util.*;

/** Bindings for the existing native-health group and equipment presenter. */
final class AdaptiveProperties {
    record Spec(String field,JsonPrimitive fallback,List<String> choices,double min,double max) {}
    static Spec choice(String key,String fallback,String...values){return new Spec(key,new JsonPrimitive(fallback),List.of(values),0,0);}
    static Spec number(String key,int fallback,int min,int max){return new Spec(key,new JsonPrimitive(fallback),List.of(),min,max);}
    static Spec flag(String key,boolean fallback){return new Spec(key,new JsonPrimitive(fallback),List.of(),0,0);}
    static final List<Spec> VITAL=List.of(
        choice("mode","STANDARD","STANDARD","FULL_ROWS","COMPRESSED","HYBRID","BAR","NUMERIC"),
        number("rows",3,1,64),number("columns",10,1,40),number("threshold",5,1,64),
        number("rowGap",2,0,16),number("iconGap",0,0,16),flag("upward",false),
        new Spec("absorptionColor",new JsonPrimitive("FFD166"),List.of(),0,0),
        choice("absorptionMode","FOLLOW","FOLLOW","NUMERIC","ROWS"),number("absorptionWarning",0,0,1024),number("absorptionCritical",0,0,1024),
        choice("horizontal","START","START","CENTER","END"),choice("vertical","END","START","CENTER","END"),
        new Spec("iconScale",new JsonPrimitive(1.0),List.of(),.5,3),choice("format","CURRENT_MAX","CURRENT","CURRENT_MAX","PERCENT"));
    static final List<Spec> CHARACTER=List.of(flag("portraitPanel",false),flag("portrait",true),flag("livePortrait",false),flag("health",true),
        flag("absorption",true),flag("secondary",true),flag("groupArmor",true),flag("groupAir",true),number("padding",6,0,20),number("gap",4,0,20),
        flag("reverseChildren",false),flag("groupFrame",true),
        new Spec("backgroundColor",new JsonPrimitive("161C28"),List.of(),0,0),
        new Spec("frameColor",new JsonPrimitive("526176"),List.of(),0,0),
        new Spec("backgroundOpacity",new JsonPrimitive(.8),List.of(),0,1),new Spec("secondaryColor",new JsonPrimitive("E4B86C"),List.of(),0,0));
    static final List<Spec> EQUIPMENT=List.of(choice("layout","LEGACY","LEGACY","COLUMN","ROW","GRID"),
        number("columns",2,1,6),flag("allSlots",false),flag("showEmpty",false),flag("duplicates",false),
        flag("reverse",false),choice("format","COMBINED","CURRENT_MAX","PERCENT","CURRENT","BAR","COMBINED"));
    static List<Spec> specs(String owner) {
        if(owner.equals("equipment_armor"))return EQUIPMENT;
        var list=new ArrayList<>(VITAL);
        if(owner.equals("HEALTH"))list.addAll(CHARACTER);
        return list;
    }
    static JsonObject section(HudConfig config,String owner,boolean create) {
        if(owner.equals("equipment_armor")){
            var settings=config.module(owner).settings;
            var json=StatusOptions.child(settings,"panelLayout");
            if(json==null&&create){json=new JsonObject();settings.add("panelLayout",json);}
            return json;
        }
        var part=VanillaPart.valueOf(owner);
        return create?VitalOptions.edit(config,part):VitalOptions.section(config,part);
    }
    static void write(HudConfig config,String owner,Spec spec,JsonElement value) {
        section(config,owner,true).add(spec.field(),value.deepCopy());
        if(!owner.equals("equipment_armor")&&(spec.field().equals("mode")||spec.field().equals("portraitPanel")))
            StatusOptions.chooseCustom(config,VanillaPart.valueOf(owner),true);
    }
    static boolean applicable(HudConfig config,String owner,Spec spec) {
        String field=spec.field();
        var data=section(config,owner,false);
        if(owner.equals("equipment_armor")){
            var panel=dev.hudinfo.equipment.EquipmentPanelOptions.read(config.module(owner).settings);
            return field.equals("layout")||panel.layout()!=dev.hudinfo.equipment.EquipmentPanelOptions.Layout.LEGACY
                && (!field.equals("columns")||panel.layout()==dev.hudinfo.equipment.EquipmentPanelOptions.Layout.GRID);
        }
        var mode=VitalOptions.read(config,VanillaPart.valueOf(owner)).mode();
        boolean character=owner.equals("HEALTH")&&dev.hudinfo.vanilla.CharacterPanel.selected(config);
        if(field.equals("portraitPanel"))return true;
        if(field.equals("mode"))return !character;
        if(field.equals("livePortrait"))return character&&VitalOptions.flag(data,"portrait",true);
        if(field.equals("groupArmor")||field.equals("groupAir")) {
            var part=field.equals("groupArmor")?VanillaPart.ARMOR:VanillaPart.AIR;
            var placement=VanillaOptions.read(config,part);
            return character&&VitalOptions.flag(data,"secondary",true)&&!(placement.enabled()&&placement.positioned())&&!StatusOptions.read(config,part).custom();
        }
        if(CHARACTER.stream().anyMatch(s->s.field().equals(field)))return VitalOptions.flag(data,"portraitPanel",false);
        if(field.startsWith("absorption"))return owner.equals("HEALTH");
        if(character)return false;
        if(field.equals("format"))return !owner.equals("ARMOR")&&mode!=VitalOptions.Mode.STANDARD;
        if(mode==VitalOptions.Mode.STANDARD||mode==VitalOptions.Mode.BAR||mode==VitalOptions.Mode.NUMERIC)return false;
        if(field.equals("threshold"))return mode==VitalOptions.Mode.COMPRESSED;
        if(field.equals("rows"))return mode==VitalOptions.Mode.COMPRESSED||mode==VitalOptions.Mode.HYBRID;
        return true;
    }
    static String key(String owner,Spec spec){return "hudinfo."+ (owner.equals("equipment_armor")?"equipment.panel.":"vital.")+spec.field();}
    static List<StudioProperties.Property<?>> properties() {
        var result=new ArrayList<StudioProperties.Property<?>>();
        for(String owner:List.of("HEALTH","ARMOR","equipment_armor"))for(var spec:specs(owner)) {
            boolean equipment=owner.equals("equipment_armor");
            String control=key(owner,spec);
            String base=equipment?"component.equipment_armor":"native."+owner.toLowerCase(Locale.ROOT);
            var target=new StudioSettings.Target(base+".field.adaptive."+spec.field(),
                equipment?StudioSettings.Section.INFORMATION:StudioSettings.Section.HUD,
                equipment?"hudinfo.module.equipment_armor":VanillaPart.valueOf(owner).key(),
                equipment?StudioSettings.Route.COMPONENT:StudioSettings.Route.NATIVE_COMPONENT,owner,0,control,
                (equipment?"equipment gear durability slots grid спорядження міцність ":owner.equals("HEALTH")?"health vital absorption portrait composite здоров’я поглинання ":"armor attribute vital rows броня ")+spec.field());
            result.add(new StudioProperties.Property<>(target,
                equipment?"modules.equipment_armor.settings.panelLayout."+spec.field():"vanillaHud."+owner.toLowerCase(Locale.ROOT)+".status.vital."+spec.field(),
                JsonElement.class,"VitalOptions / EquipmentPanelOptions",
                config->{var json=section(config,owner,false);return json!=null&&json.has(spec.field())?json.get(spec.field()):spec.fallback();},
                (config,value)->write(config,owner,spec,value),config->applicable(config,owner,spec),
                config->{var json=section(config,owner,false);return json!=null&&json.has(spec.field())?StudioProperties.Source.LOCAL:StudioProperties.Source.INHERITED;},
                config->{var json=section(config,owner,false);if(json!=null)json.remove(spec.field());}));
        }
        return List.copyOf(result);
    }
}
