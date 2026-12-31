package dev.hudinfo.inventory.creative;
import dev.hudinfo.theme.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
/** Shared Creative chrome for runtime and read-only Studio; no catalog or actions. */
public final class CreativePresentation {
 private CreativePresentation(){}
 public static void panel(GuiGraphicsExtractor g,Font font,ThemeStyle style,double opacity,int x,int y,int w,int h){g.pose().pushMatrix();try{g.pose().translate(x,y);new HudPainter(g,font,style,opacity).panel(w,h);}finally{g.pose().popMatrix();}}
 public static void well(GuiGraphicsExtractor g,Font font,ThemeStyle style,int x,int y,int w,int h,boolean trash,String color){g.fill(x,y,x+w,y+h,trash?0xFFB75E70:ThemeStyle.argb(color,.9));g.fill(x+1,y+1,x+w-1,y+h-1,0xCC121722);if(trash)g.text(font,"×",x+5,y+4,0xFFFFA0AC,false);}
 public static void tab(GuiGraphicsExtractor g,ThemeStyle style,double opacity,int x,int y,int w,int h,boolean selected,int inset){g.fill(x+inset,y+inset,x+w-inset,y+h-inset,ThemeStyle.argb(selected?style.accent:style.border,opacity));g.fill(x+inset+1,y+inset+1,x+w-inset-1,y+h-inset-1,ThemeStyle.argb(style.background,style.backgroundOpacity));}
}
