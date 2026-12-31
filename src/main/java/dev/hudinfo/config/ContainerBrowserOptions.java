package dev.hudinfo.config;

import com.google.gson.JsonObject;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;

/** Optional policy and independent Studio geometry. Unknown JSON fields are retained by editors. */
public record ContainerBrowserOptions(boolean enabled,boolean navigation,boolean hover,boolean pinned,Order order) {
    public enum Order { SLOT, NAME, COUNT, TYPE, DURABILITY }
    public static final String HOVER="container_browser",PINNED="pinned_browser";
    public static boolean role(String role){return HOVER.equals(role)||PINNED.equals(role);}
    public static JsonObject object(JsonObject j,String key){return j!=null&&j.has(key)&&j.get(key).isJsonObject()?j.getAsJsonObject(key):null;}
    public static JsonObject editObject(JsonObject j,String key){var o=object(j,key);if(o==null){o=new JsonObject();j.add(key,o);}return o;}
    public static JsonObject preview(JsonObject settings){return editObject(settings,"containerPreview");}
    public static JsonObject edit(JsonObject settings){return editObject(preview(settings),"browser");}
    public static JsonObject geometry(JsonObject settings,String role){return editObject(editObject(preview(settings),"browserLayout"),role);}
    public static ContainerBrowserOptions read(JsonObject settings){var j=object(ContainerPreviewOptions.section(settings),"browser");return new ContainerBrowserOptions(b(j,"enabled",false),b(j,"navigation",true),b(j,"hover",true),b(j,"pinned",true),e(j,"order",Order.SLOT));}
    public static Geometry layout(JsonObject settings,String role){var j=object(object(ContainerPreviewOptions.section(settings),"browserLayout"),role);return new Geometry(b(j,"enabled",false),e(j,"anchor",Anchor.TOP_LEFT),n(j,"x",.01,-2,2),n(j,"y",.1,-2,2),(int)n(j,"width",184,100,600),(int)n(j,"height",230,120,600),n(j,"scale",1,.5,2),(int)n(j,"columns",9,1,16),(int)n(j,"cellSize",18,12,36),(int)n(j,"spacing",0,0,12));}
    public record Geometry(boolean enabled,Anchor anchor,double x,double y,int width,int height,double scale,int columns,int cellSize,int spacing){
        public Rect bounds(int w,int h,int safe){int rw=Math.max(100,(int)Math.ceil(width*scale)),rh=Math.max(140,(int)Math.ceil(height*scale));return new Rect((int)Math.round(safe+(w-2*safe-rw)*anchor.x+x*(w-2*safe)),(int)Math.round(safe+(h-2*safe-rh)*anchor.y+y*(h-2*safe)),rw,rh);}
        public double[] move(double left,double top,int w,int h,int safe){var r=bounds(w,h,safe);return new double[]{(left-safe-(w-2*safe-r.width())*anchor.x)/Math.max(1,w-2*safe),(top-safe-(h-2*safe-r.height())*anchor.y)/Math.max(1,h-2*safe)};}
    }
    private static boolean b(JsonObject j,String k,boolean d){if(j==null||!j.has(k)||j.get(k).isJsonNull())return d;try{return j.getAsJsonPrimitive(k).isBoolean()?j.get(k).getAsBoolean():d;}catch(RuntimeException ex){return d;}}
    private static double n(JsonObject j,String k,double d,double min,double max){if(j==null||!j.has(k)||j.get(k).isJsonNull())return d;try{return j.getAsJsonPrimitive(k).isNumber()?HudConfig.clamp(j.get(k).getAsDouble(),min,max,d):d;}catch(RuntimeException ex){return d;}}
    private static <T extends Enum<T>> T e(JsonObject j,String k,T d){if(j==null||!j.has(k)||j.get(k).isJsonNull())return d;try{return Enum.valueOf(d.getDeclaringClass(),j.get(k).getAsString());}catch(RuntimeException ex){return d;}}
}
