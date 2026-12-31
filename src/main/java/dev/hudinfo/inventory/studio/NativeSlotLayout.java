package dev.hudinfo.inventory.studio;

import dev.hudinfo.config.*;
import dev.hudinfo.config.NativeSlotOptions.Part;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import java.util.*;

/** Immutable screen-space wells. The exact same rounded rectangles drive render and input. */
public record NativeSlotLayout(Map<Integer,Box> slots,Map<Part,Rect> groups,boolean valid,String error) {
    public record Box(int id,Rect rect) {public float scale(){return rect.width()/18f;}}
    public NativeSlotLayout{slots=Map.copyOf(slots);groups=Map.copyOf(groups);}
    public static NativeSlotLayout empty(){return new NativeSlotLayout(Map.of(),Map.of(),true,"");}
    /** Utility/processing slot projection, retaining original menu IDs and native role geometry. */
    public static Map<Integer,Box> projectWork(int[] geometry,List<Integer> ids,double x,double y,double scale,int originX,int originY){
        var boxes=new LinkedHashMap<Integer,Box>();int size=(int)Math.round(18*scale);double actual=size/18.;
        for(int id:ids){int offset=id*4;boxes.put(id,new Box(id,new Rect((int)Math.round(x+(geometry[offset+1]-originX)*actual),(int)Math.round(y+(geometry[offset+2]-originY)*actual),size,size)));}return Map.copyOf(boxes);
    }
    public Box slot(int id){return valid?slots.get(id):null;}
    public Box hit(double x,double y){if(valid)for(var b:slots.values())if(b.rect.contains(x,y))return b;return null;}
    /** Audited InventoryMenu/slot builders in 26.3; reject changes anywhere in the reserved menu. */
    public static boolean standardPosition(int id,int x,int y){
        if(id<0||id>45)return false;
        if(id==0)return x==154&&y==28;
        if(id<=4)return x==98+(id-1)%2*18&&y==18+(id-1)/2*18;
        if(id<=8)return x==8&&y==8+(id-5)*18;
        if(id<=35)return x==8+(id-9)%9*18&&y==84+(id-9)/9*18;
        if(id<=44)return x==8+(id-36)*18&&y==142;
        return x==77&&y==62;
    }
    public static NativeSlotLayout solve(NativeSlotOptions options,int w,int h,Rect nativeMenu,List<Rect> blocked,int safe){
        var slots=new LinkedHashMap<Integer,Box>();var groups=new EnumMap<Part,Rect>(Part.class);String error="";var area=InventoryStudioLayout.safe(w,h,safe);
        var reserves=new EnumMap<Part,Rect>(Part.class);
        for(var p:Part.values())if(options.effective(p)){
            var c=options.part(p);double scale=options.scale(p);int size=(int)Math.round(18*scale),step=size+(int)Math.round(c.gap()*scale),count=p==Part.ARMOR||p==Part.CRAFTING?4:1;
            int width=p==Part.CRAFTING?size+step:c.horizontal()?size+(count-1)*step:size,height=p==Part.CRAFTING?size+step:c.horizontal()?size:size+(count-1)*step;
            if(p==Part.MODEL){width=(int)Math.round(c.width()*scale);height=(int)Math.round(c.height()*scale);}else if(p==Part.RECIPE_BUTTON)width=(int)Math.round(20*scale);
            var base=options.linked(p)?groups.get(Part.CRAFTING):area;
            var origin=options.linked(p)?linkedOrigin(p,base,width,height,options.crafting().scale()):null;
            int x=(int)Math.round((origin==null?base.x()+(base.width()-width)*c.anchor().x:origin[0])+c.x()*base.width()),y=(int)Math.round((origin==null?base.y()+(base.height()-height)*c.anchor().y:origin[1])+c.y()*base.height());
            var group=new Rect(x,y,width,height);groups.put(p,group);
            // Reserve native highlight bleed as well as wells; no hidden collisions with widgets.
            int bleed=p==Part.MODEL||p==Part.RECIPE_BUTTON?0:(int)Math.ceil(size/6f);var reserve=new Rect(x-bleed,y-bleed,width+2*bleed,height+2*bleed);
            if(p!=Part.MODEL||c.visible()){
                if(reserve.x()<area.x()||reserve.y()<area.y()||reserve.x()+reserve.width()>area.x()+area.width()||reserve.y()+reserve.height()>area.y()+area.height())error="safe_area";
                if(reserve.intersects(nativeMenu)||blocked.stream().anyMatch(reserve::intersects))error="native_overlap";
                if(reserves.values().stream().anyMatch(reserve::intersects))error="panel_overlap";
                reserves.put(p,reserve);
            }
            if(p==Part.MODEL||p==Part.RECIPE_BUTTON)continue;
            for(int i=0;i<count;i++){int id=switch(p){case ARMOR->5+i;case CRAFTING->1+i;case RESULT->0;default->45;};int col=p==Part.CRAFTING?i%2:c.horizontal()?i:0,row=p==Part.CRAFTING?i/2:c.horizontal()?0:i;slots.put(id,new Box(id,new Rect(x+col*step,y+row*step,size,size)));}
        }
        return new NativeSlotLayout(slots,groups,error.isEmpty(),error);
    }
    private static double[] linkedOrigin(Part p,Rect grid,int width,int height,double scale){return p==Part.RESULT?new double[]{grid.x()+grid.width()+17*scale,grid.y()+(grid.height()-height)/2.}:new double[]{grid.x()+(grid.width()-width)/2.,grid.y()+grid.height()+6*scale};}
    public NativeSlotOptions.Component move(Part part,NativeSlotOptions options,double x,double y,int w,int h,InventoryStudioOptions studio){
        return move(part,options,x,y,w,h,studio,List.of());
    }
    public NativeSlotOptions.Component move(Part part,NativeSlotOptions options,double x,double y,int w,int h,InventoryStudioOptions studio,List<Rect> otherPanels){
        var r=groups.get(part);var p=options.part(part);if(r==null)return p;var area=InventoryStudioLayout.safe(w,h,studio.safeArea());
        if(studio.snapGrid()){x=Math.rint(x/studio.step())*studio.step();y=Math.rint(y/studio.step())*studio.step();}
        if(studio.snapComponents()){var others=new ArrayList<>(otherPanels);others.add(area);for(var q:groups.entrySet())if(q.getKey()!=part&&!(part==Part.CRAFTING&&options.linked(q.getKey())))others.add(q.getValue());double dx=6,dy=6,bx=x,by=y;for(var b:others){for(int edge:new int[]{b.x(),b.x()+b.width()})for(int offset:new int[]{0,r.width()})if(Math.abs(edge-offset-x)<dx){dx=Math.abs(edge-offset-x);bx=edge-offset;}for(int edge:new int[]{b.y(),b.y()+b.height()})for(int offset:new int[]{0,r.height()})if(Math.abs(edge-offset-y)<dy){dy=Math.abs(edge-offset-y);by=edge-offset;}}x=bx;y=by;}
        int bleed=(int)Math.ceil(3*options.scale(part));double minX=0,minY=0,maxX=r.width(),maxY=r.height();
        if(part==Part.CRAFTING)for(var q:Part.values())if(options.linked(q)&&groups.containsKey(q)){var child=groups.get(q);minX=Math.min(minX,child.x()-r.x());minY=Math.min(minY,child.y()-r.y());maxX=Math.max(maxX,child.x()+child.width()-r.x());maxY=Math.max(maxY,child.y()+child.height()-r.y());}
        x=Math.clamp(x,area.x()+bleed-minX,Math.max(area.x()+bleed-minX,area.x()+area.width()-maxX-bleed));y=Math.clamp(y,area.y()+bleed-minY,Math.max(area.y()+bleed-minY,area.y()+area.height()-maxY-bleed));
        var base=options.linked(part)?groups.get(Part.CRAFTING):area;var origin=options.linked(part)?linkedOrigin(part,base,r.width(),r.height(),options.crafting().scale()):new double[]{base.x()+(base.width()-r.width())*p.anchor().x,base.y()+(base.height()-r.height())*p.anchor().y};
        var moved=p.moved((x-origin[0])/Math.max(1,base.width()),(y-origin[1])/Math.max(1,base.height()));
        // A relative drag must not implicitly enable an independent placement after grid reset.
        return options.linked(part)?new NativeSlotOptions.Component(p.enabled(),moved.anchor(),moved.x(),moved.y(),moved.scale(),moved.horizontal(),moved.gap(),moved.hideEmpty(),moved.followCrafting(),moved.width(),moved.height(),moved.visible()):moved;
    }
}
