package dev.hudinfo.inventory.studio;

import dev.hudinfo.config.*;
import dev.hudinfo.config.NativeSlotOptions.Part;
import dev.hudinfo.inventory.InventoryScreenAdapter;
import dev.hudinfo.inventory.InventoryInfo;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.mixin.InventoryScreenAccess;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** One screen session, no replacement menu. Detached snapshots only guard a pending native gesture. */
public final class NativeSlotAdapter {
    private static WeakReference<NativeSlotAdapter> current=new WeakReference<>(null);
    private static final Identifier TEXTURE=Identifier.withDefaultNamespace("textures/gui/container/inventory.png");
    private final WeakReference<InventoryScreen> screen;
    private final InventoryScreenAdapter owner;
    private final InventoryInfo info;
    private NativeSlotOptions options=NativeSlotOptions.read(null);
    private NativeSlotLayout layout=NativeSlotLayout.empty();
    private long revision=-1,builds,ownerBuilds=-1;
    private int width=-1,height=-1,left,top;
    private net.minecraft.client.input.MouseButtonInfo ownedPress;private boolean book,effects,holding,cancelled;
    private WeakReference<ImageButton> recipeButton=new WeakReference<>(null);
    private Rect placedButton;
    private boolean buttonCompatible=true;
    private int state,container;
    private List<ItemStack> snapshot=List.of();
    private ItemStack carried=ItemStack.EMPTY;
    public NativeSlotAdapter(InventoryScreen s,InventoryScreenAdapter owner,InventoryInfo info){screen=new WeakReference<>(s);this.owner=owner;this.info=info;current=new WeakReference<>(this);}
    public static NativeSlotAdapter get(Object s){var a=current.get();return a==null||a.screen.get()!=s||Minecraft.getInstance().gui.screen()!=s?null:a;}
    public void prepare(){owner.prepareNative();}
    public boolean canOperate(){var s=screen.get();var c=Minecraft.getInstance();return s!=null&&c.player!=null&&c.player.containerMenu==s.getMenu()&&c.player.inventoryMenu==s.getMenu();}
    public NativeSlotLayout layout(){return layout;}
    public long builds(){return builds;}
    public boolean holding(){return holding;}
    public boolean active(){return !layout.groups().isEmpty()&&layout.valid();}
    public Rect part(Part p){return active()?layout.groups().get(p):null;}
    public boolean modelVisible(){return owner.presentation().active()||options.model().visible();}
    public double modelScale(){return owner.presentation().active()?owner.presentation().plan().scale():options.model().scale();}
    private Rect nativeButton(InventoryScreen s){return new Rect(((InventoryScreenAccess)s).hudinfo$left()+104,s.height/2-22,20,18);}
    private Rect buttonBounds(ImageButton b){return new Rect(b.getX(),b.getY(),b.getWidth(),b.getHeight());}
    private boolean buttonKnown(InventoryScreen s){
        var b=recipeButton.get();var normal=nativeButton(s);
        if(b==null||!s.children().contains(b)){var matches=s.children().stream().filter(ImageButton.class::isInstance).map(ImageButton.class::cast).filter(v->buttonBounds(v).equals(normal)).toList();b=matches.size()==1?matches.getFirst():null;recipeButton=new WeakReference<>(b);placedButton=null;}
        if(b==null)return false;var bounds=buttonBounds(b);
        return bounds.equals(placedButton)||bounds.equals(normal)||placedButton!=null&&bounds.x()==normal.x()&&bounds.y()==normal.y()&&bounds.width()==placedButton.width()&&bounds.height()==placedButton.height();
    }
    private void positionButton(InventoryScreen s){var b=recipeButton.get();if(b==null||!buttonCompatible)return;var target=part(Part.RECIPE_BUTTON);if(target==null)target=nativeButton(s);b.setPosition(target.x(),target.y());b.setSize(target.width(),target.height());placedButton=target;}
    public void update(){if(holding&&dev.hudinfo.inventory.container.PresentationLease.completed(ownedPress,screen.get()))clearGesture();
        var s=screen.get();if(s==null)return;var a=(InventoryScreenAccess)s;
        owner.presentation().prepare();
        if(owner.presentation().engaged()||owner.presentation().vanilla()){
            var next=owner.presentation().active()?owner.presentation().plan().nativeLayout():NativeSlotLayout.empty();
            if(!next.equals(layout)){cancel();layout=next;builds++;owner.presentationGeometryChanged();}
            left=a.hudinfo$left();top=a.hudinfo$top();buttonCompatible=buttonKnown(s);positionButton(s);return;
        }
        boolean nextBook=s.children().stream().anyMatch(w->w instanceof RecipeBookComponent<?> r&&r.isVisible())&&!dev.hudinfo.inventory.recipe.RecipeBookAdapter.allowsCustom(s);
        boolean nextButtonCompatible=buttonKnown(s);
        if(revision==info.revision()&&ownerBuilds==owner.layoutBuilds()&&width==s.width&&height==s.height&&left==a.hudinfo$left()&&top==a.hudinfo$top()&&book==nextBook&&effects==dev.hudinfo.inventory.InventoryInfo.effectsVisible(s)&&buttonCompatible==nextButtonCompatible)return;
        cancel();revision=info.revision();ownerBuilds=owner.layoutBuilds();width=s.width;height=s.height;left=a.hudinfo$left();top=a.hudinfo$top();book=nextBook;effects=dev.hudinfo.inventory.InventoryInfo.effectsVisible(s);buttonCompatible=nextButtonCompatible;builds++;
        var raw=info.settings().settings.get("nativeSlots");options=NativeSlotOptions.read(NativeSlotOptions.section(info.settings().settings));
        layout=NativeSlotLayout.empty();if(dev.hudinfo.inventory.container.ClientSortPresentationBridge.detachedOverlay()||!info.available()||!options.requested()||book||!NativeSlotOptions.valid(raw)||!knownMenu(s)||options.effective(Part.RECIPE_BUTTON)&&!buttonCompatible){positionButton(s);return;}
        var blocked=new ArrayList<>(owner.panelAreas());
        if(owner.studio())for(var p:InventoryPart.values())if(p.preview()&&owner.studioOptions().panel(p).visible())blocked.add(owner.studioLayout().get(p));
        if(effects)blocked.add(new Rect(left+a.hudinfo$width(),top,Math.max(0,width-left-a.hudinfo$width()),height-top));
        layout=NativeSlotLayout.solve(options,width,height,new Rect(left,top,a.hudinfo$width(),a.hudinfo$height()),blocked,owner.studioOptions().safeArea());
        positionButton(s);
    }
    private boolean knownMenu(InventoryScreen s){var c=Minecraft.getInstance();var m=s.getMenu();if(c.player==null||m!=c.player.inventoryMenu||m!=c.player.containerMenu||m.slots.size()!=46||!(m.getSlot(0) instanceof net.minecraft.world.inventory.ResultSlot))return false;for(int i=0;i<46;i++){var slot=m.getSlot(i);if(slot.index!=i||!NativeSlotLayout.standardPosition(i,slot.x,slot.y))return false;if(i>=5&&i<=8&&!(slot instanceof net.minecraft.world.inventory.ArmorSlot))return false;}return true;}
    public NativeSlotLayout.Box box(Slot slot){return slot==null?null:layout.slot(slot.index);}
    public boolean visible(Slot slot){if(owner.presentation().active())return true;var s=screen.get();return slot.index!=45||!options.offhand().hideEmpty()||slot.hasItem()||s==null||!s.getMenu().getCarried().isEmpty()||holding;}
    public Rect bounds(Slot slot){var b=box(slot);return b==null?new Rect(left+slot.x-1,top+slot.y-1,18,18):visible(slot)?b.rect():null;}
    public boolean contains(double x,double y){if(owner.presentation().controlAt(x,y))return true;if(owner.presentation().active()&&owner.presentation().plan().bounds().contains(x,y))return true;if(!active())return false;for(var e:layout.groups().entrySet())if((e.getKey()!=Part.MODEL||modelVisible())&&e.getValue().contains(x,y))return true;return false;}
    public boolean decoration(double x,double y){var r=part(Part.MODEL);return r!=null&&modelVisible()&&r.contains(x,y);}
    public boolean retired(double x,double y){if(!active())return false;if(owner.presentation().active()){if(owner.presentation().foreignAt(x,y))return false;for(var box:layout.slots().values())if(box.rect().contains(x,y))return false;var book=part(Part.RECIPE_BUTTON);if(book!=null&&book.contains(x,y))return false;}var s=screen.get();if(part(Part.RECIPE_BUTTON)!=null&&nativeButton(s).contains(x,y))return true;for(int id:layout.slots().keySet()){var slot=s.getMenu().getSlot(id);if(x>=left+slot.x-1&&x<left+slot.x+17&&y>=top+slot.y-1&&y<top+slot.y+17)return true;}return false;}
    public List<Rect> reserved(){return active()?layout.groups().entrySet().stream().filter(e->e.getKey()!=Part.MODEL||modelVisible()).map(Map.Entry::getValue).toList():List.of();}
    public void transform(GuiGraphicsExtractor g,Slot slot){var b=box(slot);var r=b.rect();float scale=b.scale();g.pose().translate(r.x()-left+scale,r.y()-top+scale).scale(scale).translate(-slot.x,-slot.y);}
    /** Native texture/resource pipeline, including slot-specific empty sprite in vanilla extraction. */
    public void well(GuiGraphicsExtractor g,Slot slot,boolean hovered){if(owner.presentation().active()){owner.presentation().well(g,slot,hovered);return;}g.blit(RenderPipelines.GUI_TEXTURED,TEXTURE,slot.x-1,slot.y-1,slot.x-1,slot.y-1,18,18,256,256);}
    public void eraseOldWells(GuiGraphicsExtractor g){if(!active()||owner.presentation().active())return;var s=screen.get();for(var id:layout.slots().keySet()){var slot=s.getMenu().getSlot(id);erase(g,left+slot.x-1,top+slot.y-1);}eraseDecorations(g,layout,left,top);}
    public static void eraseDecorations(GuiGraphicsExtractor g,NativeSlotLayout l,int x,int y){if(!l.valid())return;if(l.groups().containsKey(Part.CRAFTING)||l.groups().containsKey(Part.RESULT))erase(g,x+134,y+24,18,20);if(l.groups().containsKey(Part.MODEL))erase(g,x+25,y+7,51,72);}
    public static void erase(GuiGraphicsExtractor g,int x,int y){erase(g,x,y,18,18);}
    private static void erase(GuiGraphicsExtractor g,int x,int y,int w,int h){g.pose().pushMatrix();try{g.pose().translate(x,y).scale(w,h);g.blit(RenderPipelines.GUI_TEXTURED,TEXTURE,0,0,80,8,1,1,256,256);}finally{g.pose().popMatrix();}}
    /** Minecraft's GUI entity renderer takes absolute coordinates, unlike the 2-D fill and scissor. */
    public static void previewModel(GuiGraphicsExtractor g,Rect r,double scale,float mx,float my,
            net.minecraft.world.entity.LivingEntity player) {
        if(r==null || r.width()<=0 || r.height()<=0)return;
        var pose=g.pose();
        var a=pose.transformPosition(r.x(),r.y(),new org.joml.Vector2f());
        var b=pose.transformPosition(r.x()+r.width(),r.y()+r.height(),new org.joml.Vector2f());
        int left=Math.round(a.x),top=Math.round(a.y),right=Math.round(b.x),bottom=Math.round(b.y);
        if(right<=left || bottom<=top)return;
        var mouse=pose.transformPosition(mx,my,new org.joml.Vector2f());
        float zoom=Math.min((b.x-a.x)/r.width(),(b.y-a.y)/r.height());
        g.enableScissor(r.x(),r.y(),r.x()+r.width(),r.y()+r.height());
        try {
            g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),0xFF000000);
            pose.pushMatrix();
            try {
                pose.identity();
                InventoryScreen.extractEntityInInventoryFollowsMouse(g,left,top,right,bottom,
                    Math.max(1,(int)Math.round(30*scale*zoom)),.0625f,mouse.x,mouse.y,player);
            } finally {pose.popMatrix();}
        } finally {g.disableScissor();}
    }
    public static void preview(GuiGraphicsExtractor g,Slot slot,NativeSlotLayout.Box b,ItemStack stack,net.minecraft.client.gui.Font font){
        var r=b.rect();g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y()).scale(b.scale());g.blit(RenderPipelines.GUI_TEXTURED,TEXTURE,0,0,slot.x-1,slot.y-1,18,18,256,256);if(stack.isEmpty()){var icon=slot.getNoItemIcon();if(icon!=null)g.blitSprite(RenderPipelines.GUI_TEXTURED,icon,1,1,16,16);}else{g.item(stack,1,1);g.itemDecorations(font,stack,1,1);}}finally{g.pose().popMatrix();}
    }
    public void begin(){clearGesture();if(active()){ownedPress=dev.hudinfo.inventory.container.PresentationLease.press();holding=true;}}
    // Widgets can consume release before the base hook. Keep only pending quick-craft/double-click.
    public void afterPress(){if(!holding)return;var s=screen.get();if(s==null)return;var a=(InventoryScreenAccess)s;if(!a.hudinfo$quickCrafting()&&!a.hudinfo$doubleclick()){clearGesture();return;}var m=s.getMenu();state=m.getStateId();container=m.containerId;carried=m.getCarried().copy();snapshot=m.slots.stream().map(v->v.getItem().copy()).toList();}
    public boolean safe(){if(!holding)return true;var s=screen.get();var c=Minecraft.getInstance();if(cancelled||s==null||c.player==null||c.player.containerMenu!=s.getMenu()||!active())return false;var m=s.getMenu();if(state!=m.getStateId()||container!=m.containerId||snapshot.size()!=m.slots.size()||!ItemStack.matches(carried,m.getCarried()))return false;for(int i=0;i<snapshot.size();i++)if(!ItemStack.matches(snapshot.get(i),m.getSlot(i).getItem()))return false;return true;}
    // Keep a cancelled pending gesture until release; also invalidate native double-click history.
    public void cancel(){if(!holding&&!active())return;cancelled=holding;snapshot=List.of();carried=ItemStack.EMPTY;var s=screen.get();if(s!=null){var a=(InventoryScreenAccess)s;a.hudinfo$quickCrafting(false);a.hudinfo$quickCraftSlots().clear();a.hudinfo$doubleclick(false);a.hudinfo$skipRelease(true);a.hudinfo$lastClickSlot(null);}}
    public void clearGesture(){holding=false;cancelled=false;snapshot=List.of();carried=ItemStack.EMPTY;}
    public void close(){cancel();clearGesture();layout=NativeSlotLayout.empty();var s=screen.get();if(s!=null){buttonCompatible=buttonKnown(s);positionButton(s);}recipeButton.clear();placedButton=null;screen.clear();if(current.get()==this)current.clear();}
}
