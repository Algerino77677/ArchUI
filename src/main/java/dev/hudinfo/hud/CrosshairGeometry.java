package dev.hudinfo.hud;
import dev.hudinfo.config.PointerOptions;
import java.util.List;
/** One center and symmetric half-open geometry for runtime and Studio. */
public final class CrosshairGeometry {
 public record Box(float x,float y,int width,int height){}
 public record Plan(List<Box> boxes,int clearGap,int thickness){}
 private static PointerOptions.Shape shape;private static double size,gap;private static double thickness;private static boolean outline;private static Plan cached;
 private CrosshairGeometry(){}
    private static int radius(PointerOptions o) {
        int stroke=(int)Math.round(o.thickness()*o.size());
        int edge=o.outline()?1:0;
        return switch(o.shape()) {
            case CROSS,T -> Math.max((int)Math.round(6*o.size()),(int)Math.round(o.gap()*o.size())+edge+1)+edge;
            case RING -> (int)Math.round(6*o.size())+edge+1;
            case DOT -> (stroke+1)/2+edge;
            default -> 8;
        };
    }
    private static boolean custom(PointerOptions o) {
        return o!=null&&o.visible()&&o.opacity()>0&&o.shape()!=PointerOptions.Shape.VANILLA&&!CrosshairStyle.FOREIGN;
    }
    /** Original vanilla top is centre + 9. Only enlarge the gap if the lower edge needs it. */
    public static int attackOffset(PointerOptions o) {
        return custom(o)?Math.max(9,radius(o)+2):9;
    }
    public static HudGeometry.Bounds exclusion(int w,int h,PointerOptions o) {
        if(!custom(o))return new HudGeometry.Bounds((w-16)/2,(h-16)/2,16,16,1);
        int r=Math.max(8,radius(o));
        int left=o.contextual()&&o.contextMarks()?Math.max(r,(int)Math.round(6*o.size())+10):r;
        return new HudGeometry.Bounds(w/2-left,h/2-r,r+left+1,2*r+1,1);
    }
 public static Plan resolve(PointerOptions.Shape next,double scale,double stroke,double spacing,boolean edge){
  if(cached!=null&&shape==next&&size==scale&&gap==spacing&&thickness==stroke&&outline==edge)return cached;
  int t=Math.max(1,(int)Math.round(stroke*scale)),clear=Math.max(0,(int)Math.round(spacing*scale));
  int inner=clear+(edge?1:0),extent=Math.max(inner+1,(int)Math.round(6*scale)),length=extent-inner;float half=t/2f;
  var boxes=new java.util.ArrayList<Box>();boxes.add(new Box(-extent,-half,length,t));boxes.add(new Box(inner,-half,length,t));boxes.add(new Box(-half,inner,t,length));
  if(next==PointerOptions.Shape.CROSS)boxes.add(new Box(-half,-extent,t,length));
  shape=next;size=scale;gap=spacing;thickness=stroke;outline=edge;return cached=new Plan(List.copyOf(boxes),clear,t);
 }
}
