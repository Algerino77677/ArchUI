package dev.hudinfo.theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
/** Small consistent native line icons for existing controls; never substitutes item models. */
public final class NativeGlyph {
 private NativeGlyph(){}
 public static void book(GuiGraphicsExtractor g,int x,int y,int color){g.outline(x,y+1,6,10,color);g.outline(x+6,y+1,6,10,color);g.fill(x+2,y+4,x+5,y+5,color);g.fill(x+8,y+4,x+11,y+5,color);g.fill(x+2,y+7,x+5,y+8,color);g.fill(x+8,y+7,x+11,y+8,color);}
 public static void search(GuiGraphicsExtractor g,int x,int y,int color){g.outline(x,y,7,7,color);g.fill(x+6,y+6,x+8,y+8,color);g.fill(x+8,y+8,x+10,y+10,color);}
 public static void grid(GuiGraphicsExtractor g,int x,int y,int color){g.outline(x,y,4,4,color);g.outline(x+6,y,4,4,color);g.outline(x,y+6,4,4,color);g.outline(x+6,y+6,4,4,color);}
 public static void layers(GuiGraphicsExtractor g,int x,int y,int color){g.outline(x,y,10,7,color);g.fill(x+2,y+8,x+12,y+9,color);g.fill(x+11,y+3,x+12,y+9,color);}
 public static void arrow(GuiGraphicsExtractor g,int x,int y,int color){g.fill(x,y+4,x+12,y+6,color);for(int i=0;i<4;i++){g.fill(x+8+i,y+i,x+9+i,y+i+1,color);g.fill(x+8+i,y+9-i,x+9+i,y+10-i,color);}}
}
