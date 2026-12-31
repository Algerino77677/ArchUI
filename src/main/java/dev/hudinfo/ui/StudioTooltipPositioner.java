package dev.hudinfo.ui;
import java.util.*;
import net.minecraft.client.gui.navigation.ScreenRectangle;import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;import org.joml.Vector2i;import org.joml.Vector2ic;
/** Native widget tooltip positioning within Studio; content, narration and lifecycle remain native. */
public final class StudioTooltipPositioner implements ClientTooltipPositioner {
 private static ScreenRectangle cachedControl,cachedBounds;private static List<ScreenRectangle> cachedObstacles=List.of();private static int cw,ch,ctw,cth;private static Vector2ic cachedPosition;public static long placements;
 private final ScreenRectangle control;private final List<ScreenRectangle> obstacles;
 public static ScreenRectangle lastTooltip,lastControl;public static List<ScreenRectangle> lastObstacles=List.of();
 public StudioTooltipPositioner(ScreenRectangle control){this(control,List.of());}
 public StudioTooltipPositioner(ScreenRectangle control,List<ScreenRectangle> obstacles){this.control=control;this.obstacles=obstacles;}
 private static long overlap(int x,int y,int w,int h,ScreenRectangle r,int pad){return (long)Math.max(0,Math.min(x+w,r.right()+pad)-Math.max(x,r.left()-pad))*Math.max(0,Math.min(y+h,r.bottom()+pad)-Math.max(y,r.top()-pad));}
 public Vector2ic positionTooltip(int width,int height,int mouseX,int mouseY,int tw,int th){
  if(net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof StudioScaleOwner){var metrics=StudioCoordinates.metrics();width=metrics.width();height=metrics.height();}
  lastControl=control;lastObstacles=obstacles;
  if(control.equals(cachedControl)&&obstacles.equals(cachedObstacles)&&width==cw&&height==ch&&tw==ctw&&th==cth){lastTooltip=cachedBounds;return cachedPosition;}
  placements++;int maxX=Math.max(4,width-tw-4),maxY=Math.max(4,height-th-4);var candidates=new ArrayList<int[]>();
  candidates.add(new int[]{control.left()-tw-8,control.top()});candidates.add(new int[]{control.right()+8,control.top()});candidates.add(new int[]{control.left(),control.top()-th-8});candidates.add(new int[]{control.left(),control.bottom()+8});candidates.add(new int[]{4,4});
  for(var r:obstacles){candidates.add(new int[]{r.left()-tw-8,control.top()});candidates.add(new int[]{control.left(),r.bottom()+8});candidates.add(new int[]{control.left(),r.top()-th-8});candidates.add(new int[]{r.right()+8,control.top()});}
  long best=Long.MAX_VALUE;int bx=4,by=4;
  for(var p:candidates){int x=Math.clamp(p[0],4,maxX),y=Math.clamp(p[1],4,maxY);long blocked=overlap(x,y,tw,th,control,3);for(var r:obstacles)blocked+=overlap(x,y,tw,th,r,2);long footer=(long)Math.max(0,Math.min(y+th,height)-Math.max(y,height-41))*tw;long top=(long)Math.max(0,Math.min(y+th,43)-Math.max(y,0))*tw;long score=blocked*1000+footer*1000+top*10+Math.abs(x-control.left())+Math.abs(y-control.top());if(score<best){best=score;bx=x;by=y;}}
  lastTooltip=new ScreenRectangle(bx,by,tw,th);cachedControl=control;cachedObstacles=obstacles;cw=width;ch=height;ctw=tw;cth=th;cachedBounds=lastTooltip;return cachedPosition=new Vector2i(bx,by);
 }
}
