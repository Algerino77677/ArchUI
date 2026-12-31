package dev.hudinfo.nearby;
import dev.hudinfo.HudInfoClient;import dev.hudinfo.menu.MenuOptions;import dev.hudinfo.mixin.InventoryScreenAccess;import dev.hudinfo.protection.InventoryProtection;import java.lang.ref.WeakReference;import java.util.*;import net.fabricmc.fabric.api.client.screen.v1.*;import net.minecraft.client.Minecraft;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.components.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.gui.screens.inventory.*;import net.minecraft.client.input.MouseButtonEvent;import net.minecraft.network.chat.Component;import net.minecraft.world.item.*;import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
/** Native icon buttons with one captured gesture; all placement/input uses the same safe rectangles. */
public final class NearbyPanel {
 private record Entry(Button button,ItemStack icon,NearbyStations.Target target,int action){}
 private static WeakReference<AbstractContainerScreen<?>> owner=new WeakReference<>(null);private static List<Entry> entries=List.of();private static List<?> lastTargets;private static MenuOptions lastOptions;private static int page;private static int stamp;private static long placementStamp=Long.MIN_VALUE;private static int held;private static Entry pressed;private static boolean expanded,history;
 private static boolean historyEnabled(){var m=HudInfoClient.instance().configs().current().modules.get("inventory_ui");return dev.hudinfo.config.KnownStorageOptions.read(m==null?null:m.settings).enabled();}
 private static boolean modal(AbstractContainerScreen<?> s){return HudInfoClient.instance().inventoryInfo().preview().browser().ownsKnownInput(s);}
 private static final class NativeButton extends Button {
  final AbstractContainerScreen<?> host;final ItemStack icon;final NearbyStations.Target target;final Component label;final int action;int rank;
  NativeButton(AbstractContainerScreen<?> host,int size,ItemStack icon,Component label,NearbyStations.Target target,int action){super(0,0,size,size,label,button->{if(held==0&&current(host,button))activate(host,target,action);},DEFAULT_NARRATION);this.host=host;this.icon=icon;this.target=target;this.label=label;this.action=action;}
  @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt){var o=NearbyStations.options();if(!entries.isEmpty()&&entries.getFirst().button()==this){int x=getX(),y=getY(),right=x+getWidth(),bottom=y+getHeight();boolean visible=true;for(var e:entries){var button=e.button();visible&=button.visible;x=Math.min(x,button.getX());y=Math.min(y,button.getY());right=Math.max(right,button.getX()+button.getWidth());bottom=Math.max(bottom,button.getY()+button.getHeight());}if(visible)dev.hudinfo.theme.NativeSurface.panel(g,x,y,right-x,bottom-y,dev.hudinfo.theme.ThemeStyle.argb(o.text("background"),o.number("panelOpacity")),dev.hudinfo.theme.ThemeStyle.argb(o.text("border"),.65),dev.hudinfo.theme.ThemeStyle.argb(o.text("accent"),1),true);}boolean hover=isHoveredOrFocused(),selected=target!=null&&!NearbyStations.history().isEmpty()&&NearbyStations.history().getLast().pos().equals(target.pos());int accent=dev.hudinfo.theme.ThemeStyle.argb(o.text("accent"),1);if(action==3)accent=dev.hudinfo.theme.NativeSurface.mix(accent,0xFF80BBFF,65);int bg=dev.hudinfo.theme.ThemeStyle.argb(o.text("background"),o.number("panelOpacity")),border=dev.hudinfo.theme.ThemeStyle.argb(o.text("border"),o.number("panelOpacity"));dev.hudinfo.theme.NativeSurface.panel(g,getX(),getY(),getWidth(),getHeight(),dev.hudinfo.theme.NativeSurface.mix(bg,accent,active&&(hover||selected)?20:3),active&&(hover||selected)?accent:border,accent,selected);g.pose().pushMatrix();try{g.pose().translate(getX()+3,getY()+3).scale((getWidth()-6)/16f);g.item(icon,0,0);}finally{g.pose().popMatrix();}if(rank>0){g.pose().pushMatrix();try{g.pose().translate(getX()+getWidth()-7,getY()+getHeight()-6).scale(.6f);g.fill(-1,-1,11,9,0xE0191C28);g.text(Minecraft.getInstance().font,Component.literal(Integer.toString(rank)),0,0,0xFFE8DEF4,false);}finally{g.pose().popMatrix();}}if(!active)g.fill(getX()+2,getY()+2,getX()+getWidth()-2,getY()+getHeight()-2,0x6611131C);if(isFocused())g.outline(getX()-1,getY()-1,getWidth()+2,getHeight()+2,accent);}
 }
 public static void clear(){var s=owner.get();if(s!=null)for(var e:entries)Screens.getWidgets(s).remove(e.button());entries=List.of();owner.clear();lastTargets=null;lastOptions=null;placementStamp=Long.MIN_VALUE;held=0;pressed=null;expanded=history=false;page=0;}
 public static boolean tooltipBounds(net.minecraft.client.gui.navigation.ScreenRectangle r){if(owner.get()!=Minecraft.getInstance().gui.screen())return false;return entries.stream().anyMatch(e->e.button().visible&&e.button().getX()==r.left()&&e.button().getY()==r.top()&&e.button().getWidth()==r.width()&&e.button().getHeight()==r.height());}
 public static dev.hudinfo.ui.StudioTooltipPositioner tooltipPositioner(net.minecraft.client.gui.navigation.ScreenRectangle r){var blocked=new ArrayList<net.minecraft.client.gui.navigation.ScreenRectangle>();var s=owner.get();if(s!=null){for(var child:s.children())if(child instanceof AbstractWidget w&&w.visible)blocked.add(new net.minecraft.client.gui.navigation.ScreenRectangle(w.getX(),w.getY(),w.getWidth(),w.getHeight()));for(var slot:s.getMenu().slots){var box=dev.hudinfo.protection.ProtectionControls.bounds(s,slot);if(box!=null)blocked.add(new net.minecraft.client.gui.navigation.ScreenRectangle(box.x(),box.y(),box.width(),box.height()));}}return new dev.hudinfo.ui.StudioTooltipPositioner(r,List.copyOf(blocked));}
 private static boolean current(AbstractContainerScreen<?> s,Button button){
     return owner.get()==s && mc().gui.screen()==s && mc().player!=null &&
         mc().player.containerMenu==s.getMenu() && !modal(s) && button.active &&
         button.visible && owns(button) && s.children().contains(button);
 }
 // An external text field can return a saved focus after our layout changed.
 // Resolve only our own button on the original host, never by child index.
 public static boolean repairReturnedFocus(Screen screen){
     if(!(screen instanceof AbstractContainerScreen<?> s) || owner.get()!=s ||
        !(s.getFocused() instanceof NativeButton old) || old.host!=s ||
        !old.isFocused() || s.children().contains(old) || mc().gui.screen()!=s ||
        modal(s))return false;
     s.setFocused(null);
     for(var e:entries){
         var t=e.target();
         if(e.action()!=old.action || (t==null)!=(old.target==null))continue;
         if(t!=null && (t.kind()!=old.target.kind() || !t.pos().equals(old.target.pos())))continue;
         if(current(s,e.button())){s.setFocused(e.button());return false;}
     }
     return true;
 }
 public static boolean owns(Object widget){return owner.get()!=null&&entries.stream().anyMatch(e->e.button()==widget);}
 public static Button buttonFor(net.minecraft.core.BlockPos pos){return entries.stream().filter(e->e.target()!=null&&(e.target().pos().equals(pos)||NearbyStations.resolve(pos)!=null&&NearbyStations.canonicalPosition(e.target())==NearbyStations.canonicalPosition(NearbyStations.resolve(pos)))).map(Entry::button).findFirst().orElse(null);}
 public static Button historyButton(){return entries.stream().filter(e->e.action()==3).map(Entry::button).findFirst().orElse(null);}
 public static List<Button> buttons(){return entries.stream().map(Entry::button).toList();}
 public static void attach(Screen screen){if(!(screen instanceof AbstractContainerScreen<?> s)||!NearbyStations.known(s))return;if(NearbyStations.pending()&&NearbyStations.status().equals("queued"))NearbyStations.cancel("gesture");clear();owner=new WeakReference<>(s);if(NearbyStations.enabled())NearbyStations.discover();ScreenMouseEvents.allowMouseClick(s).register((v,e)->press(s,e));ScreenMouseEvents.allowMouseRelease(s).register((v,e)->release(s,e));ScreenMouseEvents.allowMouseDrag(s).register((v,e,dx,dy)->held==0);ScreenEvents.afterForeground(s).register((v,g,x,y,d)->draw(s,g,x,y));}
 private static boolean storage(AbstractContainerScreen<?> s){try{for(var k:NearbyStations.Kind.values())if(k.storage&&s.getMenu().getType()==k.menu)return true;}catch(UnsupportedOperationException ignored){}return false;}
 public static boolean availableOn(Screen screen){return screen instanceof AbstractContainerScreen<?> s&&visible(s,NearbyStations.options());}
 private static boolean visible(AbstractContainerScreen<?> s,MenuOptions o){return NearbyStations.enabled()&&NearbyStations.known(s)&&o.flag(NearbyStations.inventoryRoot(s)?"nearbyInventory":storage(s)?"nearbyStorage":"nearbyStations");}
 public static boolean safe(AbstractContainerScreen<?> s,Rect box){if(dev.hudinfo.protection.ProtectionControls.creativeObstacle(s,box,true))return false;if(s.getClass()==InventoryScreen.class){var a=HudInfoClient.instance().inventoryInfo().adapter();if(a!=null)for(var label:a.presentation().labelAreas())if(overlap(box,label))return false;}if(!dev.hudinfo.inventory.container.ModeControlPlacement.clearHud(s,box))return false;if(box.x()<2||box.y()<2||box.x()+box.width()>s.width-2||box.y()+box.height()>s.height-2)return false;for(var slot:s.getMenu().slots){var r=dev.hudinfo.protection.ProtectionControls.bounds(s,slot);if(r!=null&&overlap(box,r))return false;}for(var child:s.children())if(child instanceof AbstractWidget w&&w.visible&&entries.stream().noneMatch(e->e.button()==w)&&overlap(box,new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight())))return false;for(var r:dev.hudinfo.protection.ProtectionControls.reserved())if(overlap(box,r))return false;var inv=HudInfoClient.instance().inventoryInfo();if(inv.preview().frame()!=null&&overlap(box,inv.preview().frame().bounds()))return false;var book=dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(s);if(book!=null){
        if(book.active()){if(overlap(box,book.plan().reserve()))return false;}
        else {var original=book.originalSurface();if(original!=null&&original.bounds()!=null&&overlap(box,original.bounds()))return false;}
    }var a=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);if(a!=null&&a.occupiesPanel(box))return false;if(a!=null)for(var label:a.labelAreas())if(overlap(box,label))return false;for(int x=(int)box.x();x<box.x()+box.width();x+=3)for(int y=(int)box.y();y<box.y()+box.height();y+=3)if(dev.hudinfo.recipe.RecipeViewer.reserved(x,y)||a!=null&&a.presentation().foreignAt(x,y))return false;return true;}
 private static boolean overlap(Rect a,Rect b){return a.x()<b.x()+b.width()+2&&a.x()+a.width()+2>b.x()&&a.y()<b.y()+b.height()+2&&a.y()+a.height()+2>b.y();}
 /** Layout may become Custom after the first native frame. Repack on geometry changes, not every frame. */
 private static long placementStamp(AbstractContainerScreen<?> s){var access=(InventoryScreenAccess)s;long h=31L*s.width+s.height;h=31*h+access.hudinfo$left();h=31*h+access.hudinfo$top();h=31*h+access.hudinfo$width();h=31*h+access.hudinfo$height();
 if(s instanceof CreativeModeInventoryScreen creative){
     h=31*h+creative.getMenu().slots.size();
     h=31*h+System.identityHashCode(((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)creative).getSelectedTab());
     var adapter=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(s);
     if(adapter!=null&&adapter.active())h=31*h+adapter.plan().hashCode();
 }
 var survival=dev.hudinfo.inventory.studio.SurvivalPresentation.get(s);if(survival!=null){h=31*h+survival.builds();h=31*h+(survival.active()?1:0);if(survival.plan()!=null)h=31*h+survival.plan().bounds().hashCode();}var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);if(container!=null){h=31*h+container.presentation().epoch();h=31*h+container.builds();h=31*h+(container.presentation().active()?1:0);}h=31*h+dev.hudinfo.inventory.container.ModeControlPlacement.hudRegions(s).hashCode();for(var child:s.children())if(child instanceof AbstractWidget w&&w.visible&&!owns(w)){h=31*h+System.identityHashCode(w);h=31*h+w.getX();h=31*h+w.getY();h=31*h+w.getWidth();h=31*h+w.getHeight();}return h;}
 public static void tick(Minecraft mc){var s=owner.get();if(s==null||mc.gui.screen()!=s){if(s!=null||!entries.isEmpty())clear();return;}if(modal(s)){pressed=null;for(var e:entries){e.button().visible=false;e.button().active=false;}return;}var o=NearbyStations.options();if(!visible(s,o)){pressed=null;for(var e:entries)e.button().visible=false;return;}Entry restore=null;
 // An unrelated block-state update (e.g. a furnace igniting) is not a change
 // of the Return control. Defer only the target-list refresh until its release.
 // Never rebind a gesture to a replacement widget or a different host.
 long geometry=placementStamp(s);
 boolean returning=pressed!=null && pressed.action()==2 && soleCapture(s,pressed);
 boolean targetsChanged=lastTargets!=NearbyStations.targets();
 if((targetsChanged && !returning) || lastOptions!=o || stamp!=NearbyStations.history().hashCode()
         || placementStamp!=geometry){
     for(var entry:entries) if(s.getFocused()==entry.button()){
         restore=entry;
         s.setFocused(null);
         break;
     }
     pressed=null;page=Math.min(page,Math.max(0,(NearbyStations.targets().size()-1)/(int)o.number("nearbyMax")));rebuild(s,o);lastTargets=NearbyStations.targets();lastOptions=o;stamp=NearbyStations.history().hashCode();placementStamp=placementStamp(s);}String unsafe=NearbyStations.unsafe(s);for(var e:entries){var b=e.button();boolean valid=safe(s,new Rect(b.getX(),b.getY(),b.getWidth(),b.getHeight()));b.visible=valid;
     boolean self=pressed==e && soleCapture(s,e);
     boolean eligible=unsafe==null || self && NearbyStations.unsafe(s,true)==null;
     b.active=valid&&!NearbyStations.pending()&&(e.action()==1||e.action()==3||e.action()==5||eligible);
     if(pressed==e && (!self || !b.active))pressed=null;
     if(o.flag("nearbyTooltips")&&b instanceof NativeButton own){var label=own.label.copy().append("\n").append(NearbyStations.text(!eligible&&(e.target()!=null||e.action()==2)?unsafe:"server_authority"));b.setTooltip(Tooltip.create(label));}}
 repairReturnedFocus(s);
 if(restore!=null && s.getFocused()==null){
     for(var entry:entries){
         if(entry.action()!=restore.action() || !entry.button().active)continue;
         if(restore.target()!=null && (entry.target()==null ||
             entry.target().kind()!=restore.target().kind() ||
             !entry.target().pos().equals(restore.target().pos())))continue;
         s.setFocused(entry.button());
         break;
     }
 }
 }
 /** The surface can be wider than the underlying menu. Use the free gutter before
     * resting controls on empty panel padding. Explicit safe coordinates take priority. */
    private static Rect surface(AbstractContainerScreen<?> s) {
        var player=dev.hudinfo.inventory.studio.SurvivalPresentation.get(s);
        if(player!=null&&player.active())return player.plan().bounds();
        var creative=dev.hudinfo.inventory.creative.CreativeNativeAdapter.get(s);
        if(creative!=null&&creative.active())return creative.plan().bounds();
        var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);
        return container==null?null:container.compositionBounds();
    }
    private static int[] outside(AbstractContainerScreen<?> s,Rect panel,List<int[]> positions,int w,int h){
        for(var point:positions){
            var area=new Rect(point[0],point[1],w,h);
            if(!overlap(panel,area)&&safe(s,area))return point;
        }
        if(w>s.width-4||h>s.height-4)return null;
        int x0=Math.clamp(panel.x(),2,s.width-w-2);
        int y0=Math.clamp(panel.y(),2,s.height-h-2);
        for(int side:new int[]{s.width-w-2,2}){
            if(side<panel.x()+panel.width()+2&&side+w+2>panel.x())continue;
            for(int y:new int[]{y0,(s.height-h)/2,s.height-h-2})
                if(safe(s,new Rect(side,y,w,h)))return new int[]{side,y};
        }
        for(int edge:new int[]{2,s.height-h-2}){
            if(edge<panel.y()+panel.height()+2&&edge+h+2>panel.y())continue;
            for(int x:new int[]{x0,(s.width-w)/2,s.width-w-2})
                if(safe(s,new Rect(x,edge,w,h)))return new int[]{x,edge};
        }
        return null;
    }
    private static void rebuild(AbstractContainerScreen<?> s,MenuOptions o){for(var e:entries)Screens.getWidgets(s).remove(e.button());entries=List.of();var values=new ArrayList<Entry>();boolean collapsed=o.text("nearbyLayout").equals("COLLAPSED")&&!expanded;int max=(int)o.number("nearbyMax");if(collapsed)add(values,s,new ItemStack(Items.COMPASS),NearbyStations.text("expand"),null,1);else{if(!NearbyStations.inventoryRoot(s))add(values,s,new ItemStack(Items.PLAYER_HEAD),NearbyStations.text("inventory"),null,2);var ts=new ArrayList<>(NearbyStations.targets());if(o.flag("nearbyGrouping"))ts.sort(Comparator.comparing(x->x.kind().storage));for(var t:ts.stream().skip((long)page*max).limit(max).toList()){var label=(t.kind()==NearbyStations.Kind.DOUBLE_CHEST?Component.translatable("container.chestDouble"):t.state().getBlock().getName()).copy().append(Component.literal(String.format(java.util.Locale.ROOT," \u00b7 %.1fm",t.distance()))).append("\n").append(dev.hudinfo.inventory.preview.KnownStorageBrowser.text("position_short",t.pos().getX(),t.pos().getY(),t.pos().getZ()));add(values,s,new ItemStack(t.state().getBlock().asItem()),NearbyStations.text("open_nearby",label),t,0);((NativeButton)values.getLast().button()).rank=ts.indexOf(t)+1;}if(ts.size()>max)add(values,s,new ItemStack(Items.ARROW),NearbyStations.text("next"),null,5);if(o.flag("nearbyBreadcrumbs")&&historyEnabled())add(values,s,new ItemStack(Items.CLOCK),NearbyStations.text("saved_history"),null,3);if(o.text("nearbyLayout").equals("COLLAPSED"))add(values,s,new ItemStack(Items.MAP),NearbyStations.text("collapse"),null,1);}if(values.isEmpty())return;
 int size=(int)o.number("nearbyIconSize"),gap=(int)o.number("nearbySpacing"),count=values.size();int historyGap=count>1&&values.stream().anyMatch(e->e.action()==3)?5:0;boolean vertical=o.text("nearbyLayout").equals("VERTICAL");int w=vertical?size:count*(size+gap)-gap,h=vertical?count*(size+gap)-gap+historyGap:size;w+=vertical?0:historyGap;var a=(InventoryScreenAccess)s;int left=a.hudinfo$left(),top=a.hudinfo$top(),iw=a.hudinfo$width(),ih=a.hudinfo$height();var positions=new ArrayList<int[]>();switch(o.text("nearbyLayout").equals("CUSTOM")?"CUSTOM":o.text("nearbyAnchor")){case "BELOW"->positions.add(new int[]{left,top+ih+4});case "LEFT"->positions.add(new int[]{left-w-4,top});case "RIGHT"->positions.add(new int[]{left+iw+4,top});case "CUSTOM"->positions.add(new int[]{(int)o.number("nearbyX"),(int)o.number("nearbyY")});default->positions.add(new int[]{(s.width-w)/2,5});}positions.addAll(List.of(new int[]{left,top-h-4},new int[]{left,top+ih+4},new int[]{2,2},new int[]{s.width-w-2,2},new int[]{2,s.height-h-2}));int[] chosen=null;
        boolean manual=o.text("nearbyLayout").equals("CUSTOM")||o.text("nearbyAnchor").equals("CUSTOM");
        var panel=surface(s);
        if(manual){
            var first=positions.getFirst();
            if(safe(s,new Rect(first[0],first[1],w,h)))chosen=first;
        }
        if(chosen==null&&panel!=null){
            chosen=outside(s,panel,positions,w,h);
            if(chosen==null&&!vertical&&!collapsed&&count>1){
                int length=count*(size+gap)-gap+historyGap;
                chosen=outside(s,panel,List.of(),size,length);
                if(chosen!=null){vertical=true;w=size;h=length;}
            }
        }
        if(chosen==null)for(var p:positions)if(safe(s,new Rect(p[0],p[1],w,h))){chosen=p;break;}
        if(chosen==null&&!collapsed&&!vertical){for(int y=2;y<=(s.height<280?s.height-h-2:Math.min(64,s.height-h-2))&&chosen==null;y+=4)for(int x=2;x<=s.width-w-2;x+=Math.max(8,size+gap))if(safe(s,new Rect(x,y,w,h))){chosen=new int[]{x,y};break;}}if(chosen==null&&!collapsed){int vh=count*(size+gap)-gap+historyGap;for(int x:new int[]{2,s.width-size-2,left-size-4,left+iw+4})for(int y=2;y<=s.height-vh-2&&chosen==null;y+=4)if(safe(s,new Rect(x,y,size,vh))){chosen=new int[]{x,y};vertical=true;w=size;h=vh;}}if(chosen==null&&!collapsed){expanded=false;var old=values.getFirst();values.clear();add(values,s,new ItemStack(Items.COMPASS),NearbyStations.text("no_space"),null,1);w=h=size;for(int y=2;y<s.height-size-2&&chosen==null;y+=size+gap)for(int x=2;x<s.width-size-2;x+=size+gap)if(safe(s,new Rect(x,y,size,size))){chosen=new int[]{x,y};break;}}if(chosen==null)return;int historyOffset=0;for(int i=0;i<values.size();i++){var e=values.get(i);if(e.action()==3)historyOffset=historyGap;e.button().setPosition(chosen[0]+(vertical?0:i*(size+gap)+historyOffset),chosen[1]+(vertical?i*(size+gap)+historyOffset:0));Screens.getWidgets(s).add(e.button());}entries=List.copyOf(values);}
 private static void add(List<Entry> list,AbstractContainerScreen<?> s,ItemStack icon,Component label,NearbyStations.Target target,int action){int size=(int)NearbyStations.options().number("nearbyIconSize");var b=new NativeButton(s,size,icon,label,target,action);if(NearbyStations.options().flag("nearbyTooltips"))b.setTooltip(Tooltip.create(label.copy().append("\n").append(NearbyStations.text("server_authority"))));list.add(new Entry(b,icon,target,action));}
 private static void activate(AbstractContainerScreen<?> s,NearbyStations.Target t,int action){if(action==1){expanded=!expanded;lastTargets=null;}else if(action==2)NearbyStations.inventory();else if(action==3){HudInfoClient.instance().inventoryInfo().preview().browser().openKnown(s,null,false);}else if(action==5){page=(page+1)%Math.max(1,(NearbyStations.targets().size()+(int)NearbyStations.options().number("nearbyMax")-1)/(int)NearbyStations.options().number("nearbyMax"));lastTargets=null;}else if(t!=null)NearbyStations.request(t,s);}
 private static boolean foreign(AbstractContainerScreen<?> s,Entry e){var b=e.button();return !safe(s,new Rect(b.getX(),b.getY(),b.getWidth(),b.getHeight()));}
 private static boolean press(AbstractContainerScreen<?> s,MouseButtonEvent e){
     if(modal(s)||owner.get()!=s||mc().gui.screen()!=s)return true;
     if(held!=0){
         pressed=null;
         held|=1<<e.button();
         HudInfoClient.instance().inventoryInfo().capturePresentationRelease(e.button());
         return false;
     }
     for(var entry:entries){
         var b=entry.button();
         // isMouseOver excludes disabled controls. The visible dock still owns
         // this area: passing through a carried click sends an outside (-999) pickup.
         if(!b.visible || !s.children().contains(b) || e.x()<b.getX() || e.y()<b.getY()
                 || e.x()>=b.getX()+b.getWidth() || e.y()>=b.getY()+b.getHeight() || foreign(s,entry))continue;
         boolean primary=e.button()==LEFT;
         if(!primary && (e.button()!=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT
                 || s.getMenu().getCarried().isEmpty()))return true;
         held=1<<e.button();
         pressed=primary && b.active ? entry : null;
         if(pressed!=null)s.setFocused(b);
         HudInfoClient.instance().inventoryInfo().capturePresentationRelease(e.button());
         InventoryProtection.cancelGesture(s);
         return false;
     }
     return true;
 }
 // History owns the modal release. Never turn an interrupted press into an activation.
 public static void interruptForHistory(AbstractContainerScreen<?> host){
  if(owner.get()==host)pressed=null;
 }
 public static void retireHistoryRelease(Screen host,MouseButtonEvent e){
  if(owner.get()!=host||e.button()<0||e.button()>=Integer.SIZE)return;
  int bit=1<<e.button();
  if((held&bit)==0)return;
  held&=~bit;
  HudInfoClient.instance().inventoryInfo().allowPresentationRelease(e);
 }
 private static final int LEFT=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
 private static boolean soleCapture(AbstractContainerScreen<?> s,Entry entry){
     return held==(1<<LEFT) && entry!=null && entry==pressed && owner.get()==s &&
         mc().gui.screen()==s && mc().player!=null && mc().player.containerMenu==s.getMenu() &&
         s.children().contains(entry.button()) && owns(entry.button()) &&
         HudInfoClient.instance().inventoryInfo().solePanelRelease();
 }
 private static boolean release(AbstractContainerScreen<?> s,MouseButtonEvent e){
     if(modal(s))return true;
     if(held==0)return true;
     var p=pressed;
     boolean matching=e.button()==LEFT && soleCapture(s,p);
     held&=~(1<<e.button());
     pressed=null;
     HudInfoClient.instance().inventoryInfo().allowPresentationRelease(e);
     // Inspect real drag state before cancelGesture can erase it.
     boolean valid=matching && current(s,p.button()) && !NearbyStations.pending() &&
         visible(s,NearbyStations.options()) && p.button().isMouseOver(e.x(),e.y()) && !foreign(s,p);
     if(valid && (p.action()==0 || p.action()==2)){
         valid=NearbyStations.unsafe(s)==null;
         if(valid && p.target()!=null){
             var now=NearbyStations.resolve(p.target().pos());
             valid=now!=null && now.kind()==p.target().kind() && now.state()==p.target().state();
         }
     }
     InventoryProtection.cancelGesture(s);
     if(valid)activate(s,p.target(),p.action());
     return false;
 }
 private static void draw(AbstractContainerScreen<?> s,GuiGraphicsExtractor g,int x,int y){if(!NearbyStations.enabled()||modal(s))return;var o=NearbyStations.options();String why=NearbyStations.unsafe(s,soleCapture(s,pressed));if(why==null)why=NearbyStations.status();if(java.util.Set.of("carried","work_items","hands","gesture","unavailable","timeout","unrelated","moved").contains(why))for(var entry:entries){var b=entry.button();if(b.visible&&b.isHoveredOrFocused()&&(entry.target()!=null||entry.action()==2)){var r=new net.minecraft.client.gui.navigation.ScreenRectangle(b.getX(),b.getY(),b.getWidth(),b.getHeight());g.setTooltipForNextFrame(mc().font,mc().font.split(NearbyStations.text(why),Math.min(200,s.width-12)),java.util.Optional.empty(),tooltipPositioner(r),x,y,true,null);break;}}}
 private static Minecraft mc(){return Minecraft.getInstance();}
 public static dev.hudinfo.hud.HudGeometry.Size sampleSize(MenuOptions o){int n=o.text("nearbyLayout").equals("COLLAPSED")?1:5,size=(int)o.number("nearbyIconSize");return new dev.hudinfo.hud.HudGeometry.Size(o.text("nearbyLayout").equals("VERTICAL")?size+8:n*(size+o.number("nearbySpacing")),o.text("nearbyLayout").equals("VERTICAL")?n*(size+o.number("nearbySpacing")):size+22);}
 public static void sample(dev.hudinfo.theme.HudPainter painter,MenuOptions o,boolean demo){var g=painter.graphics();var icons=demo?List.of(new ItemStack(Items.CRAFTING_TABLE),new ItemStack(Items.FURNACE),new ItemStack(Items.ANVIL),new ItemStack(Items.CHEST),new ItemStack(Items.SHULKER_BOX)):NearbyStations.targets().stream().limit(5).map(t->new ItemStack(t.state().getBlock().asItem())).toList();if(icons.isEmpty()){painter.text(NearbyStations.text("unavailable"),0,0,false);return;}int size=(int)o.number("nearbyIconSize"),gap=(int)o.number("nearbySpacing");boolean v=o.text("nearbyLayout").equals("VERTICAL");for(int i=0;i<Math.min(icons.size(),o.text("nearbyLayout").equals("COLLAPSED")?1:5);i++){int x=v?0:i*(size+gap),y=v?i*(size+gap):0;dev.hudinfo.theme.NativeSurface.panel(g,x,y,size,size,dev.hudinfo.theme.ThemeStyle.argb(o.text("background"),o.number("panelOpacity")),dev.hudinfo.theme.ThemeStyle.argb(o.text("border"),o.number("panelOpacity")),dev.hudinfo.theme.ThemeStyle.argb(o.text("accent"),1),false);g.pose().pushMatrix();try{g.pose().translate(x+3,y+3).scale((size-6)/16f);g.item(icons.get(i),0,0);}finally{g.pose().popMatrix();}}if(!v)painter.text(NearbyStations.text("preview_hint"),0,size+4,false);}
 private NearbyPanel(){}
}
