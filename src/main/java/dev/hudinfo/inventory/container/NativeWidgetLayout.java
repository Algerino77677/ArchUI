package dev.hudinfo.inventory.container;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import java.util.*;

/** One immutable layout per relevant revision/size. No native mutable objects retained. */
public record NativeWidgetLayout(Rect surface,double scale,Map<Integer,NativeSlotLayout.Box> slots,Map<String,Rect> groups,boolean valid,String error){
    public NativeWidgetLayout{slots=Map.copyOf(slots);groups=Map.copyOf(groups);}
    public static NativeWidgetLayout solve(ContainerScreenAdapterRegistry.Adapter d,JsonObject settings,int w,int h,Rect original,InventoryStudioOptions studio,InventoryStudioLayout panels,int[] geometry){
        if(ContainerScreenOptions.presentationActive(settings,d.id())&&!d.storage())return composition(d,settings,studio,panels,geometry);
        if(!NativeWidgetRegistry.supported(d))return null;var roles=NativeWidgetRegistry.roles(d);if(roles.stream().noneMatch(r->NativeWidgetOptions.read(settings,r).enabled()))return null;
        if(!NativeWidgetOptions.valid(settings.get("nativeWidgets")))return new NativeWidgetLayout(original,1,Map.of(),Map.of(),false,"size");
        var safe=InventoryStudioLayout.safe(w,h,studio.safeArea());var placement=NativeWidgetOptions.read(settings,"surface");double scale=placement.enabled()?Math.round(18*placement.scale())/18.:1;
        Rect surface=placement.enabled()?place(placement,safe,(int)Math.ceil(208*scale),(int)Math.ceil(166*scale)):new Rect(original.x(),original.y(),208,166);
        var boxes=new LinkedHashMap<Integer,NativeSlotLayout.Box>();var groups=new LinkedHashMap<String,Rect>();var reserves=new LinkedHashMap<String,Rect>();groups.put("surface",surface);String error=check(surface,safe,studio,panels)?"":"native_overlap";
        var all=new ArrayList<Integer>();for(int id=0;id<d.workSlots();id++)all.add(id);boxes.putAll(NativeSlotLayout.projectWork(geometry,all,surface.x(),surface.y(),scale,0,0));
        for(String role:roles)if(!role.equals("surface")){
            var ids=all.stream().filter(id->NativeWidgetRegistry.role(d,id).equals(role)).toList();var option=NativeWidgetOptions.read(settings,role);
            if(!option.enabled()){groups.put(role,union(ids,boxes));continue;}
            int minX=ids.stream().mapToInt(i->geometry[i*4+1]).min().orElse(0),minY=ids.stream().mapToInt(i->geometry[i*4+2]).min().orElse(0),maxX=ids.stream().mapToInt(i->geometry[i*4+1]+18).max().orElse(18),maxY=ids.stream().mapToInt(i->geometry[i*4+2]+18).max().orElse(18);
            double localScale=Math.round(18*option.scale())/18.;var base=option.relative()==NativeWidgetOptions.Relative.SURFACE?surface:safe;var target=place(option,base,(int)Math.ceil((maxX-minX)*localScale),(int)Math.ceil((maxY-minY)*localScale));
            boxes.putAll(NativeSlotLayout.projectWork(geometry,ids,target.x(),target.y(),localScale,minX,minY));var bounds=union(ids,boxes);groups.put(role,bounds);
            var reserve=reserve(bounds,localScale);reserves.put(role,reserve);if(!check(reserve,safe,studio,panels)||reserve.intersects(surface))error="native_overlap";
        }
        for(var entry:reserves.entrySet())for(var other:reserves.entrySet())if(!entry.getKey().equals(other.getKey())&&entry.getValue().intersects(other.getValue()))error="panel_overlap";
        return new NativeWidgetLayout(surface,scale,boxes,groups,error.isEmpty(),error);
    }
    private static NativeWidgetLayout composition(ContainerScreenAdapterRegistry.Adapter d,JsonObject settings,InventoryStudioOptions studio,InventoryStudioLayout panels,int[] geometry){
        var r=panels.get(InventoryPart.GRID);int padding=studio.panel(InventoryPart.GRID).padding();
        double scale=Math.min(studio.panel(InventoryPart.GRID).scale(),Math.min((r.width()-padding*2)/176.,(r.height()-padding*2-ContainerLayout.heading(studio))/84.));
        scale=Math.floor(scale*18)/18.;
        var surface=new Rect(r.x()+padding,r.y()+padding+ContainerLayout.heading(studio),(int)Math.ceil(176*scale),(int)Math.ceil(84*scale));
        var ids=new ArrayList<Integer>();for(int i=0;i<d.workSlots();i++)ids.add(i);
        var boxes=NativeSlotLayout.projectWork(geometry,ids,surface.x(),surface.y(),scale,0,0);
        var groups=new LinkedHashMap<String,Rect>();groups.put("surface",surface);
        for(var role:NativeWidgetRegistry.roles(d))if(!role.equals("surface"))groups.put(role,union(ids.stream().filter(i->NativeWidgetRegistry.role(d,i).equals(role)).toList(),boxes));
        return new NativeWidgetLayout(surface,scale,boxes,groups,scale>=.5,scale>=.5?"":"size");
    }
    private static Rect place(NativeWidgetOptions.Placement p,Rect base,int width,int height){return new Rect((int)Math.round(base.x()+(base.width()-width)*p.anchor().x+p.x()*base.width()),(int)Math.round(base.y()+(base.height()-height)*p.anchor().y+p.y()*base.height()),width,height);}
    private static Rect reserve(Rect r,double scale){int bleed=(int)Math.ceil(3*scale);return new Rect(r.x()-bleed,r.y()-bleed,r.width()+2*bleed,r.height()+2*bleed);}
    private static Rect union(List<Integer> ids,Map<Integer,NativeSlotLayout.Box> boxes){int x=ids.stream().mapToInt(i->boxes.get(i).rect().x()).min().orElse(0),y=ids.stream().mapToInt(i->boxes.get(i).rect().y()).min().orElse(0),right=ids.stream().mapToInt(i->{var b=boxes.get(i).rect();return b.x()+b.width();}).max().orElse(x),bottom=ids.stream().mapToInt(i->{var b=boxes.get(i).rect();return b.y()+b.height();}).max().orElse(y);return new Rect(x,y,right-x,bottom-y);}
    private static boolean check(Rect r,Rect safe,InventoryStudioOptions studio,InventoryStudioLayout panels){if(r.x()<safe.x()||r.y()<safe.y()||r.x()+r.width()>safe.x()+safe.width()||r.y()+r.height()>safe.y()+safe.height())return false;for(var p:panels.ordered(studio))if(r.intersects(panels.get(p)))return false;return true;}
    public double nativeX(double x,int left){return left+(x-surface.x())/scale;}
    public double nativeY(double y,int top){return top+(y-surface.y())/scale;}
    public int x(double nativeX,int left){return (int)Math.round(surface.x()+(nativeX-left)*scale);}
    public int y(double nativeY,int top){return (int)Math.round(surface.y()+(nativeY-top)*scale);}
    public boolean contains(double x,double y){return surface.contains(x,y)||slots.values().stream().anyMatch(b->b.rect().contains(x,y));}
    public Rect renderBounds(NativeWidgetRegistry.Widget widget){if(widget.type()==NativeWidgetRegistry.Type.SLOTS)return groups.get(widget.id());var r=widget.source();return new Rect(surface.x()+(int)Math.round(r.x()*scale),surface.y()+(int)Math.round(r.y()*scale),(int)Math.round(surface.x()+(r.x()+r.width())*scale)-(surface.x()+(int)Math.round(r.x()*scale)),(int)Math.round(surface.y()+(r.y()+r.height())*scale)-(surface.y()+(int)Math.round(r.y()*scale)));}
    public Rect inputBounds(NativeWidgetRegistry.Widget widget){return switch(widget.type()){case SELECTOR,TEXT_INPUT,RECIPE_BUTTON,SLOTS->renderBounds(widget);default->null;};}
    public double[] move(String role,NativeWidgetOptions.Placement p,double x,double y,int w,int h,InventoryStudioOptions studio,InventoryStudioLayout panels){
        var r=groups.get(role);var safe=InventoryStudioLayout.safe(w,h,studio.safeArea());if(studio.snapGrid()){x=Math.rint(x/studio.step())*studio.step();y=Math.rint(y/studio.step())*studio.step();}
        if(studio.snapComponents()){var other=new ArrayList<Rect>();other.add(safe);other.addAll(panels.bounds().values());for(var e:groups.entrySet())if(!e.getKey().equals(role)&&!role.equals("surface"))other.add(e.getValue());double bx=x,by=y,dx=6,dy=6;for(var b:other){for(int edge:new int[]{b.x(),b.x()+b.width()})for(int offset:new int[]{0,r.width()})if(Math.abs(edge-offset-x)<dx){dx=Math.abs(edge-offset-x);bx=edge-offset;}for(int edge:new int[]{b.y(),b.y()+b.height()})for(int offset:new int[]{0,r.height()})if(Math.abs(edge-offset-y)<dy){dy=Math.abs(edge-offset-y);by=edge-offset;}}x=bx;y=by;}
        int bleed=role.equals("surface")?0:(int)Math.ceil(Math.round(18*p.scale())/6.);x=Math.clamp(x,safe.x()+bleed,Math.max(safe.x()+bleed,safe.x()+safe.width()-r.width()-bleed));y=Math.clamp(y,safe.y()+bleed,Math.max(safe.y()+bleed,safe.y()+safe.height()-r.height()-bleed));var base=!role.equals("surface")&&p.relative()==NativeWidgetOptions.Relative.SURFACE?surface:safe;
        return new double[]{(x-base.x()-(base.width()-r.width())*p.anchor().x)/Math.max(1,base.width()),(y-base.y()-(base.height()-r.height())*p.anchor().y)/Math.max(1,base.height())};
    }
}
