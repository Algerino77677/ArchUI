package dev.hudinfo.inventory.creative;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import dev.hudinfo.mixin.InventoryScreenAccess;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.*;
import net.minecraft.world.item.CreativeModeTab;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;

/** Scoped affine domain over ORIGINAL Creative handlers, never item operations. */
public final class CreativeNativeAdapter {
    private final CreativeScreenAdapter owner;
    private CreativeNativeLayout plan;private JsonObject measured;private InventoryStudioLayout panels;
    private int width=-1,height,left,top,signature;private long revision=-1,epoch,gestureEpoch,tabRevision,generation;private CreativeNativeLayout gesturePlan;
    private boolean pending,cancelled,control,tabGesture,rendering,background;private int mx,my;private String domain;
    public CreativeNativeAdapter(CreativeScreenAdapter owner){this.owner=owner;}
    public static CreativeNativeAdapter get(Object screen){var a=CreativeScreenAdapter.current(screen);return a==null?null:a.nativeArea();}
    public CreativeNativeLayout plan(){return plan;}public boolean active(){return plan!=null&&plan.valid()&&revision==owner.revision()&&owner.screen()!=null&&plan.type()==((FabricCreativeModeInventoryScreen)owner.screen()).getSelectedTab().getType();}public boolean pending(){return pending;}
    public boolean rendering(){return rendering&&active();}public boolean background(){return rendering()&&background;}public int mouseX(){return mx;}public int mouseY(){return my;}
    public int left(){return left;}public int top(){return top;}public double scale(){return plan.scale();}
    public boolean requested(JsonObject settings){return CreativeOptions.presentation(settings)||CreativeNativeLayout.ROLES.stream().anyMatch(r->NativeWidgetOptions.read(settings,r).enabled());}
    public void prepare(JsonObject settings,InventoryStudioOptions studio,InventoryStudioLayout layout,long revision){
        var s=owner.screen();var a=(InventoryScreenAccess)s;var type=((FabricCreativeModeInventoryScreen)s).getSelectedTab().getType();int hash=31*(1+type.ordinal())+(owner.data().available()?1:0);for(var slot:s.getMenu().slots){hash=31*hash+slot.x;hash=31*hash+slot.y;hash=31*hash+slot.getContainerSlot();}
        for(var c:s.children()){if(owner.isDormantModeControl(c))continue;hash=31*hash+c.getClass().getName().hashCode();if(c instanceof AbstractWidget w){hash=31*hash+w.getX();hash=31*hash+w.getY();hash=31*hash+w.getWidth();hash=31*hash+w.getHeight();}}
        var raw=NativeWidgetOptions.section(settings);if(width!=s.width||height!=s.height||left!=a.hudinfo$left()||top!=a.hudinfo$top()||this.revision!=revision||signature!=hash||panels!=layout||!java.util.Objects.equals(raw,measured)){
            cancel();epoch++;width=s.width;height=s.height;left=a.hudinfo$left();top=a.hudinfo$top();this.revision=revision;signature=hash;panels=layout;measured=raw==null?null:raw.deepCopy();plan=layout==null?null:owner.truePresentation()?CreativeNativeLayout.presentation(settings,width,height,left,studio,type):CreativeNativeLayout.solve(settings,width,height,left,studio,layout,type);
        }
        if(plan!=null&&plan.valid()&&owner.truePresentation()){var src=plan.source();for(var child:s.children())if(!owner.isDormantModeControl(child)&&child instanceof AbstractWidget w&&(w.getX()<left+src.x()||w.getY()<top+src.y()||w.getX()+w.getWidth()>left+src.x()+src.width()||w.getY()+w.getHeight()>top+src.y()+src.height()))plan=new CreativeNativeLayout(plan.source(),plan.bounds(),plan.scale(),false,"native_overlap",plan.panes(),type);}
        if(plan!=null&&plan.valid()&&owner.truePresentation()&&!((FabricCreativeModeInventoryScreen)s).getSelectedTab().getBackgroundTexture().getNamespace().equals("minecraft"))plan=new CreativeNativeLayout(plan.source(),plan.bounds(),plan.scale(),false,"native_overlap",plan.panes(),type);
        if(plan!=null&&plan.valid()&&(!shape(s)||a.hudinfo$width()!=195||a.hudinfo$height()!=136))plan=new CreativeNativeLayout(plan.source(),plan.bounds(),plan.scale(),false,"native_overlap");
        if(plan!=null&&plan.valid()&&!plan.panes().isEmpty())for(var child:s.children())if(!owner.isDormantModeControl(child)&&child instanceof AbstractWidget widget&&widget!=((CreativeBridge)s).hudinfo$search()){int x=widget.getX()-left,y=widget.getY()-top,r=x+widget.getWidth(),b=y+widget.getHeight();boolean conflict=plan.panes().containsKey("catalog")&&x<189&&r>175&&y<130&&b>18;for(var slot:s.getMenu().slots)if(pane(slot)!=null&&x<slot.x+17&&r>slot.x-1&&y<slot.y+17&&b>slot.y-1)conflict=true;if(conflict)plan=new CreativeNativeLayout(plan.source(),plan.bounds(),plan.scale(),false,"native_overlap",plan.panes(),plan.type());}
        if(pending&&!safe())cancel();
    }
    public static boolean shape(CreativeModeInventoryScreen s){
        if(s.getClass()!=CreativeModeInventoryScreen.class||s.getMenu().getClass()!=CreativeModeInventoryScreen.ItemPickerMenu.class)return false;var a=(InventoryScreenAccess)s;var type=((FabricCreativeModeInventoryScreen)s).getSelectedTab().getType();
        if(type!=CreativeModeTab.Type.INVENTORY){if(s.getMenu().slots.size()!=54)return false;for(int i=0;i<54;i++){var slot=s.getMenu().getSlot(i);if(slot.index!=i||slot.getContainerSlot()!=(i<45?i:i-45)||slot.x!=9+(i<45?i%9:i-45)*18||slot.y!=(i<45?18+i/9*18:112))return false;}}
        else {if(s.getMenu().slots.size()!=47)return false;for(int i=0;i<47;i++){var slot=s.getMenu().getSlot(i);int x,y;if(i<5){x=y=-2000;}else if(i<9){x=54+(i-5)/2*54;y=6+(i-5)%2*27;}else if(i==45){x=35;y=20;}else if(i==46){x=173;y=112;}else{x=9+(i-9)%9*18;y=i>=36?112:54+(i-9)/9*18;}if(slot.x!=x||slot.y!=y||slot.getContainerSlot()!=(i==46?0:i)||i<46&&!slot.getClass().getName().endsWith("CreativeModeInventoryScreen$SlotWrapper"))return false;}}
        var owner = CreativeScreenAdapter.current(s);
        var source=CreativeNativeLayout.source(s.width,a.hudinfo$left());var search=((CreativeBridge)s).hudinfo$search();if(search==null||search.getX()!=a.hudinfo$left()+82||search.getY()!=a.hudinfo$top()+6||search.getWidth()!=80||search.getHeight()!=9)return false;
        int nativeChildren = 0;
        for(var child:s.children()){if(dev.hudinfo.nearby.NearbyPanel.owns(child)||owner!=null&&owner.isDormantModeControl(child))continue;if(++nativeChildren>32)return false;if(!(child instanceof AbstractWidget w)||!(w instanceof AbstractButton||w==search))return false;if(owner!=null&&owner.truePresentation()&&w!=search&&!w.getClass().getName().equals("net.fabricmc.fabric.impl.client.creativetab.FabricCreativeGuiComponents$CreativeModeTabButton")&&!dev.hudinfo.inventory.container.ClientSortPresentationBridge.recognized(w))return false;if(w.getX()<a.hudinfo$left()+source.x()||w.getY()<a.hudinfo$top()+source.y()||w.getX()+w.getWidth()>a.hudinfo$left()+source.x()+source.width()||w.getY()+w.getHeight()>a.hudinfo$top()+source.y()+source.height())return false;}return true;
    }
    public void beginRender(int x,int y,boolean background){mx=x;my=y;rendering=true;this.background=background;}
    public void endRender(){rendering=false;background=false;}
    public void transform(GuiGraphicsExtractor g){g.pose().translate(plan.bounds().x(),plan.bounds().y()).scale((float)plan.scale()).translate(-left-plan.source().x(),-top-plan.source().y());}
    public void inverse(GuiGraphicsExtractor g){g.pose().translate(left+plan.source().x(),top+plan.source().y()).scale((float)(1/plan.scale())).translate(-plan.bounds().x(),-plan.bounds().y());}
    public int nativeX(double x){return (int)Math.floor(plan.nativeX(x,left));}public int nativeY(double y){return (int)Math.floor(plan.nativeY(y,top));}
    private String domainAt(double x,double y){for(var entry:plan.panes().entrySet())if(entry.getValue().bounds().contains(x,y))return entry.getKey();return null;}
    private MouseButtonEvent mapped(MouseButtonEvent e){return mapped(e,control?domain:domainAt(e.x(),e.y()));}
    private MouseButtonEvent mapped(MouseButtonEvent e,String role){var pane=role==null?null:plan.panes().get(role);return new MouseButtonEvent(pane==null?plan.nativeX(e.x(),left):pane.nativeX(e.x(),left),pane==null?plan.nativeY(e.y(),top):pane.nativeY(e.y(),top),new MouseButtonInfo(e.button(),e.modifiers()));}
    private int slotId(net.minecraft.world.inventory.Slot slot){return plan.type()==CreativeModeTab.Type.INVENTORY?(slot.getClass().getName().endsWith("CreativeModeInventoryScreen$SlotWrapper")?slot.getContainerSlot():46):slot.index;}
    private CreativeNativeLayout.Pane pane(net.minecraft.world.inventory.Slot slot){var role=CreativeNativeLayout.role(plan.type(),slotId(slot));return role==null?null:plan.panes().get(role);}
    public Rect slotBounds(net.minecraft.world.inventory.Slot slot){var p=pane(slot);return p==null?null:new Rect((int)Math.round(p.bounds().x()+(slot.x-p.source().x())*p.scale()),(int)Math.round(p.bounds().y()+(slot.y-p.source().y())*p.scale()),(int)Math.round(16*p.scale()),(int)Math.round(16*p.scale()));}
    public boolean moved(net.minecraft.world.inventory.Slot slot){return active()&&pane(slot)!=null;}
    public boolean hover(net.minecraft.world.inventory.Slot slot){var p=pane(slot);double x=p.nativeX(mx,left),y=p.nativeY(my,top);return x>=left+slot.x-1&&x<left+slot.x+17&&y>=top+slot.y-1&&y<top+slot.y+17;}
    public void paneTransform(GuiGraphicsExtractor g,String role){var p=plan.panes().get(role);inverse(g);g.pose().translate(p.bounds().x(),p.bounds().y()).scale((float)p.scale()).translate(-left-p.source().x(),-top-p.source().y());}
    public void slotTransform(GuiGraphicsExtractor g,net.minecraft.world.inventory.Slot slot){g.pose().translate(-left,-top);paneTransform(g,CreativeNativeLayout.role(plan.type(),slotId(slot)));g.pose().translate(left,top);}
    public void decorateSlot(GuiGraphicsExtractor graphics, net.minecraft.world.inventory.Slot slot, boolean hovered) {
        owner.decorateNativeSlot(graphics, slot, hovered);
    }
    public boolean truePresentation(){return owner.truePresentation()&&active();}
    public int labelColor(){var style=owner.presentationStyle();return dev.hudinfo.theme.ThemeStyle.argb(style.text,style.textOpacity);}
    public void paintBase(GuiGraphicsExtractor g,int x,int y,int w,int h){owner.paintNativeBase(g,x,y,w,h);}
    public void paintWell(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean trash){owner.paintWell(g,x,y,w,h,trash);}
    public void paintTab(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean selected){owner.paintTab(g,x,y,w,h,selected);}
    public boolean catalogMoved(){return active()&&plan.panes().containsKey("catalog");}
    public boolean trashMoved(){return active()&&plan.type()==CreativeModeTab.Type.INVENTORY&&plan.panes().containsKey("trash");}
    public boolean trashHover(){return hover(owner.screen().getMenu().getSlot(46));}
    public boolean catalogContains(double x,double y){return catalogMoved()&&plan.panes().get("catalog").bounds().contains(x,y);}
    public int catalogX(double x){return (int)Math.floor(plan.panes().get("catalog").nativeX(x,left));}public int catalogY(double y){return (int)Math.floor(plan.panes().get("catalog").nativeY(y,top));}
    public boolean safe(){return !pending||!cancelled&&active()&&epoch==gestureEpoch&&gesturePlan==plan&&((CreativeBridge)owner.screen()).hudinfo$catalogRevision()==tabRevision&&owner.data().generation()==generation;}
    private void capture(){gestureEpoch=epoch;gesturePlan=plan;tabRevision=((CreativeBridge)owner.screen()).hudinfo$catalogRevision();generation=owner.data().generation();cancelled=false;}
    public void cancel(){var s=owner.screen();if(s==null)return;if(pending){cancelled=true;((CreativeBridge)s).hudinfo$cancelledRelease(true);}((CreativeBridge)s).hudinfo$cancelWidgets();CreativeInputAdapter.cancelNative(s);if(pending)((InventoryScreenAccess)s).hudinfo$skipRelease(true);s.setDragging(false);}
    private void finish(){pending=false;cancelled=false;gesturePlan=null;domain=null;tabGesture=false;owner.screen().setDragging(false);((CreativeBridge)owner.screen()).hudinfo$cancelWidgets();((CreativeBridge)owner.screen()).hudinfo$cancelledRelease(false);}
    public void ownedRelease(){if(pending)finish();}
    public void reject(){if(plan!=null&&plan.valid()){cancel();plan=new CreativeNativeLayout(plan.source(),plan.bounds(),plan.scale(),false,"native_overlap",plan.panes(),plan.type());}else if(pending&&!cancelled)cancel();}
    public void close(){cancel();pending=false;cancelled=false;domain=null;tabGesture=false;plan=null;measured=null;panels=null;gesturePlan=null;}
    /** Same pane selection and native slot identity used by a press, without mutating a gesture. */
    public net.minecraft.world.inventory.Slot slotAt(double x,double y){
        if(!active())return null;
        String role=domainAt(x,y);
        var pane=role==null?null:plan.panes().get(role);
        if(pane==null&&!plan.bounds().contains(x,y))return null;
        int id=slot(pane==null?plan.nativeX(x,left):pane.nativeX(x,left),
                    pane==null?plan.nativeY(y,top):pane.nativeY(y,top));
        var slots=owner.screen().getMenu().slots;
        return id>=0&&id<slots.size()&&validSlot(id,role)&&slotId(slots.get(id))==id?slots.get(id):null;
    }
    public Rect widgetBounds(AbstractWidget widget){
        var area=new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight());
        return !active()||owner.floatingControl(widget)?area:plan.project(area,left,top);
    }
    private int slot(double x,double y){for(var slot:owner.screen().getMenu().slots)if(slot.isActive()&&x>=left+slot.x-1&&x<left+slot.x+17&&y>=top+slot.y-1&&y<top+slot.y+17)return slotId(slot);return -1;}
    private boolean validSlot(int id,String role){if(id<0)return false;var expected=CreativeNativeLayout.role(plan.type(),id);return role==null?expected==null||!plan.panes().containsKey(expected):role.equals(expected);}
    private boolean bar(double x,double y){return plan.type()!=CreativeModeTab.Type.INVENTORY&&x>=left+175&&x<left+189&&y>=top+18&&y<top+130;}
    public boolean click(MouseButtonEvent e,boolean twice,BiFunction<MouseButtonEvent,Boolean,Boolean> original){owner.tick();if(!active())return original.apply(e,twice);domain=domainAt(e.x(),e.y());control=false;if(domain==null&&!plan.bounds().contains(e.x(),e.y())){cancel();return true;}var mapped=mapped(e,domain);var s=owner.screen();boolean slot=validSlot(slot(mapped.x(),mapped.y()),domain),tab=domain==null&&((CreativeBridge)s).hudinfo$tabAt(mapped.x()-left,mapped.y()-top);tabGesture=tab;if(domain==null)for(var child:s.children())if(child instanceof AbstractWidget w&&w.visible&&w.active&&w.isMouseOver(mapped.x(),mapped.y()))control=true;if(bar(mapped.x(),mapped.y())&&(domain==null?!catalogMoved():domain.equals("catalog")))control=true;if(!slot&&!tab&&!control){cancel();return true;}
        ((CreativeBridge)s).hudinfo$cancelledRelease(false);pending=true;capture();boolean result=original.apply(mapped,twice);
        // Rebase the snapshot changed by THIS original action before arming its release.
        // Unrelated generation changes while waiting still cancel in prepare().
        pending=false;try{owner.tick();}finally{pending=true;}
        if(active()){capture();((CreativeBridge)s).hudinfo$cancelledRelease(false);}else cancel();return result;
    }
    public boolean drag(MouseButtonEvent e,double dx,double dy,Drag original){owner.tick();if(!pending)return active()||original.run(e,dx,dy);if(!safe()){cancel();return true;}String target=control?domain:domainAt(e.x(),e.y());if(!control&&target==null&&!plan.bounds().contains(e.x(),e.y())){cancel();return true;}var mapped=mapped(e,target);int id=slot(mapped.x(),mapped.y());if(!control&&id>=0&&!validSlot(id,target)){cancel();return true;}double scale=target==null?scale():plan.panes().get(target).scale();return original.run(mapped,dx/scale,dy/scale);}
    public boolean release(MouseButtonEvent e,Function<MouseButtonEvent,Boolean> original){owner.tick();if(!pending)return active()||original.apply(e);try{if(!safe()||control)return true;String target=domainAt(e.x(),e.y());if(target==null&&!plan.bounds().contains(e.x(),e.y()))return true;var mapped=mapped(e,target);if(tabGesture&&(target!=null||!((CreativeBridge)owner.screen()).hudinfo$tabAt(mapped.x()-left,mapped.y()-top)))return true;int id=slot(mapped.x(),mapped.y());if(id>=0&&!validSlot(id,target))return true;return original.apply(mapped);}finally{finish();}}
    public boolean scroll(double x,double y,double h,double v,Scroll original){owner.tick();if(pending){cancel();return true;}if(!active())return original.run(x,y,h,v);if(catalogMoved()){if(!catalogContains(x,y))return true;var p=plan.panes().get("catalog");return original.run(p.nativeX(x,left),p.nativeY(y,top),h,v);}if(!plan.bounds().contains(x,y))return true;return original.run(plan.nativeX(x,left),plan.nativeY(y,top),h,v);}
    @FunctionalInterface public interface Drag{boolean run(MouseButtonEvent e,double x,double y);}@FunctionalInterface public interface Scroll{boolean run(double x,double y,double h,double v);}
}
