package dev.hudinfo.inventory.preview;

import dev.hudinfo.config.ContainerPreviewOptions;
import dev.hudinfo.theme.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Reusable presentation of a snapshot; no knowledge of menus or container input. */
public record PreviewCard(PreviewSnapshot snapshot,PreviewLayout.Rect bounds,List<Cell> cells,List<Component> top,List<Component> bottom,
        int lineHeight,double textScale,int cellSize,boolean summary,boolean back,int padding) {
    public record Cell(PreviewLayout.Rect bounds,PreviewSnapshot.Entry entry,int position,boolean omitted,List<net.minecraft.util.FormattedCharSequence> tooltip) {public Cell {tooltip=List.copyOf(tooltip);}}
    public PreviewCard {cells=List.copyOf(cells);top=List.copyOf(top);bottom=List.copyOf(bottom);}
    private static PreviewLayout.Rect fit(PreviewLayout.Rect navigationArea,int w,int h,PreviewTarget target,PreviewLayout.Rect menu,List<PreviewLayout.Rect> blocked,int width,int height){
        if(navigationArea!=null)return width<=navigationArea.width() && height<=navigationArea.height()?navigationArea:null;
        return PreviewLayout.fit(w,h,target.anchor(),menu,blocked,width,height);
    }
    private static List<net.minecraft.util.FormattedCharSequence> tooltip(PreviewSnapshot.Entry e,ContainerPreviewOptions o,int w,int h){
        if(e==null)return List.of();var font=Minecraft.getInstance().font;var text=new ArrayList<Component>();text.add(e.name());
        dev.hudinfo.inventory.ItemDescription.appendRarity(e.icon(), text);
        if(o.counts())text.add(Component.translatable("hudinfo.preview.count",e.count()));
        text.addAll(e.details());
        if(e.nested()!=null)text.add(e.nested().known()?Component.translatable("hudinfo.preview.open_nested"):status(e.nested()));
        return text.stream().flatMap(t->font.split(t,Math.max(40,Math.min(260,w-24))).stream()).limit(Math.max(1,(h-30)/dev.hudinfo.theme.NativeTypography.lineHeight(font))).toList();
    }
    public static Component status(PreviewSnapshot s){return Component.translatable("hudinfo.preview.status."+s.status().name().toLowerCase(Locale.ROOT));}
    public static List<Component> summary(PreviewSnapshot s,ContainerPreviewOptions o){
        var lines=new ArrayList<Component>();
        if(!s.known()){lines.add(status(s));return lines;}
        if(s.kind()==PreviewSnapshot.Kind.BUNDLE && o.capacity())lines.add(s.weight()==null?Component.translatable("hudinfo.preview.capacity_unknown"):Component.translatable("hudinfo.preview.weight",String.format(Locale.ROOT,"%.1f",s.weight()*100)));
        else if(o.capacity()){
            lines.add(s.capacity()>=0?Component.translatable("hudinfo.preview.occupied",s.occupied(),s.capacity()):Component.translatable("hudinfo.preview.stacks",s.occupied()));
            if(s.capacity()<0)lines.add(Component.translatable("hudinfo.preview.capacity_unknown"));
        }
        if(o.totalCount())lines.add(Component.translatable("hudinfo.preview.total",s.total()));
        if(!s.complete())lines.add(Component.translatable("hudinfo.preview.status.limit"));
        return lines;
    }
    public static PreviewCard create(PreviewSnapshot node,ContainerPreviewOptions o,ThemeStyle style,PreviewTarget target,PreviewLayout.Rect menu,List<PreviewLayout.Rect> blocked,int w,int h,boolean back,PreviewLayout.Rect navigationArea){return create(node,o,style,target,menu,blocked,w,h,back,navigationArea,4);}
    public static PreviewCard create(PreviewSnapshot node,ContainerPreviewOptions o,ThemeStyle style,PreviewTarget target,PreviewLayout.Rect menu,List<PreviewLayout.Rect> blocked,int w,int h,boolean back,PreviewLayout.Rect navigationArea,int padding){
        if(node==null)return null;
        int visible=Math.min(node.entries().size(),o.maximumItems());boolean slots=node.kind()==PreviewSnapshot.Kind.SHULKER && node.known();
        boolean list=o.mode()==ContainerPreviewOptions.Mode.DETAILED && !slots;
        for(double scale=o.scale();scale>=Math.min(.5,o.scale())-.001;scale-=.1){
            int cell=Math.max(9,(int)Math.round(18*scale));double textScale=Math.min(1.4,style.textScale)*scale;int line=Math.max(8,(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(Minecraft.getInstance().font)*textScale)+2);
            for(int shown=visible;shown>=0;shown--){
                int columns=slots?9:list?1:Math.max(1,Math.min(6,shown)),count=slots?27:shown;
                var top=new ArrayList<Component>();top.add(back?Component.translatable("hudinfo.preview.back_title",node.title()):node.title());
                if(o.mode()==ContainerPreviewOptions.Mode.DETAILED)top.add(Component.translatable("hudinfo.preview.kind."+node.kind().name().toLowerCase(Locale.ROOT)));
                var bottom=new ArrayList<>(summary(node,o));if(node.entries().size()>shown)bottom.add(Component.translatable("hudinfo.preview.more",node.entries().size()-shown));
                int width=Math.max((int)(120*scale),columns*cell+2*padding);if(list)width=Math.max(width,(int)(180*scale));
                int rows=(count+columns-1)/columns,height=3+2*padding+line*(top.size()+bottom.size())+rows*cell+(node.kind()==PreviewSnapshot.Kind.BUNDLE&&node.weight()!=null&&o.capacity()?5:0);
                var r=fit(navigationArea,w,h,target,menu,blocked,width,height);if(r==null){if(slots)break;continue;}
                var cells=new ArrayList<Cell>();int y=r.y()+padding+line*top.size();
                var indexed=new HashMap<Integer,PreviewSnapshot.Entry>();node.entries().forEach(e->indexed.put(e.position(),e));
                for(int i=0;i<count;i++){
                    var e=slots?indexed.get(i):node.entries().get(i);boolean omitted=e!=null&&node.entries().indexOf(e)>=shown || e==null&&!node.complete();
                    cells.add(new Cell(new PreviewLayout.Rect(r.x()+padding+(i%columns)*cell,y+(i/columns)*cell,list?width-2*padding:cell,cell),omitted?null:e,slots?i:e.position(),omitted,omitted?List.of():tooltip(e,o,w,h)));
                }
                return new PreviewCard(node,r,cells,top,bottom,line,textScale,cell,false,back,padding);
            }
        }
        int line=Math.max(9,dev.hudinfo.theme.NativeTypography.lineHeight(Minecraft.getInstance().font)+1);var lines=summary(node,o);
        var r=fit(navigationArea,w,h,target,menu,blocked,Math.min(navigationArea==null?170:navigationArea.width(),w-8),line*2+2*padding);
        if(r==null)return null;
        return new PreviewCard(node,r,List.of(),List.of(back?Component.translatable("hudinfo.preview.back_title",node.title()):node.title()),List.of(lines.isEmpty()?Component.translatable("hudinfo.preview.small"):lines.getFirst()),line,1,18,true,back,padding);
    }
    private void text(GuiGraphicsExtractor g,ThemeStyle style,ContainerPreviewOptions o,Component value,int x,int y,int width,boolean accent){
        var font=Minecraft.getInstance().font;var clipped=font.substrByWidth(value,Math.max(0,(int)(width/textScale)));
        g.pose().pushMatrix();try{g.pose().translate(x,y).scale((float)textScale);g.text(font,net.minecraft.locale.Language.getInstance().getVisualOrder(clipped),0,0,ThemeStyle.argb(accent?style.accent:style.text,o.opacity()*style.textOpacity),style.textShadow);}finally{g.pose().popMatrix();}
    }
    /** Browser window uses the same native item/tooltip renderer as legacy previews. */
    public static PreviewCard browser(PreviewSnapshot node,ContainerPreviewOptions o,ThemeStyle style,BrowserView view,int scroll,dev.hudinfo.config.ContainerBrowserOptions.Geometry geometry,PreviewLayout.Rect area,List<Component> breadcrumbs,boolean back,int w,int h){
        int cell=(int)Math.round(geometry.cellSize()*geometry.scale()),gap=(int)Math.round(geometry.spacing()*geometry.scale()),pitch=cell+gap;
        int columns=Math.max(1,Math.min(o.maximumItems(),Math.min(geometry.columns(),(area.width()-8+gap)/pitch)));
        int line=Math.max(10,(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(Minecraft.getInstance().font)*Math.min(1.4,style.textScale)*geometry.scale())+2);
        var font=Minecraft.getInstance().font;
        double scale=Math.min(1.4,style.textScale)*geometry.scale();
        int textWidth=Math.max(1,(int)((area.width()-8)/scale));
        var top=new ArrayList<Component>();
        boolean compact=area.width()<100;
        var title=back?(compact?Component.literal("← ").append(node.title()):Component.translatable("hudinfo.preview.back_title",node.title())):node.title();
        var metrics=browserMetrics(node,o);
        if(compact&&node.known()){
            var parts=new ArrayList<Component>();
            if(o.totalCount())parts.add(Component.translatable("hudinfo.browser.items_short",node.total()));
            if(o.capacity())parts.add(Component.literal(node.kind()==PreviewSnapshot.Kind.BUNDLE
                ?(node.weight()==null?"?":String.format(Locale.ROOT,"%.1f%%",node.weight()*100))
                :("□ "+node.occupied()+"/"+(node.capacity()<0?"?":node.capacity()))));
            metrics=parts;
        }
        // Wrap the title at layout time. Preserve room for a cell, navigation and the footer.
        int capacity=(area.height()-8-pitch-(node.kind()==PreviewSnapshot.Kind.BUNDLE&&o.capacity()?5:0))/line;
        if(font.width(title)>textWidth && capacity>=2+breadcrumbs.size()+1+metrics.size()){
            var parts=font.splitIgnoringLanguage(title,textWidth);
            for(int i=0;i<Math.min(2,parts.size());i++){
                var part=Component.empty();
                parts.get(i).visit((stylePart,value)->{
                    part.append(Component.literal(value).withStyle(stylePart));
                    return Optional.empty();
                },net.minecraft.network.chat.Style.EMPTY);
                if(i==1&&parts.size()>2)part.append("…");
                top.add(dev.hudinfo.hud.HudText.fit(font,part,textWidth));
            }
        }else top.add(dev.hudinfo.hud.HudText.fit(font,title,textWidth));
        for(var crumb:breadcrumbs)top.add(dev.hudinfo.hud.HudText.fit(font,crumb,textWidth));
        int rows=Math.max(0,Math.min(o.maximumItems()/columns,(area.height()-8-line*(top.size()+1+metrics.size())-(node.kind()==PreviewSnapshot.Kind.BUNDLE&&node.weight()!=null&&o.capacity()?5:0))/pitch)),offset=Math.clamp(scroll,0,view.maxScroll(columns,Math.max(1,rows)))*columns;
        var cells=new ArrayList<Cell>();int limit=Math.min(view.rows().size(),offset+Math.min(o.maximumItems(),rows*columns));
        for(int i=offset;i<limit;i++){var row=view.rows().get(i);int pos=i-offset;var r=new PreviewLayout.Rect(area.x()+4+(pos%columns)*pitch,area.y()+4+line*top.size()+(pos/columns)*pitch,cell,cell);cells.add(new Cell(r,row.entry(),row.position(),false,tooltip(row.entry(),o,w,h)));}
        var summary=node.known()?Component.translatable("hudinfo.browser.page",view.occupied(),node.occupied(),scroll+1,view.maxScroll(columns,Math.max(1,rows))+1):status(node);if(node.known()&&font.width(summary)>textWidth)summary=Component.translatable("hudinfo.browser.page_short",view.occupied(),node.occupied(),scroll+1,view.maxScroll(columns,Math.max(1,rows))+1);
        if(compact&&node.known()){
            int max=view.maxScroll(columns,Math.max(1,rows));
            summary=Component.literal(max>0?"↕ "+(scroll+1)+"/"+(max+1):view.occupied()+"/"+node.occupied());
        }
        if(node.known()&&!node.complete())summary=Component.translatable("hudinfo.preview.status.limit").append(" · ").append(summary);
        var bottom=new ArrayList<Component>();
        bottom.add(dev.hudinfo.hud.HudText.fit(font,summary,textWidth));
        for(var metric:metrics)bottom.add(dev.hudinfo.hud.HudText.fit(font,metric,textWidth));
        return new PreviewCard(node,area,cells,top,bottom,line,scale,cell,false,back,4);
    }
    public static List<Component> browserMetrics(PreviewSnapshot node,ContainerPreviewOptions o){if(!node.known()||!o.totalCount()&&!o.capacity())return List.of();var line=Component.empty();if(o.totalCount())line.append(Component.translatable("hudinfo.browser.items_short",node.total()));if(o.capacity()){if(o.totalCount())line.append(" · ");if(node.kind()==PreviewSnapshot.Kind.BUNDLE)line.append(Component.translatable("hudinfo.browser.weight_short",node.weight()==null?"?":String.format(Locale.ROOT,"%.1f",node.weight()*100)));else line.append(Component.translatable("hudinfo.browser.slots_short",node.occupied(),node.capacity()<0?"?":node.capacity()));}return List.of(line);}
    public void render(GuiGraphicsExtractor g,ThemeStyle style,ContainerPreviewOptions o,boolean vanilla,int mx,int my){
        if(o.opacity()<=0)return;var font=Minecraft.getInstance().font;int x=bounds.x(),y=bounds.y();
        g.pose().pushMatrix();try{g.pose().translate(x,y);new HudPainter(g,font,style,o.opacity()).panel(bounds.width(),bounds.height());}finally{g.pose().popMatrix();}
        if(snapshot.color()>=0)g.fill(x,y,x+bounds.width(),y+2,((int)Math.round(o.opacity()*255)<<24)|(snapshot.color()&0xFFFFFF));
        int ty=y+padding;for(var line:top){text(g,style,o,line,x+padding,ty,bounds.width()-2*padding,true);ty+=lineHeight;}
        int end=ty;
        for(var c:cells){
            var r=c.bounds();end=Math.max(end,r.y()+r.height());
            if(c.entry()!=null || o.emptySlots() || c.omitted()){
                if(vanilla)new HudPainter(g,font,style,o.opacity()).sprite(Identifier.withDefaultNamespace("container/slot"),r.x(),r.y(),cellSize,cellSize);
                else g.fill(r.x(),r.y(),r.x()+cellSize-1,r.y()+cellSize-1,ThemeStyle.argb(style.border,o.opacity()*.35));
            }
            if(c.omitted()){text(g,style,o,Component.literal("…"),r.x()+2,r.y()+2,cellSize-4,false);continue;}
            var e=c.entry();if(e==null)continue;
            float scale=(cellSize-2)/16f;g.pose().pushMatrix();try{g.pose().translate(r.x()+1,r.y()+1).scale(scale);new HudPainter(g,font,style,o.opacity()).presentedItem(e.icon(),0,0,r.contains(mx,my),false);if(style.indicatorOpacity>0)g.itemDecorations(font,e.icon(),0,0,o.counts()?null:"");}finally{g.pose().popMatrix();}
            if(r.width()>cellSize)text(g,style,o,Component.translatable("hudinfo.preview.entry",e.position()+1,e.name()),r.x()+cellSize+2,r.y()+2,r.width()-cellSize-2,false);
            if(e.nested()!=null)text(g,style,o,Component.literal("+"),r.x()+cellSize-7,r.y(),7,true);
            if(r.contains(mx,my)){
                g.setTooltipForNextFrame(font,c.tooltip(),mx,my);
            }
        }
        if(!cells.isEmpty())end+=3;
        if(!summary && snapshot.kind()==PreviewSnapshot.Kind.BUNDLE && snapshot.weight()!=null && o.capacity()){
            new HudPainter(g,font,style,o.opacity()).progress(x+padding,end,bounds.width()-2*padding,snapshot.weight());end+=5;
        }
        for(var line:bottom){text(g,style,o,line,x+padding,end,bounds.width()-2*padding,false);end+=lineHeight;}
    }
}
