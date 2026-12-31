package dev.hudinfo.studio;

import dev.hudinfo.theme.*;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import java.util.*;

/** Measured once per value/style/font change. Draw only clips cached primitives to the current fraction. */
public final class IndicatorPlan {
    public record Rect(int x,int y,int width,int height){}
    @FunctionalInterface public interface Icon { void draw(HudPainter painter,int x,int y); }
    private final IndicatorStyle s;
    private final List<Rect> shape;
    private final List<FormattedCharSequence> lines;
    private final List<Integer> lineWidths;
    private final int barWidth,barHeight,textY,lineHeight,textWidth,iconX,iconY;
    public final int width,height;
    private final boolean icon;
    private IndicatorPlan(IndicatorStyle style,Font font,Component label,int limitWidth,int limitHeight,boolean hasIcon,boolean knownMaximum){
        s=style;icon=s.mode()==IndicatorStyle.Mode.ICON_NUMERIC&&hasIcon&&s.showIcon();
        int cap=Math.max(24,limitWidth),pad=s.padding();
        barWidth=s.bar()&&knownMaximum?Math.min(s.mode()==IndicatorStyle.Mode.CIRCULAR?Math.min(64,s.width()):s.width(),Math.max(8,cap-2*pad)):0;
        barHeight=s.bar()&&knownMaximum?Math.min(s.mode()==IndicatorStyle.Mode.CIRCULAR?barWidth:s.height(),Math.max(s.mode()==IndicatorStyle.Mode.CIRCULAR?16:4,limitHeight-2*pad-24)):0;
        boolean centeredIcon=icon&&s.iconAlign()==IndicatorStyle.Align.CENTER;
        textWidth=Math.max(8,(int)((cap-2*pad-(icon&&!centeredIcon?16+s.gap():0))/s.textScale()));
        lines=s.showText()?font.split(label,textWidth).stream().map(line -> s.textColor().equals("AUTO") ? line
            : dev.hudinfo.hud.HudText.withColor(line,Integer.parseInt(s.textColor(),16))).toList():List.of();lineHeight=(int)Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(font)+2)*s.textScale());
        var widths=new ArrayList<Integer>();int measured=0;for(var l:lines){int pixels=(int)Math.ceil(font.width(l)*s.textScale());widths.add(pixels);measured=Math.max(measured,pixels);}lineWidths=List.copyOf(widths);
        width=Math.min(cap,Math.max(s.bar()?0:s.width(),Math.max(Math.max(barWidth,centeredIcon?16:0),measured+(icon&&!centeredIcon?16+s.gap():0))+pad*2));
        textY=pad+(barHeight>0?barHeight+s.gap():0)+(centeredIcon?16+s.gap():0);
        height=textY+Math.max(icon&&!centeredIcon?16:0,lines.size()*lineHeight)+pad;
        iconX=centeredIcon?(width-16)/2:s.iconAlign()==IndicatorStyle.Align.END?width-pad-16:pad;
        iconY=centeredIcon?pad:textY;
        shape=geometry(s,barWidth,barHeight);
    }
    public static IndicatorPlan prepare(IndicatorStyle s,Font font,Component label,int width,int height,boolean icon){return prepare(s,font,label,width,height,icon,true);}
    public static IndicatorPlan prepare(IndicatorStyle s,Font font,Component label,int width,int height,boolean icon,boolean knownMaximum){return new IndicatorPlan(s,font,label,width,height,icon,knownMaximum);}
    public static double fraction(Double value,Double maximum){return value!=null&&maximum!=null&&Double.isFinite(value)&&Double.isFinite(maximum)&&value>=0&&maximum>0?Math.clamp(value/maximum,0,1):Double.NaN;}
    public static List<Rect> geometry(IndicatorStyle s,int w,int h){
        if(w<=0||h<=0)return List.of();var result=new ArrayList<Rect>();
        if(s.mode()==IndicatorStyle.Mode.CIRCULAR){int d=Math.min(w,h),dot=Math.max(2,d/10);double r=(d-dot)/2.0;
            for(int i=0;i<24;i++){double angle=Math.PI*2*i/24-Math.PI/2;result.add(new Rect((w-d)/2+(int)Math.round(r+Math.cos(angle)*r),(h-d)/2+(int)Math.round(r+Math.sin(angle)*r),dot,dot));}}
        else if(s.mode()==IndicatorStyle.Mode.SEGMENTED){int length=s.upright()?h:w,count=Math.max(1,Math.min(s.segments(),length/3));for(int i=0;i<count;i++){int a=i*length/count,b=(i+1)*length/count;result.add(s.upright()?new Rect(0,a,w,Math.max(1,b-a-1)):new Rect(a,0,Math.max(1,b-a-1),h));}}
        else {int radius=Math.min(s.border()==IndicatorStyle.Border.BEVELLED?Math.max(2,s.radius()):s.radius(),Math.min(w,h)/2);for(int y=0;y<h;y++){int edge=0;if(radius>0){double dy=y<radius?radius-y-.5:y>=h-radius?y-(h-radius)+.5:0;edge=dy>0?(int)Math.ceil(s.border()==IndicatorStyle.Border.BEVELLED?dy:radius-Math.sqrt(Math.max(0,radius*radius-dy*dy))):0;}result.add(new Rect(edge,y,w-edge*2,1));}}
        return List.copyOf(result);
    }
    public void draw(HudPainter p,int x,int y,double fraction,int severity,Icon source){
        draw(p,x,y,fraction,Double.NaN,severity,source);
    }

    public void draw(HudPainter p,int x,int y,double fraction,double forecast,int severity,Icon source){
        var g=p.graphics();int pad=s.padding(),bx=x+pad,by=y+pad;
        String c=severity>=2?s.critical():severity==1?s.warning():s.color();
        int bg=ThemeStyle.argb(p.style().background,p.opacity()*s.backgroundOpacity());
        int fill=ThemeStyle.argb(c,p.opacity()*p.style().indicatorOpacity*s.fillOpacity());
        int edge=ThemeStyle.argb(severity>0?c:p.style().border,p.opacity()*p.style().indicatorOpacity*s.fillOpacity());
        // Unknown maxima get a textual value only. No empty or fabricated progress track.
        if(Double.isFinite(fraction)&&barHeight>0){double f=Math.clamp(fraction,0,1);int index=0;
            boolean opaque=(fill>>>24)==255;
            int filledDots=(int)Math.ceil(f*shape.size()),amount=(int)Math.round(f*(s.upright()?barHeight:barWidth));
            double planned = Double.isFinite(forecast) && forecast > f ? Math.min(1,forecast) : f;
            int previewDots = (int)Math.ceil(planned * shape.size());
            int previewAmount = (int)Math.round(planned * (s.upright()?barHeight:barWidth));
            int preview = ThemeStyle.argb(c,p.opacity()*p.style().indicatorOpacity*.45);
            for(var r:shape){
                if(s.mode()==IndicatorStyle.Mode.CIRCULAR){int n=s.reverse()?shape.size()-1-index:index;boolean filled=n<filledDots;
                    // A fully opaque foreground covers this exact background primitive. Retain both
                    // calls for translucent fills: their composition, including overlaps, is visible.
                    if(!filled||!opaque)g.fill(bx+r.x,by+r.y,bx+r.x+r.width,by+r.y+r.height,bg);
                    if(filled)g.fill(bx+r.x,by+r.y,bx+r.x+r.width,by+r.y+r.height,fill);
                    else if(n<previewDots)g.fill(bx+r.x,by+r.y,bx+r.x+r.width,by+r.y+r.height,preview);
                }
                else {int left=r.x,top=r.y,right=left+r.width,bottom=top+r.height;
                    if(s.upright()){if(s.reverse())bottom=Math.min(bottom,amount);else top=Math.max(top,barHeight-amount);}
                    else {if(s.reverse())left=Math.max(left,barWidth-amount);else right=Math.min(right,amount);}
                    if(!opaque||left!=r.x||top!=r.y||right!=r.x+r.width||bottom!=r.y+r.height)g.fill(bx+r.x,by+r.y,bx+r.x+r.width,by+r.y+r.height,bg);
                    if(previewAmount>amount){
                        int pl=r.x,pt=r.y,pr=r.x+r.width,pb=r.y+r.height;
                        if(s.upright()){
                            if(s.reverse()){pt=Math.max(pt,amount);pb=Math.min(pb,previewAmount);}
                            else{pt=Math.max(pt,barHeight-previewAmount);pb=Math.min(pb,barHeight-amount);}
                        }else if(s.reverse()){pl=Math.max(pl,barWidth-previewAmount);pr=Math.min(pr,barWidth-amount);}
                        else{pl=Math.max(pl,amount);pr=Math.min(pr,previewAmount);}
                        if(pr>pl&&pb>pt)g.fill(bx+pl,by+pt,bx+pr,by+pb,preview);
                    }
                    if(right>left&&bottom>top)g.fill(bx+left,by+top,bx+right,by+bottom,fill);
                }index++;
            }
            if(s.border()!=IndicatorStyle.Border.NONE){int t=Math.min(s.thickness(),Math.min(barWidth,barHeight)/2);if((s.radius()>0||s.border()==IndicatorStyle.Border.BEVELLED)&&s.mode()!=IndicatorStyle.Mode.CIRCULAR&&s.mode()!=IndicatorStyle.Mode.SEGMENTED){for(var r:shape){g.fill(bx+r.x,by+r.y,bx+r.x+(r.y<t||r.y>=barHeight-t?r.width:t),by+r.y+1,edge);g.fill(bx+r.x+r.width-t,by+r.y,bx+r.x+r.width,by+r.y+1,edge);}}else if(s.mode()!=IndicatorStyle.Mode.CIRCULAR)for(int i=0;i<t;i++)g.outline(bx+i,by+i,barWidth-2*i,barHeight-2*i,edge);}
        }
        if(icon&&source!=null)source.draw(p,x+iconX,y+iconY);
        int start=pad+(icon&&s.iconAlign()==IndicatorStyle.Align.START?16+s.gap():0),room=width-2*pad-(icon&&s.iconAlign()!=IndicatorStyle.Align.CENTER?16+s.gap():0);
        String textColor = s.valueTextColor(severity,s.bar() ? p.style().text : c);
        int rowY=y+textY,index=0;
        for(var l:lines){int tw=lineWidths.get(index++);int tx=x+start+switch(s.textAlign()){case START->0;case CENTER->Math.max(0,(room-tw)/2);case END->Math.max(0,room-tw);};
            g.pose().pushMatrix();try{g.pose().translate(tx,rowY).scale((float)s.textScale());g.text(p.font(),l,0,0,ThemeStyle.argb(textColor,p.opacity()*p.style().textOpacity),p.style().textShadow);}finally{g.pose().popMatrix();}rowY+=lineHeight;
        }
    }
}
