package dev.hudinfo.tooltip;
import com.google.gson.*;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.vanilla.NativePanelOptions;
import java.util.*;
/** Sparse existing-document leaves, resolved local > group > global > defaults. */
public final class TooltipOptions {
 public static final String ID="item_tooltip";
 public static final List<NativePanelOptions.Field> FIELDS=List.of(
 choice("tooltipStyle","VANILLA","VANILLA","DARK","MINIMAL","RPG","COMPACT","CUSTOM"),choice("informationMode","AUGMENTED","NATIVE","AUGMENTED","STRUCTURED","DISABLED","COMPACT","DETAILED","CONTEXTUAL"),choice("detail","STANDARD","COMPACT","STANDARD","DETAILED"),num("group",0,0,3,1),num("opacity",1,0,1,.05),num("backgroundOpacity",.94,0,1,.05),color("background","101522"),color("border","A879FF"),num("borderWidth",1,0,3,1),num("padding",4,1,12,1),num("gap",1,0,6,1),num("textScale",1,.5,2,.05),flag("titleOverride",false),color("titleColor","FFFFFF"),flag("bodyOverride",false),color("bodyColor","D6DCEC"),flag("shadow",true),num("maxWidth",300,80,640,1),num("maxHeight",220,48,480,1),choice("placement","AUTO","AUTO","LEFT","RIGHT","ABOVE","BELOW"),flag("scroll",true),flag("rarityBorder",false),color("common","FFFFFF"),color("uncommon","FFFF55"),color("rare","55FFFF"),color("epic","FF55FF"),flag("sectionHeadings",true),flag("separators",true),choice("sectionOrder","NATIVE","NATIVE","EQUIPMENT_FIRST","LORE_FIRST"),flag("showDescription",true),flag("showAttributes",true),flag("showEnchantments",true),flag("showDurability",true),flag("durabilityBar",true),choice("numberFormat","STANDARD","STANDARD","EXACT","INTEGER"),flag("showFood",true),flag("showOrigin",false),flag("showRarity",true),choice("font","NATIVE","NATIVE","UNIFORM"),flag("absoluteDelta",true),flag("relativeDelta",false),choice("comparisonOrder","ATTRIBUTES_FIRST","ATTRIBUTES_FIRST","DURABILITY_FIRST"),color("improvement","7EE787"),color("decline","FF6868"),color("neutral","C0C8DC"),choice("demo","ARMOR","SIMPLE","WEAPON","ARMOR","LORE","FOOD","COMPARISON","UNKNOWN","OVERFLOW"));
 public static final Set<String> THEME=Set.of("tooltipStyle","opacity","backgroundOpacity","background","border","borderWidth","titleOverride","titleColor","bodyOverride","bodyColor","shadow","rarityBorder","common","uncommon","rare","epic","improvement","decline","neutral","font");
 public static final Set<String> LAYOUT=Set.of("padding","gap","textScale","maxWidth","maxHeight","placement");
 private static final Gson GSON=new Gson();private static final dev.hudinfo.theme.ThemeManager THEMES=new dev.hudinfo.theme.ThemeManager();
    private static final Map<String, NativePanelOptions.Field> BY_KEY = FIELDS.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(NativePanelOptions.Field::key, f -> f));
    // The schema has only primitive leaves. No live configuration, screen or language is retained.
    private static final Map<String, JsonPrimitive> DEFAULTS = FIELDS.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(NativePanelOptions.Field::key,
                    f -> GSON.toJsonTree(f.fallback()).getAsJsonPrimitive()));
    private final Map<String, JsonElement> values = new HashMap<>();

    private static int groupOf(JsonObject local) {
        if (local == null || !local.has("group")) return 0;
        try { return Math.clamp(local.get("group").getAsInt(), 0, 3); }
        catch (RuntimeException invalid) { return 0; }
    }

    /** Resolve one inspector field without serializing a configuration to mask child scopes. */
    public static JsonElement scoped(HudConfig c, String scope, String key) {
        var field = BY_KEY.get(key);
        if (field == null) return null;
        var local = section(c, "LOCAL", false);
        var global = child(c.indicatorTheme, "tooltip");
        var group = "GLOBAL".equals(scope) ? null
                : child(child(c.indicatorTheme, "tooltipGroups"), Integer.toString(groupOf(local)));
        return resolve(c, field, "LOCAL".equals(scope) ? local : null, group, global);
    }

    private static JsonElement resolve(HudConfig c, NativePanelOptions.Field field, JsonObject local,
                                       JsonObject group, JsonObject global) {
        String key = field.key();
        var value = local != null && local.has(key) ? local.get(key)
                : group != null && group.has(key) && !key.equals("group") ? group.get(key)
                : global == null ? null : global.get(key);
        if (value != null && valid(field, value)) return value;
        if (key.equals("background") || key.equals("border")) {
            var m = c.modules.get(ID);
            var style = THEMES.resolve(c, m == null ? new HudConfig.Module() : m);
            return new JsonPrimitive(key.equals("background") ? style.background : style.border);
        }
        return DEFAULTS.get(key);
    }

    public TooltipOptions(HudConfig c) {
        var local = section(c, "LOCAL", false);
        var global = child(c.indicatorTheme, "tooltip");
        var group = child(child(c.indicatorTheme, "tooltipGroups"), Integer.toString(groupOf(local)));
        for (var field : FIELDS) values.put(field.key(), resolve(c, field, local, group, global));
    }
 private static boolean valid(NativePanelOptions.Field f,JsonElement v){try{return switch(f.kind()){case BOOLEAN->v.isJsonPrimitive()&&v.getAsJsonPrimitive().isBoolean();case NUMBER->Double.isFinite(v.getAsDouble())&&v.getAsDouble()>=f.min()&&v.getAsDouble()<=f.max();case COLOR->v.getAsString().matches("[0-9a-fA-F]{6}");case CHOICE->f.choices().contains(v.getAsString());};}catch(RuntimeException e){return false;}}
 public JsonElement value(String k){return values.get(k);}public String text(String k){if(k.equals("detail")){var mode=value("informationMode").getAsString();if(mode.equals("COMPACT"))return "COMPACT";if(mode.equals("DETAILED"))return "DETAILED";}return value(k).getAsString();}public double number(String k){return value(k).getAsDouble();}public int integer(String k){return (int)number(k);}public boolean flag(String k){return value(k).getAsBoolean();}
 public static JsonObject child(JsonObject o,String k){return o!=null&&o.has(k)&&o.get(k).isJsonObject()?o.getAsJsonObject(k):null;}
 private static JsonObject edit(JsonObject o,String k){var v=child(o,k);if(v==null){v=new JsonObject();o.add(k,v);}return v;}
 public static JsonObject section(HudConfig c,String scope,boolean create){if(scope.equals("LOCAL")){var m=create?c.module(ID):c.modules.get(ID);return m==null?null:m.settings;}if(c.indicatorTheme==null){if(!create)return null;c.indicatorTheme=new JsonObject();}if(scope.equals("GLOBAL"))return create?edit(c.indicatorTheme,"tooltip"):child(c.indicatorTheme,"tooltip");var all=create?edit(c.indicatorTheme,"tooltipGroups"):child(c.indicatorTheme,"tooltipGroups");int n=groupOf(section(c,"LOCAL",false));return all==null?null:create?edit(all,""+n):child(all,""+n);}
 public static String source(HudConfig c,String key){var l=section(c,"LOCAL",false);if(l!=null&&l.has(key))return "LOCAL";var g=section(c,"GROUP",false);if(!key.equals("group")&&g!=null&&g.has(key))return "GROUP";var a=section(c,"GLOBAL",false);return a!=null&&a.has(key)?"GLOBAL":"DEFAULT";}
 private static NativePanelOptions.Field choice(String k,String d,String...v){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.CHOICE,d,0,0,0,List.of(v),"behavior");}private static NativePanelOptions.Field num(String k,double d,double lo,double hi,double step){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.NUMBER,d,lo,hi,step,List.of(),"layout");}private static NativePanelOptions.Field color(String k,String d){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.COLOR,d,0,0,0,List.of(),"theme");}private static NativePanelOptions.Field flag(String k,boolean d){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.BOOLEAN,d,0,0,0,List.of(),"behavior");}
}
