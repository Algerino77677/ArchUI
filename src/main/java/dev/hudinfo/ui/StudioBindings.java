package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.vanilla.*;
import java.util.*;
import java.util.function.*;

/** Editor-only bindings with explicit storage keys; never inferred from translated captions. */
final class StudioBindings {
    enum Source { DEFAULT, GLOBAL, GROUP, LOCAL }
    enum Kind { BOOLEAN, NUMBER, CHOICE, COLOR, TEXT }
    record Spec(String key, Kind kind, double min, double max, double step, List<String> choices) {
        String control() { return "hudinfo.indicator." + key; }
    }
    enum Effect { AVAILABILITY, PROVENANCE, SEARCH, MEASURE, LAYOUT, DRAW }
    record Metadata(dev.hudinfo.config.PreviewSession.Intent intent,String category,Set<Effect> effects,
                    String owner,String path,Kind role) {}
    record Binding(String id, String path, String control, Kind kind, double min, double max, double step,
            List<String> choices, Function<HudConfig,JsonElement> read, BiConsumer<HudConfig,JsonElement> write,
            Function<HudConfig,Source> source, Consumer<HudConfig> inherit) {
        Metadata metadata(){
            String key=path.substring(path.lastIndexOf('.')+1);
            boolean indicator=id.contains(".indicator.");
            String category=indicator?(key.equals("mode")?"BASIC":Set.of("width","height","padding","gap","textScale").contains(key)?"PLACEMENT":"APPEARANCE")
                :null;
            // Declared potential effects. A leaf repaint is admitted only after the actual
            // mutation also proves unchanged storage presence, effective source and availability.
            Set<Effect> effects=indicator&&kind==Kind.COLOR?Set.of(Effect.DRAW)
                :Set.of(Effect.values());
            String owner=path.startsWith("modules.")||path.startsWith("vanillaHud.")?path.split("[.]",3)[1]:"global";
            return new Metadata(dev.hudinfo.config.PreviewSession.Intent.EDIT,category,effects,owner,path,kind);
        }
        void set(HudConfig draft, Object value) {
            JsonElement json = value instanceof JsonElement e ? e : GSON.toJsonTree(value instanceof Enum<?> e ? e.name() : value);
            if (kind == Kind.NUMBER) {
                double n = json.getAsDouble();
                if (!Double.isFinite(n) || n < min || n > max) throw new IllegalArgumentException(id);
            } else if (kind == Kind.CHOICE && !choices.contains(json.getAsString())) throw new IllegalArgumentException(id);
            else if (kind == Kind.COLOR && !json.getAsString().matches("[0-9a-fA-F]{6}")
                    && !(id.endsWith(".indicator.textColor") && json.getAsString().equals("AUTO"))) throw new IllegalArgumentException(id);
            else if (kind == Kind.BOOLEAN && (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isBoolean())) throw new IllegalArgumentException(id);
            write.accept(draft,json);
        }
    }
    private static final Gson GSON = new Gson();
    static final List<String> MODULES = List.of("entity_info","effect_info","crop_info","equipment_armor","equipment_main_hand","equipment_off_hand");
    static final List<Spec> STYLE = List.of(
        choice("mode", IndicatorStyle.Mode.values()), number("width",8,240,1), number("height",4,120,1),
        bool("reverse"),bool("vertical"),number("segments",1,40,1),choice("border",IndicatorStyle.Border.values()),
        number("thickness",1,3,1),number("radius",0,12,1),number("backgroundOpacity",0,1,.05),number("fillOpacity",0,1,.05),
        bool("showText"),bool("showIcon"),choice("textAlign",IndicatorStyle.Align.values()),choice("iconAlign",IndicatorStyle.Align.values()),
        number("textScale",.5,2,.05),number("padding",0,12,1),number("gap",0,12,1),color("color"),color("warning"),color("critical"),color("textColor"));
    private static Spec choice(String key,Enum<?>[] values) { return new Spec(key,Kind.CHOICE,0,0,0,Arrays.stream(values).map(Enum::name).toList()); }
    private static Spec number(String key,double min,double max,double step) { return new Spec(key,Kind.NUMBER,min,max,step,List.of()); }
    private static Spec bool(String key) { return new Spec(key,Kind.BOOLEAN,0,0,0,List.of()); }
    private static Spec color(String key) { return new Spec(key,Kind.COLOR,0,0,0,List.of()); }
    static IndicatorStyle styleValue(HudConfig draft,String owner) {
        if (owner.equals("global")) return IndicatorStyle.read(draft.indicatorTheme,null,draft.indicatorLayout,null);
        if (owner.startsWith("native.")) return StatusOptions.read(draft,part(owner)).style();
        if (draft.modules.containsKey(owner)) return IndicatorStyle.resolve(draft,owner);
        // The renderer resolver creates absent modules; keep editor reads side-effect free.
        var isolated = new HudConfig();
        isolated.indicatorTheme=draft.indicatorTheme;isolated.indicatorLayout=draft.indicatorLayout;
        return IndicatorStyle.resolve(isolated,owner);
    }
    static VanillaPart part(String owner) { return Arrays.stream(VanillaPart.values()).filter(p->owner.equals("native."+p.id)).findFirst().orElseThrow(); }
    static String stylePath(String owner,String key) {
        String section=IndicatorStyle.THEME.contains(key)?"indicatorTheme":"indicatorLayout";
        if (owner.equals("global")) return section+"."+key;
        if (owner.startsWith("native.")) return "vanillaHud."+part(owner).id+".status."+(IndicatorStyle.THEME.contains(key)?"theme":"layout")+"."+key;
        return "modules."+owner+"."+section+"."+key;
    }
    static JsonObject styleSection(HudConfig draft,String owner,String key,boolean create) {
        boolean theme=IndicatorStyle.THEME.contains(key);
        if (owner.startsWith("native.")) return create?StatusOptions.edit(draft,part(owner),theme?"theme":"layout")
            :StatusOptions.child(StatusOptions.section(draft,part(owner)),theme?"theme":"layout");
        if (owner.equals("global")) {
            if (create && (theme?draft.indicatorTheme:draft.indicatorLayout)==null) {
                if(theme)draft.indicatorTheme=new JsonObject();else draft.indicatorLayout=new JsonObject();
            }
            return theme?draft.indicatorTheme:draft.indicatorLayout;
        }
        var m=create?draft.module(owner):draft.modules.get(owner);
        if(m==null)return null;
        if(create&&(theme?m.indicatorTheme:m.indicatorLayout)==null){if(theme)m.indicatorTheme=new JsonObject();else m.indicatorLayout=new JsonObject();}
        return theme?m.indicatorTheme:m.indicatorLayout;
    }
    static List<Binding> styles(String owner) {
        var out=new ArrayList<Binding>();
        for(var spec:STYLE){
            String key=spec.key();
            if(!supported(owner,key))continue;
            var choices=spec.choices();
            if(key.equals("mode"))choices=choices.stream().filter(v-> {
                var mode=IndicatorStyle.Mode.valueOf(v);
                return owner.startsWith("native.")?mode!=IndicatorStyle.Mode.LEGACY&&StatusOptions.supported(part(owner),mode)
                    :owner.equals("global")||mode!=IndicatorStyle.Mode.ICON_NUMERIC||IndicatorStyle.icon(owner);
            }).toList();
            out.add(new Binding(owner+".indicator."+key,stylePath(owner,key),spec.control(),spec.kind(),spec.min(),spec.max(),spec.step(),choices,
                draft->GSON.toJsonTree(styleValue(draft,owner)).getAsJsonObject().get(key),
                (draft,value)->styleSection(draft,owner,key,true).add(key,value.deepCopy()),
                draft->{var local=styleSection(draft,owner,key,false);if(local!=null&&local.has(key))return owner.equals("global")?Source.GLOBAL:Source.LOCAL;
                    var global=styleSection(draft,"global",key,false);return global!=null&&global.has(key)?Source.GLOBAL:Source.DEFAULT;},
                draft->{var local=styleSection(draft,owner,key,false);if(local!=null)local.remove(key);}));
        }
        return List.copyOf(out);
    }
    static JsonElement defaultValue(HudConfig draft, Binding binding) {
        int indicator = binding.id().lastIndexOf(".indicator.");
        if (indicator < 0) return binding.read().apply(new HudConfig());
        var owner = binding.id().substring(0, indicator);
        var key = binding.id().substring(indicator + ".indicator.".length());
        if (key.equals("mode")) return binding.read().apply(new HudConfig());
        var mode = new JsonObject();
        mode.addProperty("mode", styleValue(draft, owner).mode().name());
        return GSON.toJsonTree(IndicatorStyle.read(mode, null, null, null)).getAsJsonObject().get(key);
    }

