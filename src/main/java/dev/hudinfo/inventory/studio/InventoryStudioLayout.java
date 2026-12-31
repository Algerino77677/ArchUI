package dev.hudinfo.inventory.studio;

import dev.hudinfo.config.InventoryStudioOptions;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import java.util.*;

/** The same immutable bounds drive presentation and input. Invalid layouts are rejected as a whole. */
public record InventoryStudioLayout(Map<InventoryPart,Rect> bounds,boolean valid,String error) {
    public InventoryStudioLayout {bounds=Map.copyOf(bounds);}
    public Rect get(InventoryPart id){return bounds.get(id);}
    public List<InventoryPart> ordered(InventoryStudioOptions o){return Arrays.stream(InventoryPart.values()).filter(p->o.panel(p).visible()&&bounds.containsKey(p)).sorted(Comparator.comparingInt((InventoryPart p)->o.panel(p).z()).thenComparingInt(Enum::ordinal)).toList();}
    public InventoryPart hit(InventoryStudioOptions o,double x,double y){var list=ordered(o);for(int i=list.size()-1;i>=0;i--)if(get(list.get(i)).contains(x,y))return list.get(i);return null;}
    public static Rect safe(int w,int h,int margin){return new Rect(margin,margin,Math.max(0,w-2*margin),Math.max(0,h-2*margin));}
    public static InventoryStudioLayout solve(InventoryStudioOptions o,int w,int h,Rect nativeMenu,List<Rect> blocked){
        return solve(o,w,h,nativeMenu,blocked,dev.hudinfo.config.InventoryOptions.read(null));
    }
    public static InventoryStudioLayout solve(InventoryStudioOptions o,int w,int h,Rect nativeMenu,List<Rect> blocked,dev.hudinfo.config.InventoryOptions options){
        var all=new EnumMap<InventoryPart,Rect>(InventoryPart.class);var active=EnumSet.noneOf(InventoryPart.class);String error="";
        try{for(var part:InventoryPart.values())resolve(part,o,w,h,all,active);}catch(IllegalArgumentException ex){return new InventoryStudioLayout(all,false,"cycle");}
        var area=safe(w,h,o.safeArea());
        if(!o.panel(InventoryPart.GRID).visible())error="grid_required";
        boolean readOnlyGrid=options.mode()==dev.hudinfo.config.InventoryOptions.Mode.VANILLA_EXTENDED;
        var grid=all.get(InventoryPart.GRID);var gp=o.panel(InventoryPart.GRID);int cell=Math.max(18,(int)Math.round(options.grid().cellSize()*gp.scale()));
        boolean nativeComposition=o.panel(InventoryPart.COUNTER).height()<=28&&gp.scale()==1&&gp.width()>=184&&gp.padding()<=4&&o.panel(InventoryPart.PREVIEW).visible()&&o.panel(InventoryPart.PINNED).visible()&&!o.panel(InventoryPart.SORT).visible()&&!o.panel(InventoryPart.ITEM_INFO).visible();
        if(grid.width()<Math.max(54,2*gp.padding()+cell)||grid.height()<Math.max(readOnlyGrid?2*gp.padding()+10+cell:nativeComposition?54:110,2*gp.padding()+10+cell))error="size";
        var cr=all.get(InventoryPart.CATEGORIES);var cp=o.panel(InventoryPart.CATEGORIES);int icon=Math.max(14,(int)Math.round(20*cp.scale()*options.iconScale()));
        if(options.categories()&&cp.visible()&&(options.direction()==dev.hudinfo.config.InventoryOptions.Direction.VERTICAL?cr.height()<2*cp.padding()+2*icon||cr.width()<2*cp.padding()+icon:cr.width()<2*cp.padding()+(readOnlyGrid?1:2)*icon||cr.height()<2*cp.padding()+icon))error="size";
        var sp=o.panel(InventoryPart.SEARCH);if(options.search()&&sp.visible()&&all.get(InventoryPart.SEARCH).height()<2*sp.padding()+16*sp.scale())error="size";
        for(var p:InventoryPart.values())if(o.panel(p).visible()){
            var r=all.get(p);int pad=o.panel(p).padding();
            if(r.width()<(readOnlyGrid&&p==InventoryPart.CATEGORIES?28:p.minWidth) || r.height()<(readOnlyGrid&&p==InventoryPart.GRID?2*pad+10+cell:p.minHeight) || r.width()<=2*pad+16 || r.height()<=2*pad+8)error="size";
            if(r.x()<area.x()||r.y()<area.y()||r.x()+r.width()>area.x()+area.width()||r.y()+r.height()>area.y()+area.height())error="safe_area";
            if(r.intersects(nativeMenu)||blocked.stream().anyMatch(r::intersects))error="native_overlap";
            for(var q:InventoryPart.values())if(q.ordinal()<p.ordinal()&&o.panel(q).visible()&&!(p.preview()&&q.preview())&&(p.interactive()||q.interactive())&&r.intersects(all.get(q)))error="panel_overlap";
        }
        return new InventoryStudioLayout(all,error.isEmpty(),error);
    }
    private static Rect resolve(InventoryPart id,InventoryStudioOptions o,int w,int h,EnumMap<InventoryPart,Rect> out,Set<InventoryPart> active){
        if(out.containsKey(id))return out.get(id);if(!active.add(id))throw new IllegalArgumentException("cycle");var p=o.panel(id);
        Rect base=p.relative()==null?safe(w,h,o.safeArea()):resolve(p.relative(),o,w,h,out,active);
        int width=(int)Math.round(p.width()*p.scale()),height=(int)Math.round(p.height()*p.scale());
        var r=new Rect((int)Math.round(base.x()+(base.width()-width)*p.anchor().x+p.x()*base.width()),(int)Math.round(base.y()+(base.height()-height)*p.anchor().y+p.y()*base.height()),width,height);
        active.remove(id);out.put(id,r);return r;
    }
    public InventoryStudioOptions.Panel move(InventoryPart id,InventoryStudioOptions o,double x,double y,int w,int h,boolean snap){
        var p=o.panel(id);var r=get(id);if(r==null)return p;var area=safe(w,h,o.safeArea());
        if(snap&&o.snapGrid()){x=Math.rint(x/o.step())*o.step();y=Math.rint(y/o.step())*o.step();}
        if(snap&&o.snapComponents()){
            var others=new ArrayList<Rect>();others.add(area);for(var q:InventoryPart.values())if(q!=id&&o.panel(q).visible()&&get(q)!=null)others.add(get(q));
            double dx=6,dy=6,bx=x,by=y;
            for(var b:others){for(int edge:new int[]{b.x(),b.x()+b.width()})for(double candidate:new double[]{edge,edge-r.width()})if(Math.abs(candidate-x)<dx){dx=Math.abs(candidate-x);bx=candidate;}for(int edge:new int[]{b.y(),b.y()+b.height()})for(double candidate:new double[]{edge,edge-r.height()})if(Math.abs(candidate-y)<dy){dy=Math.abs(candidate-y);by=candidate;}}
            x=bx;y=by;
        }
        x=Math.clamp(x,area.x(),Math.max(area.x(),area.x()+area.width()-r.width()));y=Math.clamp(y,area.y(),Math.max(area.y(),area.y()+area.height()-r.height()));
        var base=p.relative()==null?area:get(p.relative());if(base==null||base.width()==0||base.height()==0)return p;
        return p.moved((x-base.x()-(base.width()-r.width())*p.anchor().x)/base.width(),(y-base.y()-(base.height()-r.height())*p.anchor().y)/base.height());
    }
}
