package dev.hudinfo.inventory.recipe;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.container.NativeWidgetLayout;
import dev.hudinfo.inventory.container.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.InventoryStudioLayout;
import java.util.*;

/** Book-space affine geometry. Ghost/menu slots never enter this transform. */
public record RecipeBookLayout(Rect source,Rect bounds,Rect reserve,double scale,boolean valid,String error) {
    public static final String ROLE="recipe_book";
    public static Rect source(int x,int y){return new Rect(x-36,y-4,187,174);}
    public static RecipeBookLayout solve(JsonObject settings,int width,int height,int x,int y,Rect artwork,int safeArea,List<Rect> blocked,boolean narrow,boolean known){
        var p=NativeWidgetOptions.read(settings,ROLE);if(!p.enabled())return null;
        var source=source(x,y);var safe=InventoryStudioLayout.safe(width,height,safeArea);int w=(int)Math.ceil(source.width()*p.scale()),h=(int)Math.ceil(source.height()*p.scale());
        var target=new Rect((int)Math.round(safe.x()+(safe.width()-w)*p.anchor().x+p.x()*safe.width()),(int)Math.round(safe.y()+(safe.height()-h)*p.anchor().y+p.y()*safe.height()),w,h);
        var provisional=new RecipeBookLayout(source,target,target,p.scale(),true,"");var reserve=provisional.project(artwork);String error="";
        if(!NativeWidgetOptions.valid(settings.get("nativeWidgets"))||p.relative()!=NativeWidgetOptions.Relative.SCREEN)error="size";
        if(reserve.x()<safe.x()||reserve.y()<safe.y()||reserve.x()+reserve.width()>safe.x()+safe.width()||reserve.y()+reserve.height()>safe.y()+safe.height())error="safe_area";
        for(var r:blocked)if(reserve.intersects(r))error="native_overlap";
        if(narrow)error="recipe_narrow";else if(!known)error="recipe_unsupported";
        return new RecipeBookLayout(source,target,reserve,p.scale(),error.isEmpty(),error);
    }
    public double nativeX(double x){return source.x()+(x-bounds.x())/scale;}
    public double nativeY(double y){return source.y()+(y-bounds.y())/scale;}
    public int x(double x){return (int)Math.round(bounds.x()+(x-source.x())*scale);}
    public int y(double y){return (int)Math.round(bounds.y()+(y-source.y())*scale);}
    public Rect project(Rect r){int x=x(r.x()),y=y(r.y());return new Rect(x,y,x(r.x()+r.width())-x,y(r.y()+r.height())-y);}
    public static Rect union(Rect a,Rect b){int x=Math.min(a.x(),b.x()),y=Math.min(a.y(),b.y());return new Rect(x,y,Math.max(a.x()+a.width(),b.x()+b.width())-x,Math.max(a.y()+a.height(),b.y()+b.height())-y);}
    /** Detached editor contract for the native wide reflow, using the same existing solvers. */
    public static RecipeBookLayout preview(JsonObject settings,int width,int height,String context,InventoryStudioOptions studio,InventoryStudioLayout panels,Rect closed,List<Rect> extra){
        if(!RecipeBookAdapter.supportedContext(context))return null;
        var original=new Rect((width-176)/2+77,(height-166)/2,176,166);boolean movedSurface=context!=null&&NativeWidgetOptions.read(settings,"surface").enabled();var blocked=new ArrayList<Rect>(extra);if(!movedSurface){blocked.add(closed);blocked.add(original);}for(var part:panels.ordered(studio))blocked.add(panels.get(part));
        var options=context==null?InventoryOptions.read(settings):ContainerScreenOptions.read(settings);var wide=context==null?InventoryStudioLayout.solve(studio,width,height,original,extra,options):ContainerLayout.solve(studio,width,height,movedSurface?new Rect(0,0,0,0):original,options);boolean valid=panels.valid()&&wide.valid()&&options.mode()==InventoryOptions.Mode.CUSTOM_GRID;
        if(context==null){var occupied=new ArrayList<Rect>(extra);for(var part:panels.ordered(studio))occupied.add(panels.get(part));var slots=NativeSlotOptions.read(NativeSlotOptions.section(settings));var n=dev.hudinfo.inventory.studio.NativeSlotLayout.solve(slots,width,height,original,occupied,studio.safeArea());valid&=n.valid();blocked.addAll(n.groups().values());}
        else{var d=ContainerScreenAdapterRegistry.byId(context).orElseThrow();var n=NativeWidgetLayout.solve(d,settings,width,height,original,studio,wide,NativeWidgetRegistry.geometry(d));if(n!=null){valid&=n.valid();blocked.add(n.surface());for(var box:n.slots().values()){var r=box.rect();int pad=(int)Math.ceil(box.scale()*3);blocked.add(new Rect(r.x()-pad,r.y()-pad,r.width()+2*pad,r.height()+2*pad));}}}
        int x=(width-147)/2-86,y=(height-166)/2;return solve(settings,width,height,x,y,source(x,y),studio.safeArea(),blocked,width<379,valid);
    }
    public double[] move(NativeWidgetOptions.Placement p,double x,double y,int w,int h,InventoryStudioOptions studio,InventoryStudioLayout panels){return new NativeWidgetLayout(bounds,scale,Map.of(),Map.of("surface",bounds),valid,error).move("surface",p,x,y,w,h,studio,panels);}
}