    static Binding style(String owner,String key) { return styles(owner).stream().filter(b->b.control().equals("hudinfo.indicator."+key)).findFirst().orElseThrow(); }
    static boolean supported(String owner,String key){
        if(owner.equals("global"))return true;
        if(owner.equals("native.level")&&!Set.of("mode","width","showText","showIcon","textAlign","iconAlign","textScale","padding","gap","color").contains(key))return false;
        if(Set.of("warning","critical").contains(key)&&Set.of("effect_info","crop_info").contains(owner))return false;
        return !Set.of("showIcon","iconAlign").contains(key)||owner.startsWith("native.")||IndicatorStyle.icon(owner);
    }
    static boolean applicable(HudConfig draft,String owner,String key) {
        var s=styleValue(draft,owner);
        if(owner.equals("equipment_armor")&&dev.hudinfo.equipment.EquipmentPanelOptions.read(draft.module(owner).settings).layout()!=dev.hudinfo.equipment.EquipmentPanelOptions.Layout.LEGACY)
            return Set.of("color","warning","critical","textColor").contains(key);
        if(key.equals("mode"))return true;
        if(!s.active())return Set.of("color","textColor").contains(key)||!owner.equals("crop_info")&&!owner.equals("effect_info")&&Set.of("warning","critical").contains(key);
        return switch(key) {
            case "textColor" -> s.showText();
            case "height" -> s.bar()&&s.mode()!=IndicatorStyle.Mode.CIRCULAR;
            case "reverse","backgroundOpacity","fillOpacity" -> s.bar();
            case "segments","vertical" -> s.mode()==IndicatorStyle.Mode.SEGMENTED;
            case "border" -> s.bar()&&s.mode()!=IndicatorStyle.Mode.CIRCULAR;
            case "thickness" -> s.bar()&&s.mode()!=IndicatorStyle.Mode.CIRCULAR&&s.border()!=IndicatorStyle.Border.NONE;
            case "radius" -> s.mode()==IndicatorStyle.Mode.HORIZONTAL||s.mode()==IndicatorStyle.Mode.VERTICAL;
            case "iconAlign","showIcon" -> s.mode()==IndicatorStyle.Mode.ICON_NUMERIC;
            default -> true;
        };
    }
    static final Map<String,String> EQUIPMENT_CONTROLS = Map.ofEntries(
        Map.entry("displayMode","hudinfo.equipment.mode"),Map.entry("lowDurabilityThreshold","hudinfo.equipment.threshold"),
        Map.entry("criticalDurabilityThreshold","hudinfo.equipment.critical"),Map.entry("enchantmentDisplayMode","hudinfo.enchantments.mode"),
        Map.entry("comparisonDetailLevel","hudinfo.comparison.mode"));
    static boolean equipmentAvailable(String owner,String key) {
        boolean general=owner.equals("equipment_info");
        if(Set.of("showTooltips","enableItemComparison","comparisonDetailLevel","enableDurabilityAlerts").contains(key))return general;
        return !general||Set.of("showAttributes","lowDurabilityThreshold","criticalDurabilityThreshold").contains(key);
    }
    static int equipmentPage(String key) {return Set.of("lowDurabilityThreshold","criticalDurabilityThreshold","showTooltips").contains(key)?1:
        Set.of("showEnchantments","enchantmentDisplayMode","enableItemComparison","comparisonDetailLevel","enableDurabilityAlerts").contains(key)?2:0;}
    static List<Binding> equipment(String owner) {
        var out=new ArrayList<Binding>();
        for(var entry:EquipmentOptions.defaults().write(null).entrySet()) {
            String key=entry.getKey();if(!equipmentAvailable(owner,key))continue;
            var value=entry.getValue().getAsJsonPrimitive();
            Kind kind=value.isBoolean()?Kind.BOOLEAN:value.isNumber()?Kind.NUMBER:Kind.CHOICE;
            out.add(new Binding(owner+".equipment."+key,"modules."+owner+".settings."+key,
                EQUIPMENT_CONTROLS.getOrDefault(key,"hudinfo.equipment.option."+key),kind,0,100,1,
                kind==Kind.CHOICE?List.of("COMPACT","DETAILED"):List.of(),
                draft->{var m=draft.modules.get(owner);return EquipmentOptions.read(m==null?null:m.settings).write(null).get(key);},
                (draft,next)->{var m=draft.module(owner);var copy=m.settings.deepCopy();copy.add(key,next.deepCopy());
                    if(key.equals("lowDurabilityThreshold") && copy.has("criticalDurabilityThreshold"))
                    copy.addProperty("criticalDurabilityThreshold",EquipmentOptions.read(copy).criticalDurabilityThreshold());
                    if(key.equals("criticalDurabilityThreshold"))copy.addProperty(key,EquipmentOptions.read(copy).criticalDurabilityThreshold());m.settings=copy;},
                draft->{var m=draft.modules.get(owner);return m!=null&&m.settings.has(key)?Source.LOCAL:Source.DEFAULT;},
                draft->{var m=draft.modules.get(owner);if(m!=null){var copy=m.settings.deepCopy();copy.remove(key);m.settings=copy;}}));
        }
        return List.copyOf(out);
    }
    static void setEquipment(HudConfig draft,String owner,String key,Object value) {
        equipment(owner).stream().filter(b->b.path().endsWith("."+key)).findFirst().orElseThrow().set(draft,value);
    }
    private StudioBindings() {}
}
