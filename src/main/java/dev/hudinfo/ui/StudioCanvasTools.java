package dev.hudinfo.ui;
import dev.hudinfo.hud.HudGeometry.Bounds;
import java.util.*;
/** Value-only editor hit/snap helpers;no renderer,storage or runtime layout policy. */
final class StudioCanvasTools {
    record Snap(double x,double y,Double guideX,Double guideY){}
    // Round the two projected edges independently. The grab square straddles
    // the bottom-right corner in Studio coordinates, outside the HUD transform.
    record Outline(int x, int y, int right, int bottom) {
        static final int RADIUS = 3;
        int width() { return right - x; }
        int height() { return bottom - y; }
        boolean onHandle(double px, double py) {
            return px >= right - RADIUS && px < right + RADIUS
                && py >= bottom - RADIUS && py < bottom + RADIUS;
        }
    }

    static Outline project(StudioViewport view, Bounds b) {
        int x = (int) Math.round(view.screenX(b.x()));
        int y = (int) Math.round(view.screenY(b.y()));
        int right = (int) Math.round(view.screenX(b.x() + b.width()));
        int bottom = (int) Math.round(view.screenY(b.y() + b.height()));
        return new Outline(x, y, Math.max(x + 1, right), Math.max(y + 1, bottom));
    }
    static Snap snap(double x,double y,Bounds moving,Map<String,Bounds> boxes,Set<String> ignored,int width,int height,boolean enabled){
        if(!enabled)return new Snap(x,y,null,null);
        double nx=Math.round(x/8)*8,ny=Math.round(y/8)*8,bestX=4.0001,bestY=4.0001;Double gx=null,gy=null;
        var targets=new ArrayList<Bounds>();targets.add(new Bounds(0,0,width,height,1));boxes.forEach((id,b)->{if(!ignored.contains(id))targets.add(b);});
        for(var b:targets){
            for(double line:new double[]{b.x(),b.x()+b.width()/2,b.x()+b.width()})for(double offset:new double[]{0,moving.width()/2,moving.width()}){
                double distance=Math.abs(x+offset-line);if(distance<bestX){bestX=distance;nx=line-offset;gx=line;}
            }
            for(double line:new double[]{b.y(),b.y()+b.height()/2,b.y()+b.height()})for(double offset:new double[]{0,moving.height()/2,moving.height()}){
                double distance=Math.abs(y+offset-line);if(distance<bestY){bestY=distance;ny=line-offset;gy=line;}
            }
        }
        return new Snap(nx,ny,gx,gy);
    }
}
