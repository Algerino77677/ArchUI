package dev.hudinfo.ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
/** Screen-only coordinate conversion. Never changes Window GUI Scale or saved widget geometry. */
public final class StudioCoordinates {
 public record Metrics(int width,int height,double pixelsPerUnit,double nativeToStudio,double studioToNative) {}
 private static int renderDepth,gameDepth;
 private StudioCoordinates(){}
 public static Metrics resolve(int width,int height,double density,double guiScale){
  double unit=Math.max(1,Math.min(2.0*Math.max(1,Double.isFinite(density)?density:1),Math.min(width/960.0,height/540.0))),nativeScale=Math.max(1,guiScale);
  return new Metrics(Math.max(1,(int)Math.floor(width/unit)),Math.max(1,(int)Math.floor(height/unit)),unit,nativeScale/unit,unit/nativeScale);
 }
 public static Metrics metrics(){var w=Minecraft.getInstance().getWindow();return resolve(w.getWidth(),w.getHeight(),w.getPixelDensity(),w.getGuiScale());}
 public static double logical(double value){return value*metrics().nativeToStudio();}
 public static MouseButtonEvent event(MouseButtonEvent e){return new MouseButtonEvent(logical(e.x()),logical(e.y()),e.buttonInfo());}
 public static double ratio(){return metrics().studioToNative();}
 public static boolean shell(){return renderDepth>0&&gameDepth==0;}
 public static void begin(){renderDepth++;}public static void end(){renderDepth--;}
 public static void beginGame(){gameDepth++;}public static void endGame(){gameDepth--;}
}
