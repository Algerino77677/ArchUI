package dev.hudinfo.protection;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.menu.MenuOptions;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.*;

/** Small explicit hover actions. Each press owns its complete multi-button gesture. No item click opens this UI. */
public final class ProtectionControls {
 private static WeakReference<AbstractContainerScreen<?>> owner=new WeakReference<>(null);
 private static Slot selected,crossed;
 private static Rect selectedBounds,slot,eye,recipes,uses;
 private static int pressed,pendingAction;
 private static long crossedAt;
 private static int prevX,prevY;
 private static ItemStack pendingRecipe=ItemStack.EMPTY;
 private static long placementRevision=-1;
 private static int placementWidth,placementHeight;
 private static boolean empty;
 private static WeakReference<net.minecraft.client.multiplayer.ClientLevel> actionWorld=new WeakReference<>(null);
 private static void reset(){
     selected=crossed=null;
     selectedBounds=slot=eye=recipes=uses=null;
     pendingRecipe=ItemStack.EMPTY;
     pendingAction=pressed=0;
     placementRevision=-1;
 }
 private static long resources=-1;private static final Map<String,Identifier> sprites=new HashMap<>();
 private static net.minecraft.client.player.RemotePlayer demoPlayer;private static java.util.List<ItemStack> sampleItems;private static long sampleDraws;public static long sampleDraws(){return sampleDraws;}
 public static void lifecycle(Minecraft mc){
     boolean changed=actionWorld.get()!=mc.level;
     if(changed || (owner.get()!=mc.gui.screen() && (owner.get()!=null || selected!=null || pressed!=0))){
         if(changed)actionWorld=new WeakReference<>(mc.level);
         owner.clear();
         reset();
     }
     if(demoPlayer!=null&&demoPlayer.level()!=mc.level){demoPlayer=null;sampleItems=null;}
 }
 private static Identifier sprite(String key){long revision=HudInfoClient.instance().themes().resourceRevision();if(resources!=revision){resources=revision;sprites.clear();}return sprites.computeIfAbsent(key,k->mc().getResourceManager().getResource(HudInfoClient.id("textures/gui/sprites/protection/"+k+".png")).isPresent()?HudInfoClient.id("protection/"+k):Identifier.withDefaultNamespace("widget/checkbox_selected"));}
 private static Minecraft mc(){return Minecraft.getInstance();}
 public static void icon(GuiGraphicsExtractor g,String key,int x,int y,int size,int color){if(key.equals("lock_open")||key.equals("lock_closed")){int[] rows=key.equals("lock_closed")?CLOSED:OPEN;for(int yy=0;yy<8;yy++)for(int xx=0;xx<8;xx++)if((rows[yy]&(1<<xx))!=0)g.fill(x+xx*size/8,y+yy*size/8,x+(xx+1)*size/8,y+(yy+1)*size/8,color);return;}g.blitSprite(RenderPipelines.GUI_TEXTURED,sprite(key),x,y,size,size,color);}
 public static Rect bounds(AbstractContainerScreen<?> screen,Slot target){var access=(InventoryScreenAccess)screen;var nativeSlots=dev.hudinfo.inventory.studio.NativeSlotAdapter.get(screen);if(nativeSlots!=null&&nativeSlots.box(target)!=null){var b=nativeSlots.bounds(target);if(b!=null)return b;}var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(screen);if(container!=null&&container.moved(target)){var b=container.cell(target);return b==null?null:new Rect(b.x(),b.y(),b.size(),b.size());}if(screen.getClass()==InventoryScreen.class){var a=HudInfoClient.instance().inventoryInfo().adapter();if(a!=null&&a.custom())for(var b:a.cells())if(b.menuSlotId()==target.index)return new Rect(b.x(),b.y(),b.size(),b.size());}var creative=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(screen);if(creative!=null&&creative.active()){if(creative.moved(target))return creative.slotBounds(target);var l=access.hudinfo$left();var t=access.hudinfo$top();return creative.plan().project(new Rect(l+target.x,t+target.y,16,16),l,t);}return new Rect(access.hudinfo$left()+target.x,access.hudinfo$top()+target.y,16,16);}
 private static boolean at(Rect r,double x,double y){return r!=null&&r.contains(x,y);}
 static Slot slotAt(AbstractContainerScreen<?> s,double x,double y){
     var creative=CreativeNativeAdapter.get(s);
     return creative!=null&&creative.active()?creative.slotAt(x,y):((InventoryScreenAccess)s).hudinfo$slotAt(x,y);
 }
 private static boolean widgetAt(AbstractContainerScreen<?> s,net.minecraft.client.gui.components.AbstractWidget w,double x,double y){
     var a=CreativeNativeAdapter.get(s);
     if(a!=null&&a.active())return a.widgetBounds(w).contains(x,y);
     return x>=w.getX()&&y>=w.getY()&&x<w.getX()+w.getWidth()&&y<w.getY()+w.getHeight();
 }
 private static Rect widgetBounds(AbstractContainerScreen<?> s,net.minecraft.client.gui.components.AbstractWidget widget){
     var a=CreativeNativeAdapter.get(s);
     return a==null?new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight()):a.widgetBounds(widget);
 }
 static boolean foreign(AbstractContainerScreen<?> s,double x,double y){
     if(s==null||dev.hudinfo.recipe.RecipeViewer.reserved((int)x,(int)y))return true;
     for(var child:s.children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget w
             &&w.visible&&widgetAt(s,w,x,y))return true;
     var a=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);
     if(a!=null&&a.presentation().foreignAt(x,y))return true;
     if(s.getClass()==InventoryScreen.class){
         var player=HudInfoClient.instance().inventoryInfo().adapter();
         if(player!=null&&player.isScreen(s)&&player.presentation().foreignAt(x,y))return true;
     }
     return HudInfoClient.instance().inventoryInfo().preview().ownsPointer(x,y);
 }
 private static int actionAt(double x,double y){
     return at(slot,x,y)?2:at(eye,x,y)?3:at(recipes,x,y)?4:at(uses,x,y)?5:0;
 }
 private static double distance(Rect r,int x,int y){
     if(r==null)return Double.POSITIVE_INFINITY;
     return Math.hypot(x-r.x()-r.width()/2,y-r.y()-r.height()/2);
 }
 // Keep a usable path to each action, including actions in a distant gutter.
    // Leaving the row must not leave a floating hit target on the avatar.
    private static boolean reaches(Rect from,Rect to,int x,int y){
        if(to==null)return false;
        double x0=from.x()+from.width()*.5, y0=from.y()+from.height()*.5;
        double dx=to.x()+to.width()*.5-x0, dy=to.y()+to.height()*.5-y0;
        double t=Math.clamp(((x-x0)*dx+(y-y0)*dy)/Math.max(1,dx*dx+dy*dy),0,1);
        double offX=x-x0-t*dx, offY=y-y0-t*dy;
        double radius=4+Math.max(Math.max(from.width(),from.height()),Math.max(to.width(),to.height()))*.5;
        return offX*offX+offY*offY<=radius*radius;
    }
    private static boolean onPath(int x,int y){
        var origin=selectedBounds;
        return origin!=null&&(origin.contains(x,y)||actionAt(x,y)!=0||
            reaches(origin,slot,x,y)||reaches(origin,eye,x,y)||
            reaches(origin,recipes,x,y)||reaches(origin,uses,x,y));
    }
    // A gutter button for an interior stack can be several cells away. A movement
 // across intermediate slots must not silently retarget the user's action.
 private static boolean crossing(Slot hovered,int x,int y){
     if(hovered==null||hovered==selected||selected==null){crossed=null;return false;}
     long now=System.nanoTime();
     boolean approaching=distance(slot,x,y)<distance(slot,prevX,prevY)
         ||distance(eye,x,y)<distance(eye,prevX,prevY)
         ||distance(recipes,x,y)<distance(recipes,prevX,prevY)
         ||distance(uses,x,y)<distance(uses,prevX,prevY);
     if(crossed!=hovered){
         crossed=hovered;crossedAt=approaching?now:0;
     }
     return crossedAt!=0 && now-crossedAt<145_000_000L;
 }
 public static void draw(AbstractContainerScreen<?> screen,GuiGraphicsExtractor g,int mx,int my){
     var area=CreativeNativeAdapter.get(screen);
     if(area==null||!area.rendering()){drawAt(screen,g,mx,my);return;}
     // Controls and their pointer regions already use projected GUI pixels.
     g.pose().pushMatrix();
     try{area.inverse(g);drawAt(screen,g,area.mouseX(),area.mouseY());}
     finally{g.pose().popMatrix();}
 }
 private static void drawAt(AbstractContainerScreen<?> screen,GuiGraphicsExtractor g,int mx,int my){
     boolean protection=InventoryProtection.enabled();
     boolean recipe=dev.hudinfo.recipe.RecipeViewer.context("recipesInventory");
     if(!InventoryProtection.known(screen)||mc().gui.screen()!=screen||!(protection||recipe)
             || HudInfoClient.instance().inventoryInfo().preview().browser().ownsKnownInput(screen)){
         if(owner.get()==screen&&pressed==0)reset();
         return;
     }
     if(owner.get()!=screen){reset();owner=new WeakReference<>(screen);}
     if(pressed==0){
         if(!screen.getMenu().getCarried().isEmpty()){if(selected!=null)reset();return;}
         if(selected!=null&&!InventoryProtection.eligible(screen,selected))reset();
         var hovered=slotAt(screen,mx,my);
         if(hovered!=null&&!InventoryProtection.eligible(screen,hovered)){reset();return;}
            if(hovered==null&&selected!=null&&!onPath(mx,my)){reset();return;}
         if(hovered!=null&&!crossing(hovered,mx,my)&&selected!=hovered){selected=hovered;selectedBounds=null;}
         prevX=mx;prevY=my;
     }
     if(selected==null)return;
     var box=bounds(screen,selected);
     if(box==null||box.x()+box.width()<=0||box.y()+box.height()<=0){reset();return;}
     var app=HudInfoClient.instance();
     long revision=31L*app.configs().revision()+app.themes().resourceRevision();
     revision=31*revision+(recipe?1:0);
     revision=31*revision+(protection?1:0);
     if(!box.equals(selectedBounds)||placementRevision!=revision||placementWidth!=screen.width
             ||placementHeight!=screen.height||empty!=selected.getItem().isEmpty()){
         selectedBounds=box;placementRevision=revision;placementWidth=screen.width;placementHeight=screen.height;
         empty=selected.getItem().isEmpty();
         place(screen,selected,protection,recipe);
     }
     if(slot!=null&&protection){
         boolean enabled=InventoryProtection.options().flag("locksEnabled");
         boolean locked=enabled&&InventoryProtection.locked(selected);
         paint(g,slot,locked?"lock_closed":"lock_open",locked,mx,my,!enabled?"enable":locked?"unlock":"lock");
         if(!enabled&&!at(slot,mx,my))g.fill(slot.x(),slot.y(),slot.x()+slot.width(),slot.y()+slot.height(),0x63171D29);
         if(at(slot,mx,my))g.outline(box.x()-1,box.y()-1,box.width()+2,box.height()+2,0xFFF4C65E);
     }
     if(eye!=null&&protection){
         var armor=ArmorVisibility.slot(InventoryProtection.address(selected));
         if(armor!=null){
             boolean visible=InventoryProtection.options().flag(ArmorVisibility.key(armor));
             paint(g,eye,visible?"eye":"eye_off",false,mx,my,(visible?"hide_":"show_")+armor.name().toLowerCase(Locale.ROOT));
         }
     }
     paintRecipe(g,recipes,"R",mx,my,"recipes");
     paintRecipe(g,uses,"U",mx,my,"uses");
 }
 private static boolean clear(AbstractContainerScreen<?> s,int x,int y,int w,int h){
     if(x<2||y<2||x+w>s.width-2||y+h>s.height-2)return false;
     Rect candidate=new Rect(x-1,y-1,w+2,h+2);
     if(slot!=null&&candidate.intersects(slot)||eye!=null&&candidate.intersects(eye))return false;
     var access=(InventoryScreenAccess)s;
     int left=access.hudinfo$left(),top=access.hudinfo$top(),width=access.hudinfo$width();
     if(s.getClass()==InventoryScreen.class){
         var a=HudInfoClient.instance().inventoryInfo().adapter();
         if(a!=null&&a.presentation().active()){
             for(var label:a.presentation().labelAreas())if(candidate.intersects(label))return false;
         }else if(candidate.intersects(new Rect(left+84,top,width-84,16)))return false;
     }else if(s.getClass()==CreativeModeInventoryScreen.class){
         if(creativeObstacle(s,candidate,false))return false;
     }else if(candidate.intersects(new Rect(left,top,width,14)))return false;
     var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);
     if(container!=null)for(var label:container.labelAreas())if(candidate.intersects(label))return false;
     for(var other:s.getMenu().slots){
         if(!other.isActive())continue;
         var b=bounds(s,other);
         if(b!=null&&candidate.intersects(b))return false;
     }
     for(var child:s.children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget wgt
             &&wgt.visible&&candidate.intersects(widgetBounds(s,wgt)))return false;
     for(int px=x;px<=x+w-1;px+=Math.max(1,(w-1)/3))for(int py=y;py<=y+h-1;py+=Math.max(1,(h-1)/3))
         if(foreign(s,px,py))return false;
     return true;
 }
 /** Preserve actual Creative tabs, native scroll lane and custom panels. */
 public static boolean creativeObstacle(AbstractContainerScreen<?> s,Rect candidate,boolean dock){
     if(s.getClass()!=CreativeModeInventoryScreen.class)return false;
     var access=(InventoryScreenAccess)s;
     int left=access.hudinfo$left(),top=access.hudinfo$top(),w=access.hudinfo$width(),h=access.hudinfo$height();
     var nativeArea=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(s);
     boolean custom=nativeArea!=null&&nativeArea.active();
     if(dock){
         var r=new Rect(left-2,top-32,w+4,h+64);
         if(custom){
             for(var pane:nativeArea.plan().panes().values())if(candidate.intersects(pane.bounds()))return true;
             r=nativeArea.plan().project(r,left,top);
         }
         return candidate.intersects(r);
     }
     for(var r:new Rect[]{new Rect(left,top-32,w,34),new Rect(left,top+h-2,w,34),
             new Rect(left+173,top+14,16,98)}){
         if(candidate.intersects(custom?nativeArea.plan().project(r,left,top):r))return true;
     }
     return false;
 }
 /** Native leftPos can be in the middle of a projected inventory. Derive both
  * gutters from the actual row, including labels, before trying wider fallbacks. */
 private static Rect gutter(AbstractContainerScreen<?> s,Rect source,int width){
     int l=source.x(),r=source.x()+source.width(),y=source.y();
     for(var other:s.getMenu().slots){
         if(!other.isActive())continue;
         var b=bounds(s,other);
         if(b==null||b.x()+b.width()<=0||b.y()+b.height()<=y-1||b.y()>=y+13)continue;
         l=Math.min(l,b.x());r=Math.max(r,b.x()+b.width());
     }
     var player=HudInfoClient.instance().inventoryInfo().adapter();
     var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);
     var labels=player!=null&&player.isScreen(s)?player.presentation().labelAreas():
         container!=null?container.labelAreas():java.util.List.<Rect>of();
     for(var label:labels){
         if(label.y()+label.height()<=y-1||label.y()>=y+13)continue;
         // A separate search panel or station must not move the controls away from this grid.
         if(label.x()>r+12||label.x()+label.width()<l-12)continue;
         l=Math.min(l,label.x());r=Math.max(r,label.x()+label.width());
     }
     int xl=l-width-3,xr=r+3;
     boolean nearLeft=source.x()-l<=r-source.x()-source.width();
     for(int offset:new int[]{0,6,-6,14,-14,28,-28}){
         for(int side=0;side<2;side++){
             int x=(side==0)==nearLeft?xl:xr;
             if(clear(s,x,y+offset,width,12))return new Rect(x,y+offset,width,12);
         }
     }
     return null;
 }
 private static void place(AbstractContainerScreen<?> s,Slot target,boolean protection,boolean recipe){
     slot=eye=recipes=uses=null;
     var b=selectedBounds;var access=(InventoryScreenAccess)s;
     if(protection){
         boolean armor=ArmorVisibility.slot(InventoryProtection.address(target))!=null;
         int w=armor?26:12;
         int left=b.x()-w-3,right=b.x()+b.width()+3, y=b.y();
         int xl=access.hudinfo$left()-w-4,xr=access.hudinfo$left()+access.hudinfo$width()+4;
         Rect area=null;
         for(var p:new int[][]{{left,y},{left,y+5},{left,y-5},{right,y},{right,y+5},
                 {b.x(),b.y()-15},{b.x(),b.y()+b.height()+3}}){
             if(clear(s,p[0],p[1],w,12)){area=new Rect(p[0],p[1],w,12);break;}
         }
         if(area==null)area=gutter(s,b,w);
         if(area==null)for(int x:new int[]{xl,xr,xl-16,xr+16}){
             if(clear(s,x,y,w,12)){area=new Rect(x,y,w,12);break;}
         }
         if(area!=null){
             boolean before=area.x()<b.x();
             slot=new Rect(area.x()+(armor&&!before?14:0),area.y(),12,12);
             if(armor)eye=new Rect(area.x()+(before?14:0),area.y(),12,12);
         }
     }
     if(!recipe||target.getItem().isEmpty())return;
     var o=dev.hudinfo.recipe.RecipeViewer.options();
     boolean r=dev.hudinfo.recipe.RecipeViewer.action(dev.hudinfo.recipe.RecipeViewer.Action.RECIPES);
     boolean u=dev.hudinfo.recipe.RecipeViewer.action(dev.hudinfo.recipe.RecipeViewer.Action.USES);
     if(o.opacity<=0||(!r&&!u))return;
     int size=Math.clamp((int)(o.number("recipeSize")*o.placement.scale),8,32);
     int width=r&&u?2*size+2:size;
     int top=o.text("recipePosition").equals("TOP")?5:s.height-size-5;
     for(var xy:new int[][]{{(s.width-width)/2,top},{s.width-width-5,top},{5,top},{s.width-width-5,28},{s.width-width-5,s.height-size-32}}){
         int x=xy[0]+(int)Math.round(o.placement.x*s.width),y=xy[1]+(int)Math.round(o.placement.y*s.height);
         if(!clear(s,x,y,width,size))continue;
         if(r){recipes=new Rect(x,y,size,size);x+=size+2;}
         if(u)uses=new Rect(x,y,size,size);
         return;
     }
 }
 private static void paintRecipe(GuiGraphicsExtractor g,Rect r,String icon,int mx,int my,String key){if(r==null||!dev.hudinfo.recipe.RecipeViewer.ready())return;var o=dev.hudinfo.recipe.RecipeViewer.options();dev.hudinfo.recipe.RecipeViewer.paintIcon(g,o,r.x(),r.y(),r.width(),icon,at(r,mx,my));if(at(r,mx,my)&&o.flag("recipeHints"))g.setTooltipForNextFrame(dev.hudinfo.recipe.RecipeViewer.text(key).copy().append(" · ").append(selected.getItem().getHoverName()),mx,my);}
 private static void paint(GuiGraphicsExtractor g,Rect b,String key,boolean active,int mx,int my,String tooltip){if(b==null)return;dev.hudinfo.theme.NativeSurface.panel(g,b.x()-1,b.y()-1,b.width()+2,b.height()+2,at(b,mx,my)?0xFF665182:0xEE171D29,0xAA847099,0xFFAD7AFF,false);icon(g,key,b.x(),b.y(),b.width(),active?0xFFFFD166:0xFFFFFFFF);if(at(b,mx,my))g.setTooltipForNextFrame(mc().font.split(Component.translatable("hudinfo.guard."+tooltip),Math.min(240,mc().getWindow().getGuiScaledWidth()-24)),mx,my);}
 public static boolean press(AbstractContainerScreen<?> s,MouseButtonEvent e){
     if(s==null||mc().gui.screen()!=s||owner.get()!=s||e.button()<0||e.button()>=Integer.SIZE)return false;
     var creative=CreativeNativeAdapter.get(s);
     if(creative!=null&&creative.active()&&creative.pending())return false; // already mapped by the native adapter
     if(pressed!=0){pressed|=1<<e.button();pendingAction=0;return true;}
     int action=actionAt(e.x(),e.y());
     if(action==0||foreign(s,e.x(),e.y())||!InventoryProtection.eligible(s,selected)
             || !Objects.equals(selectedBounds,bounds(s,selected)) || !s.getMenu().getCarried().isEmpty()
             || slotAt(s,e.x(),e.y())!=null
             || HudInfoClient.instance().inventoryInfo().preview().browser().ownsKnownInput(s))return false;
     if(action<4&&!InventoryProtection.enabled())return false;
     pressed=1<<e.button();
     InventoryProtection.cancelGesture(s);
     if(e.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT){
         pendingAction=action;
         pendingRecipe=selected.getItem().copy();
     }
     return true;
 }
 public static boolean release(AbstractContainerScreen<?> s,MouseButtonEvent e){
     if(s==null||owner.get()!=s||pressed==0||e.button()<0||e.button()>=Integer.SIZE||(pressed&(1<<e.button()))==0)return false;
     pressed&=~(1<<e.button());
     InventoryProtection.cancelGesture(s);
     if(pressed!=0)return true;
     int action=pendingAction;
     var stack=pendingRecipe;
     pendingRecipe=ItemStack.EMPTY;pendingAction=0;
     if(action==0||actionAt(e.x(),e.y())!=action||mc().gui.screen()!=s
             || !InventoryProtection.eligible(s,selected)||!Objects.equals(selectedBounds,bounds(s,selected))
             || !s.getMenu().getCarried().isEmpty()||!ItemStack.matches(stack,selected.getItem())
             || foreign(s,e.x(),e.y())||slotAt(s,e.x(),e.y())!=null
             || HudInfoClient.instance().inventoryInfo().preview().browser().ownsKnownInput(s))return true;
     if(action==2&&InventoryProtection.enabled()){
         if(InventoryProtection.options().flag("locksEnabled"))InventoryProtection.toggleSlot(s,selected);
         else if(InventoryProtection.commit("locksEnabled",new com.google.gson.JsonPrimitive(true)))InventoryProtection.feedback("enabled");
     }else if(action==3&&InventoryProtection.enabled()){
         var armor=ArmorVisibility.slot(InventoryProtection.address(selected));
         if(armor!=null)ArmorVisibility.toggle(armor);
     }else if(action>=4&&dev.hudinfo.recipe.RecipeViewer.context("recipesInventory")){
         dev.hudinfo.recipe.RecipeViewer.open(stack,action==4?dev.hudinfo.recipe.RecipeViewer.Action.RECIPES:dev.hudinfo.recipe.RecipeViewer.Action.USES);
     }
     return true;
 }
 public static java.util.List<Rect> reserved(){
     if(owner.get()!=mc().gui.screen())return List.of();
     if(slot==null&&eye==null&&recipes==null&&uses==null)return List.of();
     return java.util.stream.Stream.of(slot,eye,recipes,uses).filter(Objects::nonNull).toList();
 }
 public static boolean holding(Object s){return owner.get()==s&&pressed!=0;}
 public static Rect action(String name){return switch(name){case "recipes"->recipes;case "uses"->uses;case "slot"->slot;case "eye"->eye;default->null;};}
 public static void decorate(GuiGraphicsExtractor g,Slot target){if(!InventoryProtection.enabled())return;var s=mc().gui.screen();if(!(s instanceof AbstractContainerScreen<?> screen)||!InventoryProtection.eligible(screen,target))return;var o=InventoryProtection.options();int mode=o.flag("locksEnabled")?InventoryProtection.slotMode(target):0,severity=InventoryProtection.severity(target.getItem(),o);if(!o.flag("lockIndicators"))return;if(mode==0&&severity==0)return;int count=(mode>0?1:0)+(severity>0?1:0);int x=target.x+(o.text("lockCorner").equals("TOP_RIGHT")?16-count*5:0),y=target.y;double alpha=o.number("lockOpacity");if(mode>0){int c=dev.hudinfo.theme.ThemeStyle.argb(o.text("slotLockColor"),alpha);g.fill(target.x-1,target.y-1,target.x+17,target.y,c);g.fill(target.x-1,target.y+16,target.x+17,target.y+17,c);g.fill(target.x-1,target.y,target.x,target.y+16,c);g.fill(target.x+16,target.y,target.x+17,target.y+16,c);}if(severity>0)icon(g,"warning",x,y,5,dev.hudinfo.theme.ThemeStyle.argb(o.text(severity==2?"guardCriticalColor":"guardWarningColor"),alpha));}
    private static final String[] MODEL_FIELDS={"showHelmet","showChestplate","showLeggings","showBoots"};
    private record Line(net.minecraft.util.FormattedCharSequence text, int x, int y, boolean accent) {}
    private record GuardLayout(net.minecraft.client.gui.Font font, net.minecraft.locale.Language language, long revision,
        double scale, boolean demo, boolean ready, dev.hudinfo.hud.HudGeometry.Size size, int modelY, int[] eyes, int itemsY, List<Line> text) {}
    private static GuardLayout lastSample;
    private static int append(List<Line> out, net.minecraft.client.gui.Font font, double scale, int line,
            String key, int x, int y, int width, boolean accent) {
        for (var part:font.split(Component.translatable(key),Math.max(1,(int)Math.floor(width/scale)))) {
            out.add(new Line(part,x,y,accent));
            y+=line;
        }
        return y;
    }

    private static GuardLayout layout(Minecraft mc, dev.hudinfo.theme.ThemeStyle style, boolean demo) {
        var font=mc.font;
        var language=net.minecraft.locale.Language.getInstance();
        long revision=HudInfoClient.instance().themes().resourceRevision();
        double scale=style.textScale;
        boolean ready=mc.player!=null&&mc.level!=null;
        var old=lastSample;
        if (old!=null&&old.font()==font&&old.language()==language&&old.revision()==revision
                &&old.scale()==scale&&old.demo()==demo&&old.ready()==ready) return old;
        int w=264, pad=8;
        int line=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(font)*scale)+2;
        var lines=new ArrayList<Line>();
        int y=append(lines,font,scale,line,demo?"hudinfo.guard.demo":"hudinfo.guard.actual",
            pad,pad,w-2*pad,true)+6;
        int top=y;
        int[] eyes=new int[4];
        int itemsY=0;
        if (ready) {
            for(int i=0;i<MODEL_FIELDS.length;i++) {
                int before=y;
                y=append(lines,font,scale,line,"hudinfo.menu.local_"+MODEL_FIELDS[i],133,y,w-133-pad,false);
                eyes[i]=before+Math.max(0,(y-before-10)/2);
                y=Math.max(before+20,y+6);
            }
            itemsY=Math.max(top+130,y)+6;
            y=append(lines,font,scale,line,demo?"hudinfo.guard.demo_help":"hudinfo.guard.live_hotbar",
                pad,itemsY+25,w-2*pad,false);
        } else y=append(lines,font,scale,line,"hudinfo.menu.world_required",pad,y,w-2*pad,false);
        return lastSample=new GuardLayout(font,language,revision,scale,demo,ready,
            new dev.hudinfo.hud.HudGeometry.Size(w,y+pad),top,eyes,itemsY,lines);
    }

    public static dev.hudinfo.hud.HudGeometry.Size sampleSize(Minecraft mc,dev.hudinfo.theme.ThemeStyle style,boolean demo) {
        return layout(mc,style,demo).size();
    }

    /** The guard editor is read-only. A sample lock never describes a live slot. */
    public static void sample(dev.hudinfo.theme.HudPainter p,MenuOptions o,boolean demo) {
        var mc=mc();
        var g=p.graphics();
        var plan=layout(mc,p.style(),demo);
        p.panel((int)plan.size().width(),(int)plan.size().height());
        for (var label:plan.text()) p.text(label.text(),label.x(),label.y(),label.accent());
        if (!plan.ready()) return;
        if(demo&&(demoPlayer==null||demoPlayer.level()!=mc.level)){
            demoPlayer=new net.minecraft.client.player.RemotePlayer(mc.level,mc.player.getGameProfile());
            demoPlayer.setId(-4141);
            demoPlayer.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));
            demoPlayer.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
            demoPlayer.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.DIAMOND_LEGGINGS));
            demoPlayer.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.DIAMOND_BOOTS));
        }
        var previous=ArmorVisibility.CANVAS.get();
        g.pose().pushMatrix();
        ArmorVisibility.CANVAS.set(o);
        try {
            g.pose().translate(5,plan.modelY()-15);
            previewModel(g,demo?demoPlayer:mc.player);
            sampleDraws++;
        } finally {
            if(previous==null)ArmorVisibility.CANVAS.remove();else ArmorVisibility.CANVAS.set(previous);
            g.pose().popMatrix();
        }
        for(int i=0;i<MODEL_FIELDS.length;i++)
            icon(g,o.flag(MODEL_FIELDS[i])?"eye":"eye_off",119,plan.eyes()[i],9,-1);
        if (demo&&sampleItems==null) sampleItems=List.of(new ItemStack(Items.DIAMOND),new ItemStack(Items.DIAMOND),
            new ItemStack(Items.DIAMOND),new ItemStack(Items.DIAMOND),new ItemStack(Items.DIAMOND_PICKAXE));
        int count=demo?sampleItems.size():9;
        for(int i=0;i<count;i++){
            int x=8+(i*2+1)*248/(2*count)-8,y=plan.itemsY();
            var slot=demo?null:mc.player.inventoryMenu.getSlot(36+i);
            var stack=demo?sampleItems.get(i):slot.getItem();
            p.presentedItem(stack,x,y,false,false);
            if(!demo&&!stack.isEmpty())g.itemDecorations(p.font(),stack,x,y);
            if(demo||o.flag("locksEnabled")){
                boolean locked=demo?i!=0:InventoryProtection.locked(slot);
                icon(g,locked?"lock_closed":"lock_open",x-3,y-3,8,locked?0xFF80BBFF:-1);
            }
        }
    }
 private static void previewModel(GuiGraphicsExtractor g,net.minecraft.world.entity.LivingEntity entity){var pose=g.pose();var a=pose.transformPosition(0,15,new org.joml.Vector2f());var b=pose.transformPosition(110,145,new org.joml.Vector2f());float scale=Math.max(.05f,Math.abs(b.x-a.x)/110);pose.pushMatrix();try{pose.identity();InventoryScreen.extractEntityInInventoryFollowsMouse(g,(int)a.x,(int)a.y,(int)b.x,(int)b.y,Math.max(1,(int)(45*scale)),.0625f,(a.x+b.x)/2,(a.y+b.y)/2,entity);}finally{pose.popMatrix();}}
 private static final int[] CLOSED={60,66,66,126,126,102,126,126},OPEN={60,66,2,126,126,102,126,126};
 private ProtectionControls(){}
}
