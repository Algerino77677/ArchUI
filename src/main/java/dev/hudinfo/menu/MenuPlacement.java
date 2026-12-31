package dev.hudinfo.menu;
/** Clamp the full declared composition, preserving its scale and relative button positions. */
public final class MenuPlacement {
 private MenuPlacement(){}
 public record Position(double x,double y,boolean fits){}
 public static Position resolve(int viewportWidth,int viewportHeight,double width,double height,double x,double y,int footer){
  double right=viewportWidth-2-width,bottom=viewportHeight-2-footer-height;
  if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(width)||!Double.isFinite(height)||width<=0||height<=0||right<2||bottom<2)return new Position(x,y,false);
  return new Position(Math.clamp(x,2,right),Math.clamp(y,2,bottom),true);
 }

 public static Position main(int vw,int vh,double w,double h,double x,double y,double titleScale,double titleOffset){return resolveAvoiding(vw,vh,w,h,x,y,14,(vw-310*titleScale)/2-4,30+titleOffset-4,310*titleScale+8,74*titleScale+8);}
 /** Reserve the actual main-menu logo without resizing or independently shifting buttons. */
 public static Position resolveAvoiding(int vw,int vh,double w,double h,double x,double y,int footer,double rx,double ry,double rw,double rh){
  var base=resolve(vw,vh,w,h,x,y,footer);if(!base.fits())return base;
  if(!Double.isFinite(rx)||!Double.isFinite(ry)||!Double.isFinite(rw)||!Double.isFinite(rh)||rw<=0||rh<=0)return new Position(base.x(),base.y(),false);
  if(!overlap(base,w,h,rx,ry,rw,rh))return base;
  Position best=null;double distance=Double.POSITIVE_INFINITY;
  for(var candidate:new double[][]{{base.x(),ry+rh},{base.x(),ry-h},{rx-w,base.y()},{rx+rw,base.y()}}){var p=resolve(vw,vh,w,h,candidate[0],candidate[1],footer);if(!p.fits()||overlap(p,w,h,rx,ry,rw,rh))continue;double d=Math.pow(p.x()-base.x(),2)+Math.pow(p.y()-base.y(),2);if(d<distance){best=p;distance=d;}}
  return best==null?new Position(base.x(),base.y(),false):best;
 }
 private static boolean overlap(Position p,double w,double h,double x,double y,double rw,double rh){return p.x()<x+rw&&p.x()+w>x&&p.y()<y+rh&&p.y()+h>y;}
}
