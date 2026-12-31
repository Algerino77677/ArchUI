package dev.hudinfo.vanilla;

import com.google.gson.*;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.theme.*;
import java.util.*;
import java.io.IOException;

/** Additive v2 leaves, split by existing StatusProfiles. Reading never creates persisted sections. */
public final class NativePanelOptions {
    public enum Style { VANILLA, HORIZONTAL, SEGMENTED, COMPACT, NUMERIC, HYBRID }
    public enum Kind { BOOLEAN, NUMBER, CHOICE, COLOR }
    public record Field(String key,Kind kind,Object fallback,double min,double max,double step,List<String> choices,String scope) {}
    private static Field num(String k,double v,double min,double max,double step,String s){return new Field(k,Kind.NUMBER,v,min,max,step,List.of(),s);}
    private static Field flag(String k,boolean v,String s){return new Field(k,Kind.BOOLEAN,v,0,0,0,List.of(),s);}
    private static Field color(String k,String v){return new Field(k,Kind.COLOR,v,0,0,0,List.of(),"theme");}
    private static Field choice(String k,String v,String s,String... values){return new Field(k,Kind.CHOICE,v,0,0,0,List.of(values),s);}
    private static final Gson GSON=new Gson();
    private static final List<Field> BOSS=createFields(VanillaPart.BOSS_BAR),SCORES=createFields(VanillaPart.SCOREBOARD);
    public static List<Field> fields(VanillaPart part){if(part.contextual())return NativeContextHud.fields(part);if(part.tab())return NativeTabList.fields(part);if(part.message())return NativeMessages.fields(part);return part==VanillaPart.BOSS_BAR?BOSS:SCORES;}
    private static List<Field> createFields(VanillaPart part){
        var out=new ArrayList<>(List.of(choice("panelStyle","VANILLA","theme",part==VanillaPart.BOSS_BAR?new String[]{"VANILLA","HORIZONTAL","SEGMENTED","COMPACT","NUMERIC","HYBRID"}:new String[]{"VANILLA","COMPACT","HYBRID"}),
            num("panelWidth",part==VanillaPart.BOSS_BAR?182:160,60,400,1,"layout"),num("padding",4,0,16,1,"layout"),
            num("gap",part==VanillaPart.BOSS_BAR?8:2,0,30,1,"layout"),num("textScale",1,.5,2,.05,"layout"),
            num("opacity",1,0,1,.05,"theme"),num("backgroundOpacity",.65,0,1,.05,"theme"),
            color("panelBackground","101522"),color("panelBorder","9C79DB"),color("textColor","FFFFFF"),
            flag("showBackground",true,"theme"),flag("showBorder",true,"theme"),flag("showTitle",true,"behavior"),
            choice("textAlign","START","layout","START","CENTER","END"),num("group",0,0,3,1,"layout"),
            num("priority",part==VanillaPart.BOSS_BAR?90:70,0,100,1,"layout")));
        if(part==VanillaPart.BOSS_BAR)out.addAll(List.of(num("panelHeight",8,3,40,1,"layout"),flag("horizontal",false,"layout"),flag("reverse",false,"layout"),
            flag("nativeColor",true,"theme"),color("fillColor","A879FF"),flag("showPercent",true,"behavior"),
            choice("titlePosition","ABOVE","layout","ABOVE","BELOW","INLINE"),num("demoBosses",3,1,5,1,"behavior")));
        else out.addAll(List.of(color("titleColor","67E8C1"),flag("showScores",true,"behavior"),flag("autoWidth",true,"layout"),num("maxHeight",.65,.2,.9,.05,"layout"),
            choice("longText","TRUNCATE","layout","TRUNCATE","WRAP"),choice("titleStyle","ACCENT","theme","NATIVE","ACCENT","BOLD"),
            choice("scoreStyle","NATIVE","theme","NATIVE","ACCENT","PILL")));
        return List.copyOf(out);
    }
    private final JsonObject values;
    private NativePanelOptions(JsonObject values){this.values=values;}
    public static JsonObject local(HudConfig c,VanillaPart p,String scope){return StatusOptions.child(StatusOptions.section(c,p),scope);}
    public static JsonObject group(HudConfig c,int id){var groups=StatusOptions.child(c.indicatorTheme,"nativePanelGroups");return StatusOptions.child(groups,Integer.toString(id));}
    public static JsonObject editGroup(HudConfig c,int id){if(c.indicatorTheme==null)c.indicatorTheme=new JsonObject();var all=StatusOptions.child(c.indicatorTheme,"nativePanelGroups");if(all==null){all=new JsonObject();c.indicatorTheme.add("nativePanelGroups",all);}var group=StatusOptions.child(all,Integer.toString(id));if(group==null){group=new JsonObject();all.add(Integer.toString(id),group);}return group;}
    public static NativePanelOptions read(HudConfig c,VanillaPart p){
        var values=new JsonObject();var parent=p.tabChild()?read(c,(p==VanillaPart.TAB_AVATAR||p==VanillaPart.TAB_NAME||p==VanillaPart.TAB_PING||p==VanillaPart.TAB_SCORE)?VanillaPart.TAB_ROWS:VanillaPart.PLAYER_LIST):(p==VanillaPart.TITLE||p==VanillaPart.SUBTITLE)?read(c,VanillaPart.TITLES):null;var style=new ThemeManager().resolve(c,new HudConfig.Module());int groupId=0;
        var layout=local(c,p,"layout");if(layout!=null&&layout.has("group"))try{groupId=Math.clamp(layout.get("group").getAsInt(),0,3);}catch(RuntimeException ignored){}
        var group=groupId==0?null:group(c,groupId);
        for(var f:fields(p)){
            JsonElement value=GSON.toJsonTree(f.fallback());
            if(f.key().equals("panelBackground"))value=new JsonPrimitive(style.background);
            if(f.key().equals("panelBorder"))value=new JsonPrimitive(style.border);
            if(f.key().equals("titleColor"))value=new JsonPrimitive(style.accent);
            if(f.key().equals("fillColor"))value=new JsonPrimitive(style.accent);
            if(f.key().equals("textColor"))value=new JsonPrimitive(style.text);
            if(parent!=null&&f.scope().equals("theme")&&parent.value(f.key())!=null)value=parent.value(f.key());
            if(f.scope().equals("theme")&&group!=null&&group.has(f.key())&&valid(f,group.get(f.key())))value=group.get(f.key());
            var local=local(c,p,f.scope());if(local!=null&&local.has(f.key())&&valid(f,local.get(f.key())))value=local.get(f.key());values.add(f.key(),value);
        }if(p.contextual()){var l=local(c,p,"layout");var b=local(c,p,"behavior");var t=local(c,p,"theme");String mode=values.get("panelStyle").getAsString();if(p!=VanillaPart.OFFHAND){if((b==null||!b.has("showValue"))&&mode.equals("NUMERIC"))values.addProperty("showValue",true);if(l==null||!l.has("panelWidth")){if(mode.equals("CIRCULAR"))values.addProperty("panelWidth",24);else if(mode.equals("COMPACT"))values.addProperty("panelWidth",90);}if((t==null||!t.has("showBackground"))&&mode.equals("MINIMAL"))values.addProperty("showBackground",false);}
        }if(p.tab()){var mode=values.get("panelStyle").getAsString();var l=local(c,p,"layout");if(l==null||!l.has("rowHeight"))if(p==VanillaPart.PLAYER_LIST)values.addProperty("rowHeight",mode.equals("COMPACT")?10:mode.equals("MODERN")?16:12);var t=local(c,p,"theme");if(t!=null&&t.has("textColor")&&!t.has("nativeTextColor"))values.addProperty("nativeTextColor",false);}
        if(p.message()){
            String mode=values.get("panelStyle").getAsString();var l=local(c,p,"layout");var t=local(c,p,"theme");
            if(l==null||!l.has("textScale")){double scale=p==VanillaPart.TITLE?(mode.equals("COMPACT")?2.5:mode.equals("MINIMAL")?3.5:4):p==VanillaPart.SUBTITLE?(mode.equals("COMPACT")?1.25:mode.equals("MINIMAL")?1.5:2):p==VanillaPart.ACTION_BAR&&mode.equals("COMPACT")?.85:1;values.addProperty("textScale",scale);}
            if(l==null||!l.has("padding"))values.addProperty("padding",mode.equals("VANILLA")||mode.equals("COMPACT")?0:mode.equals("STYLED")||mode.equals("CINEMATIC")?5:2);
            if(t!=null&&t.has("textColor")&&!t.has("nativeTextColor"))values.addProperty("nativeTextColor",false);
            if(parent==null&&(mode.equals("STYLED")||mode.equals("CINEMATIC")))for(String flag:List.of("showBackground","showBorder"))if((t==null||!t.has(flag))&&(group==null||!group.has(flag)))values.addProperty(flag,true);
        }return new NativePanelOptions(values);
    }
    public static boolean valid(Field f,JsonElement v){try{return v!=null&&v.isJsonPrimitive()&&switch(f.kind()){
        case BOOLEAN->v.getAsJsonPrimitive().isBoolean();case COLOR->v.getAsString().matches("[A-Fa-f0-9]{6}");
        case CHOICE->f.choices().contains(v.getAsString());case NUMBER->v.getAsJsonPrimitive().isNumber()&&Double.isFinite(v.getAsDouble())&&v.getAsDouble()>=f.min()&&v.getAsDouble()<=f.max();};}catch(RuntimeException ex){return false;}}
    public static void validate(HudConfig c,VanillaPart p)throws IOException{validateSection(StatusOptions.section(c,p),p);}
    public static void validateSection(JsonObject status,VanillaPart p)throws IOException{for(var f:fields(p)){var section=StatusOptions.child(status,f.scope());if(section!=null&&section.has(f.key())&&!valid(f,section.get(f.key())))throw new IOException("Invalid native panel "+f.key());}}
    @Override public boolean equals(Object value){return value instanceof NativePanelOptions o&&values.equals(o.values);}
    @Override public int hashCode(){return values.hashCode();}
    public JsonElement value(String key){return values.get(key);}public double number(String k){return value(k).getAsDouble();}public int integer(String k){return (int)Math.round(number(k));}public boolean flag(String k){return value(k).getAsBoolean();}public String text(String k){return value(k).getAsString();}public Style style(){return Style.valueOf(text("panelStyle"));}
    public int color(String k){return ThemeStyle.argb(text(k),number("opacity"));}
}
