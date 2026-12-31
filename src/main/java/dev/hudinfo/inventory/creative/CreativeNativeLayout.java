package dev.hudinfo.inventory.creative;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import java.util.*;
import net.minecraft.world.item.CreativeModeTab.Type;

/** Immutable projections of the native surface and optional disjoint slot groups. */
public record CreativeNativeLayout(Rect source,Rect bounds,double scale,boolean valid,String error,Map<String,Pane> panes,Type type){
    public static final List<String> ROLES=List.of("surface","catalog","hotbar","player","armor","offhand","trash");
    public record Pane(Rect source,Rect bounds,double scale){
        public double nativeX(double x,int left){return left+source.x()+(x-bounds.x())/scale;}public double nativeY(double y,int top){return top+source.y()+(y-bounds.y())/scale;}
    }
    public CreativeNativeLayout{panes=Map.copyOf(panes);}
    public CreativeNativeLayout(Rect source,Rect bounds,double scale,boolean valid,String error){this(source,bounds,scale,valid,error,Map.of(),Type.CATEGORY);}
    public static String role(Type type,int id){if(type!=Type.INVENTORY)return id<45?"catalog":"hotbar";return id<5?null:id<9?"armor":id==45?"offhand":id==46?"trash":id>=36?"hotbar":"player";}
    public static int slotX(Type type,int id){return type!=Type.INVENTORY?9+(id<45?id%9:id-45)*18:id<5?-2000:id<9?54+(id-5)/2*54:id==45?35:id==46?173:9+(id-9)%9*18;}
    public static int slotY(Type type,int id){return type!=Type.INVENTORY?id<45?18+id/9*18:112:id<5?-2000:id<9?6+(id-5)%2*27:id==45?20:id>=36?112:54+(id-9)/9*18;}
    public static Rect source(String role){return switch(role){case "catalog"->new Rect(5,14,184,116);case "hotbar"->new Rect(5,108,168,24);case "player"->new Rect(5,50,168,60);case "armor"->new Rect(50,2,78,51);case "offhand"->new Rect(31,16,24,24);case "trash"->new Rect(169,108,24,24);default->throw new IllegalArgumentException(role);};}
    public static Rect source(int width,int left){return new Rect(-24,-52,Math.max(243,width-left+17),236);}
    public static CreativeNativeLayout solve(JsonObject settings,int width,int height,int left,InventoryStudioOptions studio,InventoryStudioLayout panels){
        return solve(settings,width,height,left,studio,panels,Type.CATEGORY);
    }
    public static CreativeNativeLayout solve(JsonObject settings,int width,int height,int left,InventoryStudioOptions studio,InventoryStudioLayout panels,Type type){
        var p=NativeWidgetOptions.read(settings,"surface");if(ROLES.stream().noneMatch(r->NativeWidgetOptions.read(settings,r).enabled()))return null;
        var source=source(width,left);var safe=InventoryStudioLayout.safe(width,height,studio.safeArea());double scale=p.scale();int w=(int)Math.ceil(source.width()*scale),h=(int)Math.ceil(source.height()*scale);
        var r=new Rect((int)Math.round(safe.x()+(safe.width()-w)*p.anchor().x+p.x()*safe.width()),(int)Math.round(safe.y()+(safe.height()-h)*p.anchor().y+p.y()*safe.height()),w,h);String error="";
        if(!NativeWidgetOptions.valid(settings.get("nativeWidgets"))||!Double.isFinite(scale))error="size";
        if(r.x()<safe.x()||r.y()<safe.y()||r.x()+w>safe.x()+safe.width()||r.y()+h>safe.y()+safe.height())error="safe_area";
        for(var part:panels.ordered(studio))if(part!=InventoryPart.PINNED&&r.intersects(panels.get(part)))error="native_overlap";
        if(!p.enabled())error="native_overlap";
        var panes=new LinkedHashMap<String,Pane>();for(String role:ROLES)if(!role.equals("surface")&&NativeWidgetOptions.read(settings,role).enabled()&&(role.equals("catalog")?type!=Type.INVENTORY:role.equals("hotbar")||type==Type.INVENTORY)){
            var option=NativeWidgetOptions.read(settings,role);var src=source(role);var base=option.relative()==NativeWidgetOptions.Relative.SURFACE?r:safe;int pw=(int)Math.ceil(src.width()*option.scale()),ph=(int)Math.ceil(src.height()*option.scale());var target=new Rect((int)Math.round(base.x()+(base.width()-pw)*option.anchor().x+option.x()*base.width()),(int)Math.round(base.y()+(base.height()-ph)*option.anchor().y+option.y()*base.height()),pw,ph);var pane=new Pane(src,target,option.scale());panes.put(role,pane);
            if(target.x()<safe.x()||target.y()<safe.y()||target.x()+pw>safe.x()+safe.width()||target.y()+ph>safe.y()+safe.height()||target.intersects(r))error="native_overlap";
            for(var part:panels.ordered(studio))if(part!=InventoryPart.PINNED&&target.intersects(panels.get(part)))error="native_overlap";
        }
        for(var a:panes.entrySet())for(var b:panes.entrySet())if(!a.getKey().equals(b.getKey())&&a.getValue().bounds().intersects(b.getValue().bounds()))error="panel_overlap";
        return new CreativeNativeLayout(source,r,scale,error.isEmpty(),error,panes,type);
    }
    /** Same native surface/pane model; presentation never renumbers native catalog or player slots. */
    public static CreativeNativeLayout presentation(JsonObject settings,int width,int height,int left,InventoryStudioOptions studio,Type type){
        var source=new Rect(-24,-36,243,204);
        var safe=InventoryStudioLayout.safe(width,height,studio.safeArea());
        var option=NativeWidgetOptions.read(settings,"surface");
        var raw=NativeWidgetOptions.section(settings);
        boolean explicit=raw!=null&&raw.get("surface") instanceof JsonObject;
        double scale=explicit?option.scale():Math.min(1.25,Math.min((safe.width()-8.)/source.width(),(safe.height()-8.)/source.height()));
        int w=(int)Math.ceil(source.width()*scale),h=(int)Math.ceil(source.height()*scale);
        var target=new Rect((int)Math.round(safe.x()+(safe.width()-w)*option.anchor().x+option.x()*safe.width()),(int)Math.round(safe.y()+(safe.height()-h)*option.anchor().y+option.y()*safe.height()),w,h);
        String error=scale<.5||!NativeWidgetOptions.valid(settings.get("nativeWidgets"))?"size":"";
        if(target.x()<safe.x()||target.y()<safe.y()||target.x()+w>safe.x()+safe.width()||target.y()+h>safe.y()+safe.height())error="safe_area";
        var panes=new LinkedHashMap<String,Pane>();
        for(String role:ROLES)if(!role.equals("surface")&&NativeWidgetOptions.read(settings,role).enabled()&&(role.equals("catalog")?type!=Type.INVENTORY:role.equals("hotbar")||type==Type.INVENTORY)){
            var p=NativeWidgetOptions.read(settings,role);var src=source(role);var base=p.relative()==NativeWidgetOptions.Relative.SURFACE?target:safe;
            int pw=(int)Math.ceil(src.width()*p.scale()),ph=(int)Math.ceil(src.height()*p.scale());
            var r=new Rect((int)Math.round(base.x()+(base.width()-pw)*p.anchor().x+p.x()*base.width()),(int)Math.round(base.y()+(base.height()-ph)*p.anchor().y+p.y()*base.height()),pw,ph);
            panes.put(role,new Pane(src,r,p.scale()));
            if(r.x()<safe.x()||r.y()<safe.y()||r.x()+pw>safe.x()+safe.width()||r.y()+ph>safe.y()+safe.height()||r.intersects(target))error="native_overlap";
        }
        for(var a:panes.entrySet())for(var b:panes.entrySet())if(!a.getKey().equals(b.getKey())&&a.getValue().bounds().intersects(b.getValue().bounds()))error="panel_overlap";
        return new CreativeNativeLayout(source,target,scale,error.isEmpty(),error,panes,type);
    }
    public double nativeX(double x,int left){return left+source.x()+(x-bounds.x())/scale;}
    public double nativeY(double y,int top){return top+source.y()+(y-bounds.y())/scale;}
    public int x(double x,int left){return (int)Math.round(bounds.x()+(x-left-source.x())*scale);}
    public int y(double y,int top){return (int)Math.round(bounds.y()+(y-top-source.y())*scale);}
    public Rect project(Rect r,int left,int top){int x=x(r.x(),left),y=y(r.y(),top);return new Rect(x,y,x(r.x()+r.width(),left)-x,y(r.y()+r.height(),top)-y);}
    public Rect project(String role,Rect r,int left,int top){var p=role==null?null:panes.get(role);if(p==null)return project(r,left,top);int x=(int)Math.round(p.bounds().x()+(r.x()-left-p.source().x())*p.scale()),y=(int)Math.round(p.bounds().y()+(r.y()-top-p.source().y())*p.scale());return new Rect(x,y,(int)Math.round(p.bounds().x()+(r.x()+r.width()-left-p.source().x())*p.scale())-x,(int)Math.round(p.bounds().y()+(r.y()+r.height()-top-p.source().y())*p.scale())-y);}
    public Rect group(String role){if(role.equals("surface"))return bounds;if(panes.containsKey(role))return panes.get(role).bounds();if(source.y()!=-36||role.equals("catalog")&&type==Type.INVENTORY||List.of("player","armor","offhand","trash").contains(role)&&type!=Type.INVENTORY)return null;return project(source(role),0,0);}
    public double[] move(NativeWidgetOptions.Placement p,double x,double y,int width,int height,InventoryStudioOptions studio,InventoryStudioLayout panels){
        return move("surface",p,x,y,width,height,studio,panels);
    }
    public double[] move(String role,NativeWidgetOptions.Placement p,double x,double y,int width,int height,InventoryStudioOptions studio,InventoryStudioLayout panels){
        var moving=group(role);if(moving==null)return new double[]{p.x(),p.y()};
        var safe=InventoryStudioLayout.safe(width,height,studio.safeArea());if(studio.snapGrid()){x=Math.rint(x/studio.step())*studio.step();y=Math.rint(y/studio.step())*studio.step();}
        if(studio.snapComponents()){double bx=x,by=y,dx=6,dy=6;for(var r:panels.bounds().values()){for(int e:new int[]{r.x(),r.x()+r.width()})for(int offset:new int[]{0,moving.width()})if(Math.abs(e-offset-x)<dx){dx=Math.abs(e-offset-x);bx=e-offset;}for(int e:new int[]{r.y(),r.y()+r.height()})for(int offset:new int[]{0,moving.height()})if(Math.abs(e-offset-y)<dy){dy=Math.abs(e-offset-y);by=e-offset;}}x=bx;y=by;}
        x=Math.clamp(x,safe.x(),Math.max(safe.x(),safe.x()+safe.width()-moving.width()));y=Math.clamp(y,safe.y(),Math.max(safe.y(),safe.y()+safe.height()-moving.height()));var base=!role.equals("surface")&&p.relative()==NativeWidgetOptions.Relative.SURFACE?bounds:safe;return new double[]{(x-base.x()-(base.width()-moving.width())*p.anchor().x)/Math.max(1,base.width()),(y-base.y()-(base.height()-moving.height())*p.anchor().y)/Math.max(1,base.height())};
    }
}
