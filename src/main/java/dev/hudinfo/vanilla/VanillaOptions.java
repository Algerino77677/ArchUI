package dev.hudinfo.vanilla;

import com.google.gson.*;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.Anchor;
import java.io.IOException;
import java.util.Set;

/** Optional v2 extension. Invalid local values fail open; profile imports reject them. */
public record VanillaOptions(boolean enabled,boolean visible,boolean positioned,Anchor anchor,double x,double y,double scale) {
    public static final VanillaOptions DEFAULT=new VanillaOptions(false,true,false,Anchor.BOTTOM,0,0,1);
    private static final Set<String> FIELDS=Set.of("enabled","visible","positioned","anchor","x","y","scale","status");
    public static VanillaOptions read(HudConfig config,VanillaPart part){
        try{return parse(config.vanillaHud,part);}catch(IOException|RuntimeException ex){return DEFAULT;}
    }
    private static VanillaOptions parse(JsonElement root,VanillaPart part)throws IOException{
        if(root==null||root.isJsonNull())return DEFAULT;
        if(!root.isJsonObject())throw new IOException("Invalid vanilla HUD section");
        JsonElement value=root.getAsJsonObject().get(part.id);if(value==null)return DEFAULT;
        if(!value.isJsonObject())throw new IOException("Invalid adapter: "+part.id);
        JsonObject o=value.getAsJsonObject();
        if(!part.panel())StatusOptions.validate(o.get("status"),part);
        else NativePanelOptions.validateSection(StatusOptions.child(o,"status"),part);
        boolean enabled=bool(o,"enabled",false),visible=bool(o,"visible",true),positioned=bool(o,"positioned",false);
        Anchor anchor=Anchor.BOTTOM;
        if(o.has("anchor")){if(!o.get("anchor").isJsonPrimitive()||!o.getAsJsonPrimitive("anchor").isString())throw new IOException("Invalid anchor");try{anchor=Anchor.valueOf(o.get("anchor").getAsString());}catch(IllegalArgumentException ex){throw new IOException("Invalid anchor",ex);}}
        return new VanillaOptions(enabled,visible,positioned,anchor,number(o,"x",0,-1,1),number(o,"y",0,-1,1),number(o,"scale",1,.5,3));
    }
    private static boolean bool(JsonObject o,String key,boolean fallback)throws IOException{
        if(!o.has(key))return fallback;var v=o.get(key);if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isBoolean())throw new IOException("Invalid "+key);return v.getAsBoolean();
    }
    private static double number(JsonObject o,String key,double fallback,double min,double max)throws IOException{
        if(!o.has(key))return fallback;var v=o.get(key);if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IOException("Invalid "+key);double n=v.getAsDouble();if(!Double.isFinite(n)||n<min||n>max)throw new IOException("Invalid "+key);return n;
    }
    public static void validate(JsonElement root)throws IOException{for(var p:VanillaPart.values())parse(root,p);}
    public void write(HudConfig c,VanillaPart p){
        JsonObject root=c.vanillaHud!=null&&c.vanillaHud.isJsonObject()?c.vanillaHud.getAsJsonObject():new JsonObject();
        JsonObject o=root.has(p.id)&&root.get(p.id).isJsonObject()?root.getAsJsonObject(p.id):new JsonObject();
        o.addProperty("enabled",enabled);o.addProperty("visible",visible);o.addProperty("positioned",positioned);o.addProperty("anchor",anchor.name());o.addProperty("x",x);o.addProperty("y",y);o.addProperty("scale",scale);root.add(p.id,o);c.vanillaHud=root;
    }
    public HudConfig.Layout layout(){var l=new HudConfig.Layout();l.anchor=anchor;l.x=x;l.y=y;l.scale=scale;return l;}
    public VanillaOptions positioned(HudConfig.Layout l){return new VanillaOptions(true,visible,true,l.anchor,l.x,l.y,l.scale);}
    public VanillaOptions resetPosition(){return new VanillaOptions(enabled,visible,false,Anchor.BOTTOM,0,0,1);}
    /** Keep only unknown adapter IDs/fields from the old document, never resurrect known settings. */
    public static JsonObject retainUnknown(JsonElement old,JsonElement next){
        JsonObject result=next!=null&&next.isJsonObject()?next.getAsJsonObject().deepCopy():new JsonObject();
        if(old==null||!old.isJsonObject())return result;
        for(var e:old.getAsJsonObject().entrySet()){
            if (dev.hudinfo.config.PointerOptions.IDS.contains(e.getKey()) && e.getValue().isJsonObject()) {
                var current = StatusOptions.child(result, e.getKey());
                if (current == null) current = new JsonObject();
                for (var field : e.getValue().getAsJsonObject().entrySet()) {
                    String name = field.getKey();
                    if (!dev.hudinfo.config.PointerOptions.THEME.contains(name)
                            && !dev.hudinfo.config.PointerOptions.LAYOUT.contains(name)
                            && !dev.hudinfo.config.PointerOptions.BEHAVIOR.contains(name) && !current.has(name))
                        current.add(name, field.getValue().deepCopy());
                }
                if (!current.isEmpty()) result.add(e.getKey(), current);
                continue;
            }
            VanillaPart owner=null;for(var p:VanillaPart.values())if(p.id.equals(e.getKey()))owner=p;boolean known=owner!=null;
            if(!known){if(!result.has(e.getKey()))result.add(e.getKey(),e.getValue().deepCopy());continue;}
            if(!e.getValue().isJsonObject())continue;
            JsonObject target=result.has(e.getKey())&&result.get(e.getKey()).isJsonObject()?result.getAsJsonObject(e.getKey()):new JsonObject();
            for(var field:e.getValue().getAsJsonObject().entrySet())if(!FIELDS.contains(field.getKey())&&!target.has(field.getKey()))target.add(field.getKey(),field.getValue().deepCopy());
            var future=StatusOptions.retainUnknown(StatusOptions.child(e.getValue().getAsJsonObject(),"status"),StatusOptions.child(target,"status"),owner);if(!future.isEmpty())target.add("status",future);
            if(!target.isEmpty())result.add(e.getKey(),target);
        }return result;
    }
}
