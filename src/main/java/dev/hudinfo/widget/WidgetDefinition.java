package dev.hudinfo.widget;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;
import dev.hudinfo.studio.ContextRule;

/** Immutable, bounded presentation data. No executable expressions or external resource loading. */
public record WidgetDefinition(String id,String name,String description,Direction direction,int width,int gap,int padding,
                               boolean card,ContextRule.Rule visibility,boolean explicitCoexistence,List<Node> components) {
    public static final int MAX_NODES=24,MAX_DEPTH=3,MAX_INSTANCES=32;
    public enum Direction { VERTICAL,HORIZONTAL }
    public enum Kind { TEXT,NUMBER,ROW,BAR,ICON,ITEM,GROUP,SPACE,SEPARATOR }
    public enum Format { VALUE,CURRENT_MAX,PERCENT }
    public record Node(Kind kind,String binding,String label,String text,String item,String icon,String color,
                       Format format,boolean hideMissing,int size,Direction direction,List<Node> children){}
    public WidgetDefinition { components=List.copyOf(components); }
    public static long validations;
    public static WidgetDefinition parse(JsonObject j)throws IOException {
        validations++;
        prohibited(j);
        if(number(j,"schemaVersion",0,1,1)!=1||!text(j,"kind","",16).equals("widget"))throw bad("Unsupported widget schema/kind");
        String id=text(j,"id","",128);if(!id.matches("[a-z0-9_.-]{1,40}:[a-z0-9_./-]{1,80}")||id.contains("..")||id.startsWith("builtin:")||id.startsWith("archui:")||id.endsWith("/"))throw bad("Reserved/invalid widget id");
        var layout=object(j,"layout");int[] count={0};
        var nodes=nodes(j.get("components"),0,count);if(nodes.isEmpty())throw bad("Add at least one component");
        String name=text(j,"displayName","Custom",80);if(name.isBlank())throw bad("Empty name");
        return new WidgetDefinition(id,name,text(j,"description","",512),choice(layout,"direction",Direction.VERTICAL,Direction.class),
            number(layout,"width",180,64,320),number(layout,"gap",4,0,12),number(layout,"padding",6,2,16),flag(layout,"card",true),
            choice(j,"visibility",ContextRule.Rule.ALWAYS,ContextRule.Rule.class),choice(j,"coexistence",Coexistence.AVOID_BUILTIN,Coexistence.class)==Coexistence.EXPLICIT,nodes);
    }
    enum Coexistence { AVOID_BUILTIN,EXPLICIT }
    private static List<Node> nodes(JsonElement raw,int depth,int[] count)throws IOException {
        if(depth>MAX_DEPTH||!(raw instanceof JsonArray a))throw bad("Invalid component tree/depth");var result=new ArrayList<Node>();
        for(var value:a){if(++count[0]>MAX_NODES||!(value instanceof JsonObject j))throw bad("Too many/invalid components");prohibited(j);
            Kind kind=choice(j,"type",null,Kind.class);String binding=text(j,"binding","",80),item=text(j,"item","",128);
            var format=choice(j,"format",Format.VALUE,Format.class);var meta=WidgetBindings.catalog().get(binding);
            if(!binding.isEmpty()&&(meta==null||!meta.components().contains(kind)))throw bad("Unknown/incompatible binding: "+binding+" / "+kind);
            if(Set.of(Kind.NUMBER,Kind.ROW,Kind.BAR,Kind.ITEM).contains(kind)&&binding.isEmpty())throw bad("Binding required: "+kind);
            if(format!=Format.VALUE&&(meta==null||meta.type()!=WidgetBindings.Type.RATIO))throw bad("Ratio format requires current/max data");
            if(binding.equals("inventory.count")&&!item.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw bad("Inventory count needs a registry item id");
            if(!item.isEmpty()&&(item.contains("..")||!binding.equals("inventory.count")))throw bad("Invalid item parameter");
            String icon=text(j,"icon","health",32);if(!WidgetBindings.ICONS.containsKey(icon))throw bad("Unknown semantic icon");
            String color=text(j,"color","",6);if(!color.isEmpty()&&!color.matches("[0-9a-fA-F]{6}"))throw bad("Invalid color");
            var children=kind==Kind.GROUP?nodes(j.get("components"),depth+1,count):List.<Node>of();
            if(kind!=Kind.GROUP&&j.has("components"))throw bad("Only groups contain components");
            result.add(new Node(kind,binding,text(j,"label","",80),text(j,"text","",160),item,icon,color,format,flag(j,"hideMissing",true),number(j,"size",defaultSize(kind),1,32),choice(j,"direction",Direction.VERTICAL,Direction.class),List.copyOf(children)));
        }return List.copyOf(result);
    }
    public static int defaultSize(Kind kind){return kind==Kind.ITEM?16:kind==Kind.SPACE?4:12;}
    static void prohibited(JsonObject j)throws IOException {for(String key:List.of("script","java","javascript","class","jar","command","url","file","path","texture"))if(j.has(key))throw bad("Executable/external content is unsupported: "+key);}
    public static JsonObject object(JsonObject j,String k)throws IOException {if(!j.has(k))return new JsonObject();if(!(j.get(k) instanceof JsonObject o))throw bad("Invalid object: "+k);return o;}
    public static String text(JsonObject j,String k,String fallback,int max)throws IOException {if(!j.has(k))return fallback;if(!(j.get(k) instanceof JsonPrimitive p)||!p.isString())throw bad("Invalid text: "+k);String s=p.getAsString();if(s.length()>max||s.codePoints().anyMatch(Character::isISOControl))throw bad("Text limit: "+k);return s;}
    static boolean flag(JsonObject j,String k,boolean d)throws IOException {if(!j.has(k))return d;if(!(j.get(k) instanceof JsonPrimitive p)||!p.isBoolean())throw bad("Invalid boolean: "+k);return p.getAsBoolean();}
    static int number(JsonObject j,String k,int d,int min,int max)throws IOException {if(!j.has(k))return d;try{if(!j.get(k).isJsonPrimitive()||!j.get(k).getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();var n=j.get(k).getAsBigDecimal();int v=n.intValueExact();if(v<min||v>max)throw new IllegalArgumentException();return v;}catch(RuntimeException e){throw bad("Invalid numeric range: "+k);}}
    static <T extends Enum<T>> T choice(JsonObject j,String k,T d,Class<T> type)throws IOException {if(!j.has(k)){if(d==null)throw bad("Missing: "+k);return d;}try{return Enum.valueOf(type,text(j,k,"",48));}catch(IllegalArgumentException e){throw bad("Unsupported: "+k);}}
    static IOException bad(String text){return new IOException(text);}
    public static JsonObject component(Kind type,String binding){var n=new JsonObject();n.addProperty("type",type.name());if(binding!=null&&!binding.isEmpty())n.addProperty("binding",binding);return n;}
    public static JsonObject example(String id,String name,int variant){
        var j=new JsonObject();j.addProperty("schemaVersion",1);j.addProperty("kind","widget");j.addProperty("id",id);j.addProperty("displayName",name);j.addProperty("description","ArchUI declarative HUD composition");j.addProperty("coexistence","EXPLICIT");
        var l=new JsonObject();l.addProperty("direction","VERTICAL");l.addProperty("width",180);l.addProperty("gap",4);l.addProperty("padding",6);l.addProperty("card",true);j.add("layout",l);var a=new JsonArray();
        if(variant==1){a.add(component(Kind.ITEM,"held.item"));a.add(component(Kind.TEXT,"held.name"));var n=component(Kind.ROW,"held.durability");n.addProperty("format","CURRENT_MAX");a.add(n);a.add(component(Kind.BAR,"held.durability"));j.addProperty("visibility","HOLDING_ITEM");}
        else if(variant==2){a.add(component(Kind.TEXT,"target.entity.name"));a.add(component(Kind.ROW,"target.entity.health"));a.add(component(Kind.BAR,"target.entity.health"));j.addProperty("visibility","TARGET_ENTITY");}
        else {var n=component(Kind.ROW,"player.health");n.addProperty("label","HP");n.addProperty("format","CURRENT_MAX");a.add(n);a.add(component(Kind.BAR,"player.health"));n=component(Kind.ROW,"player.hunger");n.addProperty("label","Food");a.add(n);j.addProperty("visibility","ALWAYS");}
        j.add("components",a);return j;
    }
}
