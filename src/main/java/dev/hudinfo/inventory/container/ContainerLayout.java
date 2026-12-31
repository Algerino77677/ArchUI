package dev.hudinfo.inventory.container;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import java.util.EnumMap;
import java.util.*;

/** Reuses the Inventory Studio solver. Player/hotbar are real groups, never preview cards here. */
public final class ContainerLayout {
    private ContainerLayout(){}
    public static InventoryStudioLayout solve(InventoryStudioOptions o,int w,int h,Rect nativeArea,InventoryOptions inventory){
        var result=InventoryStudioLayout.solve(o,w,h,nativeArea,List.of(),inventory);if(!result.valid())return result;
        for(var p:InventoryPart.values())if(o.panel(p).visible())for(var q:InventoryPart.values())if(q.ordinal()<p.ordinal()&&o.panel(q).visible()&&result.get(p).intersects(result.get(q)))return new InventoryStudioLayout(result.bounds(),false,"panel_overlap");
        return result;
    }
    /** Center only implicit recommended layouts. Any stored layout leaf retains its coordinates. */
    public static InventoryStudioLayout presentation(InventoryStudioOptions o,int w,int h,InventoryOptions inventory,com.google.gson.JsonObject settings,String id){
        var capsule=settings==null?null:settings.get("presentation");
        if(capsule instanceof com.google.gson.JsonObject p&&p.get("inventoryStudio") instanceof com.google.gson.JsonObject saved&&!saved.isEmpty())
            return solve(o,w,h,new Rect(0,0,0,0),inventory);
        var defaultOptions=ContainerPresentationOptions.defaults(id);
        if(!o.equals(defaultOptions))return solve(o,w,h,new Rect(0,0,0,0),inventory);
        var initial=InventoryStudioLayout.solve(o,w,h,new Rect(0,0,0,0),List.of(),inventory);
        var safe=InventoryStudioLayout.safe(w,h,o.safeArea());
        int x=Integer.MAX_VALUE,y=Integer.MAX_VALUE,right=0,bottom=0;
        for(var part:InventoryPart.values())if(o.panel(part).visible()){var r=initial.get(part);x=Math.min(x,r.x());y=Math.min(y,r.y());right=Math.max(right,r.x()+r.width());bottom=Math.max(bottom,r.y()+r.height());}
        var root=o.panel(InventoryPart.COUNTER);
        double dx=(safe.x()+(safe.width()-(right-x))/2.-x)/Math.max(1,safe.width());
        double dy=(safe.y()+(safe.height()-(bottom-y))/2.-y)/Math.max(1,safe.height());
        return solve(o.changed(InventoryPart.COUNTER,root.moved(root.x()+dx,root.y()+dy)),w,h,new Rect(0,0,0,0),inventory);
    }

