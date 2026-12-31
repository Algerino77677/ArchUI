package dev.hudinfo.inventory.preview;

import java.util.*;

/** Pure geometry. Always reserves original menu and source cell; never moves real slots. */
public final class PreviewLayout {
    public record Rect(int x,int y,int width,int height){
        public boolean contains(double px,double py){return px>=x&&py>=y&&px<x+width&&py<y+height;}
        public boolean intersects(Rect b){return x<b.x+b.width&&x+width>b.x&&y<b.y+b.height&&y+height>b.y;}
    }
    public static Rect fit(int w,int h,Rect source,Rect menu,List<Rect> blocked,int width,int height){
        if(width>w-8 || height>h-8)return null;
        var areas=List.of(new Rect(4,4,Math.max(0,menu.x-8),h-8),new Rect(menu.x+menu.width+4,4,Math.max(0,w-menu.x-menu.width-8),h-8),new Rect(4,4,w-8,Math.max(0,menu.y-8)),new Rect(4,menu.y+menu.height+4,w-8,Math.max(0,h-menu.y-menu.height-8)));
        Rect best=null;double score=Double.MAX_VALUE;
        for(var a:areas){
            if(a.width<width || a.height<height)continue;
            for(int x:new int[]{Math.clamp(source.x+source.width+6,a.x,a.x+a.width-width),a.x,a.x+a.width-width})for(int y:new int[]{Math.clamp(source.y,a.y,a.y+a.height-height),a.y,a.y+a.height-height}){
                var r=new Rect(x,y,width,height);if(r.intersects(source) || blocked.stream().anyMatch(r::intersects))continue;
                double d=Math.abs(x-source.x)+Math.abs(y-source.y);if(d<score){best=r;score=d;}
            }
        }
        return best;
    }
    private PreviewLayout(){}
}
