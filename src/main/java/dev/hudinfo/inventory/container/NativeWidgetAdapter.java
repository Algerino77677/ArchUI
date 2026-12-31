package dev.hudinfo.inventory.container;

import dev.hudinfo.mixin.NativeWidgetScrollAccess;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.*;

/** Transient native coordinate scope. Owns no Screen/Menu/Entity/ItemStack reference. */
public final class NativeWidgetAdapter {
    private final ContainerScreenAdapter owner;
    private final List<NativeWidgetRegistry.Widget> definitions;
    private MouseButtonEvent input;
    private boolean rendering,background,gesture,cancelled;
    private int mouseX,mouseY,gestureState;private long gestureRevision;
    private int[] childGeometry=new int[0];
    private long geometryRevision;
    long geometryRevision(){return geometryRevision;}
    public NativeWidgetAdapter(ContainerScreenAdapter owner,ContainerScreenAdapterRegistry.Adapter descriptor){this.owner=owner;definitions=NativeWidgetRegistry.widgets(descriptor);}
    public NativeWidgetLayout layout(){return owner.nativeWidgets();}
    public boolean active(){return layout()!=null&&layout().valid();}
    public boolean rendering(){return active()&&rendering;}
    public boolean background(){return rendering()&&background;}
    public int mouseX(){return mouseX;}public int mouseY(){return mouseY;}
    public void beginRender(int x,int y,boolean bg){rendering=true;background=bg;mouseX=x;mouseY=y;}
    public void endRender(){rendering=false;background=false;}
    public boolean childrenChanged(AbstractContainerScreen<?> s){
        int count=s.children().size(),length=count>32?1:count*5+1;
        boolean changed=childGeometry.length!=length;
        if(changed)childGeometry=new int[length];
        if(childGeometry[0]!=count)changed=true;
        childGeometry[0]=count;
        if(count<=32){
            int i=1;
            for(var child:s.children()){
                int x=0,y=0,w=0,h=0;
                if(child instanceof AbstractWidget widget){x=widget.getX();y=widget.getY();w=widget.getWidth();h=widget.getHeight();}
                changed|=changedField(i++,x);changed|=changedField(i++,y);changed|=changedField(i++,w);changed|=changedField(i++,h);changed|=changedField(i++,child.getClass().getName().hashCode());
            }
        }
        if(changed)geometryRevision++;
        return changed;
    }
    private boolean changedField(int i,int value){boolean changed=childGeometry[i]!=value;childGeometry[i]=value;return changed;}
    public boolean compatible(AbstractContainerScreen<?> screen,int left,int top){if(screen.children().size()>32)return false;for(var child:screen.children()){
        if(child instanceof PresentationSwitchButton||ClientSortPresentationBridge.recognized(child)||dev.hudinfo.nearby.NearbyPanel.owns(child)||dev.hudinfo.HudInfoClient.instance().inventoryInfo().preview().browser().knownEntryBounds(screen,child)!=null)continue;
        if(child instanceof RecipeBookComponent<?> book){if(book.isVisible()&&!dev.hudinfo.inventory.recipe.RecipeBookAdapter.allowsCustom(screen))return false;continue;}
        if(!(child instanceof AbstractWidget widget)||!(widget instanceof AbstractButton||widget instanceof EditBox))return false;
        if(widget.getX()<left-1||widget.getY()<top-1||widget.getX()+widget.getWidth()>left+208||widget.getY()+widget.getHeight()>top+166)return false;
        if(widget instanceof EditBox||widget.getClass()==ImageButton.class&&widget.getX()<left+176){
            var type=widget instanceof EditBox?NativeWidgetRegistry.Type.TEXT_INPUT:NativeWidgetRegistry.Type.RECIPE_BUTTON;
            var definition=definitions.stream().filter(d->d.type()==type).findFirst().orElse(null);if(definition==null)return false;var bounds=definition.source();
            boolean canonical=widget.getX()==left+bounds.x()&&widget.getY()==top+bounds.y()&&widget.getWidth()==bounds.width()&&widget.getHeight()==bounds.height();
            // Crafting Tweaks 26.3.0.1 moves the original 20x18 guide button to (151,5).
            // It remains in the same whole-surface render/input transform and keeps its native callback.
            boolean craftingGuide=type==NativeWidgetRegistry.Type.RECIPE_BUTTON&&screen.getClass()==net.minecraft.client.gui.screens.inventory.CraftingScreen.class
                &&net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("craftingtweaks")
                &&widget.getX()==left+151&&widget.getY()==top+5&&widget.getWidth()==20&&widget.getHeight()==18;
            if(!canonical&&!craftingGuide)return false;
        }
    }return true;}
    public void transform(GuiGraphicsExtractor g,boolean translated){var l=layout();g.pose().translate(l.surface().x()-(translated?owner.left():0),l.surface().y()-(translated?owner.top():0)).scale((float)l.scale()).translate(translated?0:-owner.left(),translated?0:-owner.top());}
    public void inverse(GuiGraphicsExtractor g){var l=layout();g.pose().translate(owner.left(),owner.top()).scale((float)(1/l.scale())).translate(-l.surface().x(),-l.surface().y());}
    public int nativeX(double x){return (int)Math.floor(layout().nativeX(x,owner.left()));}public int nativeY(double y){return (int)Math.floor(layout().nativeY(y,owner.top()));}
    public double scale(){return layout().scale();}
    public boolean surface(double x,double y){return active()&&layout().surface().contains(x,y);}
    public boolean widgetAt(double x,double y){if(!surface(x,y))return false;double nx=(x-layout().surface().x())/scale(),ny=(y-layout().surface().y())/scale();for(var d:definitions)if((d.type()==NativeWidgetRegistry.Type.TEXT_INPUT||d.type()==NativeWidgetRegistry.Type.SELECTOR||d.type()==NativeWidgetRegistry.Type.RECIPE_BUTTON)&&d.source().contains(nx,ny))return true;for(var child:owner.screen().children())if(child instanceof AbstractWidget w&&w.visible&&w.active&&w.isMouseOver(nativeX(x),nativeY(y)))return true;return false;}
    public MouseButtonEvent actual(MouseButtonEvent e){return input==null?e:input;}
    public double actualX(double x){return input==null?x:input.x();}public double actualY(double y){return input==null?y:input.y();}
    public MouseButtonEvent mapped(MouseButtonEvent e){boolean hit=surface(e.x(),e.y())||gesture;return new MouseButtonEvent(hit?layout().nativeX(e.x(),owner.left()):-10000,hit?layout().nativeY(e.y(),owner.top()):-10000,new MouseButtonInfo(e.button(),e.modifiers()));}
    private net.minecraft.client.input.MouseButtonInfo ownedPress;
    public void retireCompleted(){if(gesture&&PresentationLease.completed(ownedPress,owner.screen()))finish();}
    public void beginGesture(){ownedPress=PresentationLease.press();gesture=true;cancelled=false;gestureState=owner.screen().getMenu().getStateId();gestureRevision=owner.revision();}
    public boolean gesture(){return gesture;}
    public boolean safe(){return !gesture||!cancelled&&owner.screen()!=null&&owner.screen().getMenu().getStateId()==gestureState&&owner.revision()==gestureRevision;}
    public void cancel(){if(!gesture)return;cancelled=true;var s=owner.screen();if(s!=null){if(s instanceof NativeWidgetScrollAccess scroll)scroll.hudinfo$scrolling(false);if(gesture)((dev.hudinfo.mixin.InventoryScreenAccess)s).hudinfo$skipRelease(true);s.setDragging(false);}}
    public void finish(){cancel();ownedPress=null;gesture=false;cancelled=false;}
    public boolean click(MouseButtonEvent e,boolean twice,BiFunction<MouseButtonEvent,Boolean,Boolean> original){input=e;try{if(widgetAt(e.x(),e.y())&&!owner.slotAt(e.x(),e.y())){owner.cancel();beginGesture();}return original.apply(mapped(e),twice);}finally{input=null;}}
    public boolean childClick(MouseButtonEvent e,boolean twice,BiFunction<MouseButtonEvent,Boolean,Boolean> original){var previous=input;input=e;try{return original.apply(mapped(e),twice);}finally{input=previous;}}
    public boolean childDrag(MouseButtonEvent e,double dx,double dy,Drag original){var previous=input;input=e;try{return original.run(mapped(e),dx/scale(),dy/scale());}finally{input=previous;}}
    public boolean drag(MouseButtonEvent e,double dx,double dy,Drag original){input=e;try{if(!safe()){cancel();return true;}return original.run(mapped(e),dx/scale(),dy/scale());}finally{input=null;}}
    public boolean release(MouseButtonEvent e,Function<MouseButtonEvent,Boolean> original){input=e;try{return original.apply(mapped(e));}finally{input=null;finish();}}
    public boolean scroll(double x,double y,double h,double v,Scroll original){if(gesture){cancel();return true;}if(!surface(x,y))return owner.scrollView(x,y,v);return original.run(layout().nativeX(x,owner.left()),layout().nativeY(y,owner.top()),h,v);}
    @FunctionalInterface public interface Drag{boolean run(MouseButtonEvent e,double dx,double dy);}
    @FunctionalInterface public interface Scroll{boolean run(double x,double y,double h,double v);}
}