    /** Responsive implicit recommendation only. Saved local/group/profile geometry is authoritative. */
    public static InventoryStudioOptions recommended(InventoryStudioOptions o,int w,int h,com.google.gson.JsonObject settings,String id){
        return recommended(o,w,h,settings,id,List.of());
    }
    public static InventoryStudioOptions recommended(InventoryStudioOptions o,int w,int h,com.google.gson.JsonObject settings,String id,List<Rect> reserved){
        var saved=ContainerScreenOptions.geometry(settings);
        if(ContainerScreenOptions.responsive(saved)){
            var base=measure(ContainerPresentationOptions.defaults(id),w,h,settings,id,reserved);
            return InventoryStudioOptions.read(ContainerScreenOptions.overlay(base.write(null),saved));
        }
        if(saved!=null&&!saved.isEmpty()||!o.equals(ContainerPresentationOptions.defaults(id)))return o;
        return measure(o,w,h,settings,id,reserved);
    }
    private static InventoryStudioOptions measure(InventoryStudioOptions o,int w,int h,com.google.gson.JsonObject settings,String id,List<Rect> reserved){
        int right=w-120;
        for(var area:reserved)if(area.width()>0&&area.height()>0&&area.x()>=w/2)right=Math.min(right,area.x()-8);
        // Use the same safe inset below a measured full-width owner as at
        // the viewport edge. Never translate saved geometry.
        int top=0;
        for(var r:reserved)if(r.x()==0&&r.y()==0&&r.width()==w)top=Math.max(top,r.height());
        boolean compact=h-top<280||right-4<416;
        var behavior=dev.hudinfo.config.ContainerScreenOptions.read(settings,id);boolean filters=behavior.search()||behavior.categories();
        int rootW=compact?(!filters&&!ContainerScreenAdapterRegistry.byId(id).orElseThrow().storage()?184:304):416;
        int x=Math.max(4,Math.min((w-rootW)/2,right-rootW)),y=compact?top+4:Math.max(top+4,(h-222)/2);
        var m=new EnumMap<InventoryPart,InventoryStudioOptions.Panel>(InventoryPart.class);
        for(var p:InventoryPart.values()){var v=o.panel(p);m.put(p,new InventoryStudioOptions.Panel(v.anchor(),v.relative(),v.x(),v.y(),v.width(),v.height(),v.scale(),v.padding(),false,v.z()));}
        put(m,InventoryPart.COUNTER,x,y,rootW,compact?20:28,2,w,h);
        int rows=id.equals("storage_54")?6:3;boolean storage=dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.byId(id).orElseThrow().storage();
        int work=storage?rows*20+(compact?14:22):compact?100:106;
        if(compact&&id.equals("storage_54")){
            put(m,InventoryPart.GRID,x,y+20,184,131,0,w,h);m.put(InventoryPart.GRID,m.get(InventoryPart.GRID).scaled(.9));
            put(m,InventoryPart.PREVIEW,x,y+138,166,64,0,w,h);
            put(m,InventoryPart.PINNED,x,y+202,166,30,0,w,h);
            put(m,InventoryPart.SEARCH,x+174,y+24,130,20,2,w,h);
            put(m,InventoryPart.CATEGORIES,x+174,y+48,130,24,2,w,h);
        }else if(compact){
            put(m,InventoryPart.GRID,x,y+24,184,work,2,w,h);
            put(m,InventoryPart.SEARCH,x+190,y+24,114,20,2,w,h);
            put(m,InventoryPart.CATEGORIES,x+190,y+48,114,24,2,w,h);
            put(m,InventoryPart.PREVIEW,x,y+28+work,184,68,2,w,h);
            put(m,InventoryPart.PINNED,x,y+100+work,184,32,2,w,h);
        }else{
            put(m,InventoryPart.SEARCH,x+6,y+34,184,24,4,w,h);
            put(m,InventoryPart.CATEGORIES,x+198,y+34,212,24,2,w,h);
            int contentY=filters?64:32;
            put(m,InventoryPart.GRID,x+6,y+contentY,216,storage?work:124,4,w,h);
            put(m,InventoryPart.PREVIEW,x+226,y+contentY,184,76,4,w,h);
            put(m,InventoryPart.PINNED,x+226,y+contentY+80,184,40,4,w,h);
        }
        for(var part:List.of(InventoryPart.SEARCH,InventoryPart.CATEGORIES)){
            boolean visible=part==InventoryPart.SEARCH?behavior.search():behavior.categories();
            if(!visible){var v=m.get(part);m.put(part,new InventoryStudioOptions.Panel(v.anchor(),v.relative(),v.x(),v.y(),v.width(),v.height(),v.scale(),v.padding(),false,v.z()));}
        }
        return new InventoryStudioOptions(true,o.snapGrid(),o.snapComponents(),o.step(),4,m);
    }
    private static void put(EnumMap<InventoryPart,InventoryStudioOptions.Panel> m,InventoryPart part,int x,int y,int width,int height,int pad,int w,int h){m.put(part,new InventoryStudioOptions.Panel(dev.hudinfo.hud.Anchor.TOP_LEFT,null,(x-4.)/Math.max(1,w-8),(y-4.)/Math.max(1,h-8),width,height,1,pad,true,10));}
    public static int heading(InventoryStudioOptions o){return o.panel(InventoryPart.COUNTER).height()<=24?10:14;}

    record Extended(InventoryStudioOptions options, InventoryStudioLayout layout) {}

    static Extended extended(String id, InventoryStudioOptions settings, InventoryOptions inventory,
                             int width, int height, Rect nativeArea) {
        int count=ContainerScreenAdapterRegistry.byId(id).orElseThrow().workSlots();
        return extended(id,settings,inventory,width,height,nativeArea,count,List.of());
    }

