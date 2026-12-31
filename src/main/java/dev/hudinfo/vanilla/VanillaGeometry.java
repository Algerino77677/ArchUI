package dev.hudinfo.vanilla;

import dev.hudinfo.hud.HudGeometry;

public final class VanillaGeometry {
    private VanillaGeometry(){}
    public record NativeBox(double x,double y,double width,double height){
        public NativeBox{if(!Double.isFinite(x+y+width+height)||width<=0||height<=0)throw new IllegalArgumentException("Invalid native bounds");}
    }
    public static HudGeometry.Bounds resolve(VanillaOptions o,NativeBox box,int w,int h){
        if(o.positioned())return HudGeometry.resolve(o.layout(),new HudGeometry.Size(box.width,box.height),w,h);
        double scale=Math.min(o.scale(),Math.min(w/box.width,h/box.height));
        return new HudGeometry.Bounds(Math.clamp(box.x+box.width*(1-scale)/2,0,Math.max(0,w-box.width*scale)),Math.clamp(box.y+box.height*(1-scale),0,Math.max(0,h-box.height*scale)),box.width*scale,box.height*scale,scale);
    }
}
