package dev.hudinfo.inventory.interaction;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.*;
import dev.hudinfo.theme.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Bounded presentation around the existing preview card; menu slots always remain unobscured. */
public record PinnedPreviewFrame(PreviewLayout.Rect bounds,PreviewCard card,PreviewLayout.Rect close,
        PreviewLayout.Rect insert,PreviewLayout.Rect extract) {
    public record Hit(ContainerActionAdapter.Action action,int selection){}
    public static PinnedPreviewFrame create(PreviewSnapshot node,ContainerPreviewOptions o,ContainerInteractionOptions p,ThemeStyle style,
            PreviewTarget source,PreviewLayout.Rect menu,List<PreviewLayout.Rect> blocked,int w,int h,boolean back){
        var anchor=new PreviewLayout.Rect((int)(p.x()*w)-6,(int)(p.y()*h),0,0);
        var scaled=new ContainerPreviewOptions(o.enabled(),o.shulker(),o.bundle(),o.other(),o.mode(),o.counts(),o.capacity(),o.emptySlots(),o.totalCount(),o.tooltip(),o.maximumItems(),o.nestedDepth(),p.scale(),o.opacity(),o.trigger());
        int rows=node.kind()==PreviewSnapshot.Kind.SHULKER?3:o.mode()==ContainerPreviewOptions.Mode.DETAILED?Math.min(8,node.entries().size()):(Math.min(48,node.entries().size())+5)/6;
        int preferred=(int)Math.ceil((50+18*rows+12*PreviewCard.summary(node,o).size())*p.scale())+48;
        for(int width:new int[]{(int)(180*p.scale()),150,120})for(int height:new int[]{preferred,Math.min(preferred,180),Math.min(preferred,140),100}){
            var r=PreviewLayout.fit(w,h,anchor,menu,blocked,Math.max(100,width),Math.max(90,height));if(r==null)continue;
            var area=new PreviewLayout.Rect(r.x(),r.y()+16,r.width(),r.height()-48);
            var card=PreviewCard.create(node,scaled,style,source,menu,blocked,w,h,back,area);if(card==null)continue;
            return new PinnedPreviewFrame(r,card,new PreviewLayout.Rect(r.x()+r.width()-15,r.y(),15,16),new PreviewLayout.Rect(r.x()+3,r.y()+r.height()-16,r.width()/2-4,14),new PreviewLayout.Rect(r.x()+r.width()/2,r.y()+r.height()-16,r.width()/2-3,14));
        }
        return null;
    }
    public Hit hit(double x,double y,Set<ContainerActionAdapter.Action> actions){
        if(insert.contains(x,y)&&actions.contains(ContainerActionAdapter.Action.INSERT))return new Hit(ContainerActionAdapter.Action.INSERT,-1);
        if(extract.contains(x,y)&&actions.contains(ContainerActionAdapter.Action.EXTRACT))return new Hit(ContainerActionAdapter.Action.EXTRACT,-1);
        if(actions.contains(ContainerActionAdapter.Action.SELECT))for(var cell:card.cells())if(cell.entry()!=null&&cell.bounds().contains(x,y))return new Hit(ContainerActionAdapter.Action.SELECT,cell.position());
        return null;
    }
    public static PinnedPreviewFrame createAt(PreviewSnapshot node,ContainerPreviewOptions o,ContainerInteractionOptions p,ThemeStyle style,PreviewTarget source,PreviewLayout.Rect menu,List<PreviewLayout.Rect> blocked,int w,int h,boolean back,PreviewLayout.Rect r,int padding){
        if(r==null||r.width()<100||r.height()<90||r.x()<0||r.y()<0||r.x()+r.width()>w||r.y()+r.height()>h||r.intersects(menu)||blocked.stream().anyMatch(r::intersects))return null;
        var scaled=new ContainerPreviewOptions(o.enabled(),o.shulker(),o.bundle(),o.other(),o.mode(),o.counts(),o.capacity(),o.emptySlots(),o.totalCount(),o.tooltip(),o.maximumItems(),o.nestedDepth(),p.scale(),o.opacity(),o.trigger());
        var area=new PreviewLayout.Rect(r.x(),r.y()+16,r.width(),r.height()-48);var card=PreviewCard.create(node,scaled,style,source,menu,blocked,w,h,back,area,padding);if(card==null)return null;
        return new PinnedPreviewFrame(r,card,new PreviewLayout.Rect(r.x()+r.width()-15,r.y(),15,16),new PreviewLayout.Rect(r.x()+3,r.y()+r.height()-16,r.width()/2-4,14),new PreviewLayout.Rect(r.x()+r.width()/2,r.y()+r.height()-16,r.width()/2-3,14));
    }
    private void line(GuiGraphicsExtractor g,Component text,int x,int y,int width,int color){var f=Minecraft.getInstance().font;g.text(f,net.minecraft.locale.Language.getInstance().getVisualOrder(f.substrByWidth(text,Math.max(0,width))),x,y,color,false);}
    public void render(GuiGraphicsExtractor g,ThemeStyle style,ContainerPreviewOptions o,ContainerInteractionOptions p,boolean vanilla,int mx,int my,Set<ContainerActionAdapter.Action> actions,boolean pending,int selected){
        render(g,style,o,p,vanilla,mx,my,actions,pending,selected,null,null);
    }
    public void render(GuiGraphicsExtractor g,ThemeStyle style,ContainerPreviewOptions o,ContainerInteractionOptions p,boolean vanilla,int mx,int my,Set<ContainerActionAdapter.Action> actions,boolean pending,int selected,Component header,Component hint){
        render(g,style,o,p,vanilla,mx,my,actions,pending,selected,header,hint,-1);
    }
    public void render(GuiGraphicsExtractor g,ThemeStyle style,ContainerPreviewOptions o,ContainerInteractionOptions p,boolean vanilla,int mx,int my,Set<ContainerActionAdapter.Action> actions,boolean pending,int selected,Component header,Component hint,int focused){
        g.pose().pushMatrix();try{g.pose().translate(bounds.x(),bounds.y());new HudPainter(g,Minecraft.getInstance().font,style,o.opacity()).panel(bounds.width(),bounds.height());}finally{g.pose().popMatrix();}
        int color=ThemeStyle.argb(style.text,o.opacity()*style.textOpacity);
        line(g,header==null?Component.translatable(actions.size()>1?"hudinfo.container.interactive":"hudinfo.container.view"):header,bounds.x()+4,bounds.y()+4,bounds.width()-24,color);
        line(g,Component.literal("×"),close.x()+3,close.y()+3,12,color);
        card.render(g,style,o,vanilla,mx,my);
        if(selected>=0)for(var cell:card.cells())if(cell.position()==selected){var r=cell.bounds();g.fill(r.x(),r.y(),r.x()+r.width()-1,r.y()+1,ThemeStyle.argb(style.accent,o.opacity()));}
        if(focused>=0)for(var cell:card.cells())if(cell.position()==focused){var r=cell.bounds();g.outline(r.x(),r.y(),r.width(),r.height(),color);}
        line(g,pending||hint==null?Component.translatable(pending?"hudinfo.container.waiting":p.preferVanilla()?"hudinfo.container.native":"hudinfo.container.hint"):hint,bounds.x()+4,bounds.y()+bounds.height()-29,bounds.width()-8,color);
        if(p.showActions()&&bounds.width()<100){
            if(actions.contains(ContainerActionAdapter.Action.INSERT)){
                line(g,Component.literal("+"),insert.x()+insert.width()/2-3,insert.y()+2,8,color);
                if(insert.contains(mx,my))g.setTooltipForNextFrame(Component.translatable("hudinfo.container.insert"),mx,my);
            }
            if(actions.contains(ContainerActionAdapter.Action.EXTRACT)){
                line(g,Component.literal("−"),extract.x()+extract.width()/2-3,extract.y()+2,8,color);
                if(extract.contains(mx,my))g.setTooltipForNextFrame(Component.translatable("hudinfo.container.extract"),mx,my);
            }
        }else if(p.showActions()){
            if(actions.contains(ContainerActionAdapter.Action.INSERT))line(g,Component.translatable("hudinfo.container.insert"),insert.x()+2,insert.y()+2,insert.width()-4,color);
            if(actions.contains(ContainerActionAdapter.Action.EXTRACT))line(g,Component.translatable("hudinfo.container.extract"),extract.x()+2,extract.y()+2,extract.width()-4,color);
        }
    }
}
