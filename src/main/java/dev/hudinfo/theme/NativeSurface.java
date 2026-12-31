package dev.hudinfo.theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
/** Bounded native material quads. No blur, framebuffer, texture loading or per-cell effects. */
public final class NativeSurface {
 private NativeSurface(){}
 /** Choose text once when a concrete accent palette changes, never while laying out glyphs. */
 public static int contrastingInk(int color){double r=linear(color>>16&255),g=linear(color>>8&255),b=linear(color&255);return .2126*r+.7152*g+.0722*b>.179?0xFF10131D:0xFFFFFFFF;}
 // Intermediate hover shades need the same sRGB conversion as a preset.
 private static final double[] LINEAR = new double[256];
 static {
  for(int i=0;i<LINEAR.length;i++){
   double c=i/255.;
   LINEAR[i]=c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);
  }
 }
 private static double linear(int value){return LINEAR[value];}
 private static final int[] CORNERS={4,2,1,1,0};
 public static int mix(int a,int b,int percent){int inv=100-percent;return(a&0xFF000000)|((((a>>16&255)*inv+(b>>16&255)*percent)/100)<<16)|((((a>>8&255)*inv+(b>>8&255)*percent)/100)<<8)|(((a&255)*inv+(b&255)*percent)/100);}
 public static void rounded(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){
     if(w<1||h<1||(color>>>24)==0)return;
     // Equal adjacent spans are one rectangle. Preserve disjoint alpha coverage.
     int r=Math.min(5,Math.min(w/2,h/2)),i=0;
     while(i<r&&CORNERS[5-r+i]>0){
         int inset=CORNERS[5-r+i],start=i++;
         while(i<r&&CORNERS[5-r+i]==inset)i++;
         if(w>inset*2){
             g.fill(x+inset,y+start,x+w-inset,y+i,color);
             g.fill(x+inset,y+h-i,x+w-inset,y+h-start,color);
         }
     }
     if(h>2*i)g.fill(x,y+i,x+w,y+h-i,color);
 }
 /** All material primitives, including elevation, remain within the advertised rectangle. */
 public static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,int bg,int edge,int accent,boolean elevated){
  panelBody(g,x,y,w,h,bg,edge,elevated,Math.min(17,Math.max(2,h/3)));
 }
 /** Keep the sheen above the label, including wrapped text in a twenty-pixel control. */
 public static void textButton(GuiGraphicsExtractor g,int x,int y,int w,int h,int bg,int edge,boolean elevated){
  panelBody(g,x,y,w,h,bg,edge,elevated,2);
 }
 private static void panelBody(GuiGraphicsExtractor g,int x,int y,int w,int h,int bg,int edge,boolean elevated,int washEnd){
  if(w<3||h<3)return;
  int alpha=bg>>>24;
  if(elevated)rounded(g,x,y+2,w,h-2,(alpha/4)<<24);
  rounded(g,x,y,w,h,edge>>>24==0?bg:edge);
  if(edge>>>24!=0)rounded(g,x+1,y+1,w-2,h-2,bg);
  if(w>10)g.fill(x+5,y+1,x+w-5,y+washEnd,mix(bg,0xFFFFFFFF,elevated?9:4));
  if(elevated&&w>24)g.fill(x+6,y+1,x+w-6,y+2,mix(edge,bg,45));
 }
 public static void well(GuiGraphicsExtractor g,int x,int y,int w,int h,int bg,int edge,int accent,boolean hover,boolean selected){if(w<4||h<4)return;int stroke=hover||selected?accent:edge;if(((bg|stroke)>>>24)==0)return;HudPainter.frame(g,x,y,w,h,hover||selected?mix(bg,accent,12):bg,stroke,1,true);}
 public static void button(GuiGraphicsExtractor g,int x,int y,int w,int h,ThemeStyle st,double alpha,boolean hover,boolean selected,boolean enabled){double a=alpha*(enabled?1:.45);int accent=ThemeStyle.argb(st.accent,a),bg=ThemeStyle.argb(st.background,a*st.backgroundOpacity),edge=ThemeStyle.argb(st.border,a*.8);panel(g,x,y,w,h,selected?mix(bg,accent,24):hover?mix(bg,accent,12):mix(bg,0xFFFFFFFF,5),hover||selected?accent:edge,accent,false);if(hover||selected)g.fill(x+5,y+h-2,x+w-5,y+h-1,accent);}
 private static double luminance(int rgb){
  return .2126*linear(rgb>>16&255)+.7152*linear(rgb>>8&255)+.0722*linear(rgb&255);
 }
 private static boolean readable(int ink,double ground,double ratio){
  double fg=luminance(ink);
  return Math.max(fg+.05,ground+.05)>=ratio*Math.min(fg+.05,ground+.05);
 }
 /** Adjust only the displayed ink on an opaque material. The stored colour stays intact.
  * For the 3:1 and 4.5:1 targets one of black and white always suffices. */
 public static int opaqueInk(int preferred,int background,double ratio){
  double ground=luminance(background);
  if(readable(preferred,ground,ratio))return preferred;
  int extreme=ground>.179128784747792?0xFF000000:0xFFFFFFFF;
  int low=0,high=100;
  while(high-low>1){
   int amount=(low+high)/2;
   if(readable(mix(preferred,extreme,amount),ground,ratio))high=amount;
   else low=amount;
  }
  return mix(preferred,extreme,high);
 }
 // Computed with a style revision, never while laying out individual glyphs.
 // The thresholds describe opaque materials. Preserve intentional alpha fades.
 public record SearchInk(int text,int hint,int line,int focus,boolean shadow){}
 public static SearchInk searchInk(ThemeStyle style,double opacity){
  int bg=mix(ThemeStyle.argb(style.background,opacity),0xFFFFFFFF,5);
  double ground=luminance(bg);
  int strongest=ground>.179128784747792?0xFF000000:0xFFFFFFFF;
  int fallback=contrastingInk(bg);
  if(!readable(fallback,ground,4.5))fallback=strongest;
  int text=ThemeStyle.argb(style.text,opacity);
  if(!readable(text,ground,4.5))text=fallback;
  int hint=mix(text,bg,22),border=ThemeStyle.argb(style.border,opacity),focus=ThemeStyle.argb(style.accent,opacity);
  if(!readable(hint,ground,4.5))hint=fallback;
  int alpha=bg&0xFF000000;
  return new SearchInk(alpha|(text&0xFFFFFF),alpha|(hint&0xFFFFFF),
   alpha|((readable(border,ground,3)?border:hint)&0xFFFFFF),alpha|((readable(focus,ground,3)?focus:text)&0xFFFFFF),luminance(text)>ground);
 }
 /** Paint only our own EditBox. Native selection/caret/IME and input bounds remain authoritative. */
 public static void inputWell(GuiGraphicsExtractor g,net.minecraft.client.gui.components.EditBox box,ThemeStyle style,double opacity,int mx,int my){
  inputWell(g,box,style,opacity,mx,my,null);
 }
 public static void inputWell(GuiGraphicsExtractor g,net.minecraft.client.gui.components.EditBox box,ThemeStyle style,double opacity,int mx,int my,SearchInk ink){
  box.setBordered(false);box.setTextColor(ink==null?ThemeStyle.argb(style.text,opacity):ink.text());
  if(ink!=null){
   box.setTextColorUneditable(ink.hint());
   // Dark native shadows merge with dark glyphs on a light search surface.
   box.setTextShadow(ink.shadow());
  }
  int x=box.getX()-3,y=box.getY()-3,w=box.getWidth()+6,h=box.getHeight()+6;
  int bg=ThemeStyle.argb(style.background,opacity),edge=ThemeStyle.argb(style.border,opacity*.7),accent=ThemeStyle.argb(style.accent,opacity);
  rounded(g,x,y,w,h,mix(bg,0xFFFFFFFF,5));
  int stroke=box.isFocused()?accent:box.isMouseOver(mx,my)?mix(edge,accent,45):edge;
  if(ink!=null)stroke=box.isFocused()||box.isMouseOver(mx,my)?ink.focus():ink.line();
  g.fill(x+3,y+h-1,x+w-3,y+h,stroke);
 }
 public static void input(GuiGraphicsExtractor g,net.minecraft.client.gui.components.EditBox box,ThemeStyle style,double opacity,int mx,int my){inputWell(g,box,style,opacity,mx,my);box.extractRenderState(g,mx,my,0);}

}
