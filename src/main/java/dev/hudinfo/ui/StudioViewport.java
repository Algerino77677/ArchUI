package dev.hudinfo.ui;
/** Frame-local editor camera. Geometry here never writes HUD configuration. */
public record StudioViewport(double x,double y,double zoom,int left,int top,int width,int height) {
 public double logicalX(double screen){return (screen-x)/zoom;}
 public double logicalY(double screen){return (screen-y)/zoom;}
 public double screenX(double value){return x+value*zoom;}
 public double screenY(double value){return y+value*zoom;}
 public boolean selectable(double px,double py,double bx,double by,double bw,double bh){
  double margin=Math.max(0,(10/zoom-Math.min(bw,bh))/2);
  return px>=bx-margin&&px<=bx+bw+margin&&py>=by-margin&&py<=by+bh+margin;
 }
}