    /** Content-sized read-only workspace. Explicit stored geometry remains authoritative. */
    static Extended extended(String id, InventoryStudioOptions settings, InventoryOptions inventory,
                             int width, int height, Rect nativeArea, int matches, List<Rect> reservations) {
        var preferred=solve(settings,width,height,nativeArea,inventory);
        if(!settings.equals(ContainerScreenOptions.defaults(id)))return new Extended(settings,preferred);
        var safe=InventoryStudioLayout.safe(width,height,settings.safeArea());
        int cell=Math.max(16,inventory.grid().cellSize()),gap=Math.max(0,inventory.grid().spacing());
        for(boolean left:new boolean[]{true,false}){
            int room=left?nativeArea.x()-safe.x()-4:safe.x()+safe.width()-nativeArea.x()-nativeArea.width()-4;
            int rail=Math.min(216,room);if(rail<70)continue;
            int x=left?nativeArea.x()-rail-4:nativeArea.x()+nativeArea.width()+4;
            int categoryHeight=inventory.categories()?Math.max(28,8+(inventory.direction()==InventoryOptions.Direction.VERTICAL?2:1)*Math.max(20,(int)Math.round(20*inventory.iconScale()))):0;
            boolean sharedTools=inventory.categories()&&inventory.sorting();
            int tools=sharedTools?Math.max(categoryHeight,28)+4:(inventory.categories()?categoryHeight+4:0)+(inventory.sorting()?24:0);
            int controls=(inventory.count()?34:0)+(inventory.search()?28:0)+tools;
            int columns=Math.max(1,Math.min(inventory.grid().columns(),(rail-8+gap)/(cell+gap)));
            int rows=Math.max(1,(Math.max(0,matches)+columns-1)/columns);
            int desiredBody=4+14+rows*(cell+gap)-gap;
            int body=Math.min(desiredBody,safe.height()-controls);
            int minimumBody=4+14+cell;
            if(body<minimumBody)continue;
            var bodySizes=new java.util.LinkedHashSet<Integer>();
            for(int size=body;size>=minimumBody;size-=Math.max(1,cell+gap))bodySizes.add(size);bodySizes.add(minimumBody);
            for(int bodyHeight:bodySizes){
            int total=controls+bodyHeight;
            var ys=new java.util.LinkedHashSet<Integer>();
            ys.add(Math.clamp(nativeArea.y(),safe.y(),safe.y()+safe.height()-total));
            for(int y=safe.y();y+total<=safe.y()+safe.height();y+=4)ys.add(y);
            for(int top:ys){
                var bounds=new Rect(x,top,rail,total);
                if(reservations.stream().anyMatch(bounds::intersects))continue;
                var panels=new EnumMap<InventoryPart,InventoryStudioOptions.Panel>(InventoryPart.class);
                for(var part:InventoryPart.values()){var old=settings.panel(part);panels.put(part,new InventoryStudioOptions.Panel(old.anchor(),old.relative(),old.x(),old.y(),old.width(),old.height(),old.scale(),old.padding(),false,old.z()));}
                int y=top-safe.y();
                if(inventory.count()){panels.put(InventoryPart.COUNTER,compactPanel(safe,x,y,rail,30));y+=34;}
                if(inventory.search()){panels.put(InventoryPart.SEARCH,compactPanel(safe,x,y,rail,24));y+=28;}
                if(sharedTools){int categoryWidth=Math.max(28,rail-74);panels.put(InventoryPart.CATEGORIES,compactPanel(safe,x,y,categoryWidth,categoryHeight));panels.put(InventoryPart.SORT,compactPanel(safe,x+categoryWidth+4,y,rail-categoryWidth-4,Math.max(28,categoryHeight)));y+=tools;}
                else {if(inventory.categories()){panels.put(InventoryPart.CATEGORIES,compactPanel(safe,x,y,rail,categoryHeight));y+=categoryHeight+4;}if(inventory.sorting()){panels.put(InventoryPart.SORT,compactPanel(safe,x,y,rail,20));y+=24;}}
                var grid=compactPanel(safe,x,y,rail,bodyHeight);panels.put(InventoryPart.GRID,new InventoryStudioOptions.Panel(grid.anchor(),grid.relative(),grid.x(),grid.y(),grid.width(),grid.height(),grid.scale(),2,true,grid.z()));
                var compact=new InventoryStudioOptions(true,settings.snapGrid(),settings.snapComponents(),settings.step(),settings.safeArea(),panels);
                var arranged=solve(compact,width,height,nativeArea,inventory);
                if(arranged.valid())return new Extended(compact,arranged);
            }
        }
            }
        // No implicit preview may fall back onto an occupied HUD/foreign area.
        return new Extended(settings,new InventoryStudioLayout(preferred.bounds(),false,"safe_area"));
    }

    private static InventoryStudioOptions.Panel compactPanel(Rect safe, int x, int y, int width, int height) {
        return new InventoryStudioOptions.Panel(dev.hudinfo.hud.Anchor.TOP_LEFT, null, (double)(x-safe.x())/safe.width(),
            (double)y/safe.height(), width, height, 1, 4, true, 10);
    }

    public static boolean fitsPlayer(InventoryStudioOptions o,InventoryStudioLayout l,InventoryPart p){var r=l.get(p);var option=o.panel(p);int cell=(int)Math.round(18*option.scale());return r.width()>=option.padding()*2+9*cell&&r.height()>=option.padding()*2+heading(o)+(p==InventoryPart.PREVIEW?3:1)*cell;}
}
