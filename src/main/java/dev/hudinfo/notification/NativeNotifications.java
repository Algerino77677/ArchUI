package dev.hudinfo.notification;
import dev.hudinfo.HudInfoClient;import dev.hudinfo.menu.MenuOptions;import dev.hudinfo.mixin.ToastNativeAccess;import dev.hudinfo.theme.*;import dev.hudinfo.hud.HudGeometry.*;import java.util.*;import java.lang.ref.WeakReference;import net.minecraft.client.Minecraft;import net.minecraft.client.gui.*;import net.minecraft.client.gui.components.toasts.*;import net.minecraft.network.chat.Component;import net.minecraft.util.FormattedCharSequence;import net.minecraft.world.item.*;
/** Bounded presentation lease; native queue/update/sound/expiry/callbacks remain authoritative. */
public final class NativeNotifications {
 public record Snapshot(String kind,List<FormattedCharSequence> lines,ItemStack icon,TutorialToast.Icons tutorial){}
 public record Box(double x,double y,double width,double height){public boolean intersects(Box b){return x<b.x+b.width&&x+width>b.x&&y<b.y+b.height&&y+height>b.y;}boolean inside(int w,int h){return x>=4&&y>=4&&x+width<=w-4&&y+height<=h-28;}}
 private record Memo(long key,Snapshot value,WeakReference<Toast> source){}private static final Map<Toast,Memo> memos=new WeakHashMap<>();private static long captures;public static long captures(){return captures;}public static int cachedCount(){return memos.size();}
 private static final ThreadLocal<MenuOptions> PAINT=new ThreadLocal<>();private static MenuOptions options;private static WeakReference<Toast> sampled=new WeakReference<>(null);private static Snapshot actual;private static long sampleKey=Long.MIN_VALUE,planKey=Long.MIN_VALUE,draws,builds;private static Object connection;private static Box group;private static double stride;private static String reason="NATIVE";
 public static MenuOptions options(){return options;}public static Snapshot actual(){return actual;}public static long draws(){return draws;}public static long builds(){return builds;}public static String status(){return reason;}public static Box group(){return group;}
 private static ToastNativeAccess.Manager manager(){return (ToastNativeAccess.Manager)Minecraft.getInstance().gui.toastManager();}
 public static void tick(Minecraft mc){var app=HudInfoClient.instance();if(app==null)return;var cfg=app.hudPreview().effective(app.configs()).config();var m=cfg.modules.get("notifications");options=cfg.enabled&&m!=null&&m.enabled?app.themes().menu(cfg,"notifications"):null;if(connection!=mc.getConnection()){connection=mc.getConnection();actual=null;sampled.clear();memos.clear();sampleKey=Long.MIN_VALUE;planKey=Long.MIN_VALUE;}if(manager().hudinfo$visible().isEmpty()){wrapped=null;group=null;planKey=Long.MIN_VALUE;reason="NATIVE";actual=null;sampled.clear();memos.clear();}else if(actual!=null){var source=sampled.get();if(manager().hudinfo$visible().stream().noneMatch(raw->((ToastNativeAccess.Instance)raw).hudinfo$toast()==source))actual=null;}}
 /** Read-only geometry from the original visible toast instances; no queue/state/input changes. */
 private static int toolbarInset() {
    var screen = Minecraft.getInstance().gui.screen();
    int bottom = 0;
    if (screen instanceof dev.hudinfo.chat.ChatScreenAccess chat && chat.hudinfo$controls() != null) {
        bottom = chat.hudinfo$controls().toolbarBottom();
    } else if (screen instanceof net.minecraft.client.gui.screens.advancements.AdvancementsScreen) {
        var tree = dev.hudinfo.advancement.AdvancementPresentation.binding();
        if (tree != null) bottom = tree.toolbarBottom();
    }
    return bottom == 0 ? 0 : bottom + 4;
}
/** Move a complete supported stack as one. Leave unknown toasts and oversized stacks native. */
private static int nativeInset() {
    int dy = toolbarInset();
    if (dy == 0) return 0;
    int limit = Minecraft.getInstance().getWindow().getGuiScaledHeight() - 48;
    for (var raw : manager().hudinfo$visible()) {
        var i = (ToastNativeAccess.Instance)raw;
        if (i.hudinfo$finished()) continue;
        var toast = i.hudinfo$toast();
        if (!supported(toast) || toast.yPos(i.hudinfo$slot()) + toast.height() + dy > limit) return 0;
    }
    return dy;
}
/** Custom notifications flow around an already resolved menu. Feeding the last toast
 * position back into that menu's layout would move both it and its click targets every frame. */
public static List<Box> fixedMenuReservations(int width){
if(options!=null && options.custom()){
for(var raw:manager().hudinfo$visible()){
if(!supported(((ToastNativeAccess.Instance)raw).hudinfo$toast()))return nativeReservations(width);
}
return List.of();
}
return nativeReservations(width);
}
/** Fixed native toasts own their final footprint for the whole slide.
     * A custom stack resolves against the HUD later, never feed its position back. */
    public static List<Bounds> gameplayReservations(int width) {
        var visible = manager().hudinfo$visible();
        if (visible.isEmpty()) return List.of();
        boolean custom = options != null && options.custom();
        if (custom) {
            boolean allSupported = true;
            for (var raw : visible) {
                if (!supported(((ToastNativeAccess.Instance)raw).hudinfo$toast())) {
                    allSupported = false;
                    break;
                }
            }
            if (allSupported) return List.of();
        }
        var boxes = new ArrayList<Bounds>(visible.size());
        for (var raw : visible) {
            var instance = (ToastNativeAccess.Instance)raw;
            if (instance.hudinfo$finished()) continue;
            var toast = instance.hudinfo$toast();
            int w = toast.width(), h = toast.height();
            if (w <= 0 || h <= 0) continue;
            double x = toast.xPos(width, supported(toast) ? 1f : instance.hudinfo$portion());
            double y = toast.yPos(instance.hudinfo$slot());
            if (Double.isFinite(x) && Double.isFinite(y)) boxes.add(new Bounds(x,y,w,h,1));
        }
        return boxes;
    }
    /** Only the custom toast stack is ours. Keep the measured size of the
     * tooltip, and keep the pointer clear when choosing its opposite side. */
    public static org.joml.Vector2ic clearTooltip(GuiGraphicsExtractor g,int x,int y,int w,int h,
                                                 int mouseX,int mouseY,int inset) {
        if (options==null || !options.custom() || w<=0 || h<=0
                || !(Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)
                || manager().hudinfo$visible().isEmpty()) return null;
        int width=g.guiWidth(), height=g.guiHeight();
        int maxX=width-inset-w, maxY=height-inset-h;
        if (maxX<inset || maxY<inset || !layout(options,width,height,g)) return null;
        var reserved=new Box(group.x()-inset,group.y()-inset,group.width()+2*inset,group.height()+2*inset);
        if(!reserved.intersects(new Box(x,y,w,h)))return null;
        int midX=Math.clamp(mouseX-w/2,inset,maxX);
        int oldY=Math.clamp(y,inset,maxY);
        for(int i=0;i<4;i++){
            int px=i==0?mouseX-w-12:i==1?mouseX+12:midX;
            int py=i<2?oldY:i==2?mouseY-h-12:mouseY+12;
            if(px>=inset && px<=maxX && py>=inset && py<=maxY && !reserved.intersects(new Box(px,py,w,h)))
                return new org.joml.Vector2i(px,py);
        }
        return null;
    }
    public static List<Box> reservations(int width){
  var visible=manager().hudinfo$visible();if(visible.isEmpty())return List.of();
  if(options!=null&&options.custom()&&group!=null&&actual!=null)return List.of(group);
  return nativeReservations(width);
}
private static List<Box> nativeReservations(int width){
var visible=manager().hudinfo$visible();
if(visible.isEmpty())return List.of();
int dy=nativeInset();var boxes=new ArrayList<Box>();for(var raw:visible){var instance=(ToastNativeAccess.Instance)raw;if(instance.hudinfo$finished())continue;var toast=instance.hudinfo$toast();boxes.add(new Box(toast.xPos(width,instance.hudinfo$portion()),toast.yPos(instance.hudinfo$slot())+dy,toast.width(),toast.height()));}return List.copyOf(boxes);
 }
 public static int studioToastHeight(){double h=0;for(var raw:manager().hudinfo$visible()){var i=(ToastNativeAccess.Instance)raw;if(!supported(i.hudinfo$toast()))return 0;h=Math.max(h,i.hudinfo$slot()*32.+i.hudinfo$toast().height());}return (int)h;}
 public static int studioToastWidth(){
    int width=0;
    for (var raw:manager().hudinfo$visible()) {
        var item=(ToastNativeAccess.Instance)raw;
        if(!supported(item.hudinfo$toast()))return 0;
        width=Math.max(width,item.hudinfo$toast().width());
    }
    return width;
}
private static Box studioArea(){var mc=Minecraft.getInstance();if(!(mc.gui.screen() instanceof dev.hudinfo.ui.StudioScreen studio))return null;double w=0,h=0;for(var raw:manager().hudinfo$visible()){var i=(ToastNativeAccess.Instance)raw;if(!supported(i.hudinfo$toast()))return null;w=Math.max(w,i.hudinfo$toast().width());h=Math.max(h,i.hudinfo$slot()*32.+i.hudinfo$toast().height());}return w>0?studio.studioToastArea(w,h):null;}
 public static boolean supported(Toast t){var c=t.getClass();return c==RecipeToast.class||c==AdvancementToast.class||c==TutorialToast.class||c==SystemToast.class;}
 private static void observe(Toast toast){if(!supported(toast))return;long key=31L*System.identityHashCode(toast)+toast.width()*31L+toast.height()+HudInfoClient.instance().themes().resourceRevision()*997;if(toast instanceof RecipeToast){var a=(ToastNativeAccess.Recipe)toast;key=key*31+a.hudinfo$index();key=key*31+a.hudinfo$entries().size();}else if(toast instanceof SystemToast){var a=(ToastNativeAccess.SystemNotice)toast;key=key*31+System.identityHashCode(a.hudinfo$titles());key=key*31+System.identityHashCode(a.hudinfo$messages());}var cached=memos.get(toast);if(cached!=null&&cached.key==key){sampled=cached.source;actual=cached.value;return;}sampled=new WeakReference<>(toast);sampleKey=key;captures++;var lines=new ArrayList<FormattedCharSequence>();ItemStack icon=ItemStack.EMPTY;TutorialToast.Icons tutorial=null;String kind;
 if(toast instanceof RecipeToast){kind="recipe";var a=(ToastNativeAccess.Recipe)toast;if(!a.hudinfo$entries().isEmpty())icon=((ToastNativeAccess.Entry)a.hudinfo$entries().get(Math.floorMod(a.hudinfo$index(),a.hudinfo$entries().size()))).hudinfo$item().copy();lines.add(Component.translatable("recipe.toast.title").getVisualOrderText());lines.add(Component.translatable("recipe.toast.description").getVisualOrderText());}
 else if(toast instanceof AdvancementToast){kind="advancement";var a=(ToastNativeAccess.Advancement)toast;var display=a.hudinfo$advancement().value().display();if(display.isPresent()){lines.add(display.get().type().getDisplayName().getVisualOrderText());lines.add(display.get().title().getVisualOrderText());}icon=a.hudinfo$item().copy();}
 else if(toast instanceof TutorialToast){kind="tutorial";var a=(ToastNativeAccess.Tutorial)toast;lines.addAll(a.hudinfo$lines().subList(0,Math.min(8,a.hudinfo$lines().size())));tutorial=a.hudinfo$icon();}
 else {kind="system";var a=(ToastNativeAccess.SystemNotice)toast;lines.addAll(a.hudinfo$titles().subList(0,Math.min(4,a.hudinfo$titles().size())));lines.addAll(a.hudinfo$messages().subList(0,Math.min(4,a.hudinfo$messages().size())));}actual=new Snapshot(kind,List.copyOf(lines),icon,tutorial);if(memos.size()>=8)memos.remove(memos.keySet().iterator().next());memos.put(toast,new Memo(key,actual,sampled));}
 private static double outerWidth(Toast t,MenuOptions o){return o.number("toastWidth")==0?t.width()+o.number("padding")*2:o.number("toastWidth");}private static double outerHeight(Toast t,MenuOptions o){return o.number("toastHeight")==0?t.height()+o.number("padding")*2:o.number("toastHeight");}
 private static Box foregroundBounds() {
    var screen = Minecraft.getInstance().gui.screen();
    if (screen instanceof dev.hudinfo.chat.ChatScreenAccess) {
        var chat = dev.hudinfo.chat.ChatPresentation.reservedBounds();
        if (chat != null) return new Box(chat.x(),chat.y(),chat.width(),chat.height());
    } else if (screen instanceof net.minecraft.client.gui.screens.advancements.AdvancementsScreen) {
        var binding = dev.hudinfo.advancement.AdvancementPresentation.binding();
        if (binding != null && binding.toolbarBottom() > 0) {
            var tree = binding.plan();
            return new Box(tree.x(),tree.y(),252 * tree.sx(),140 * tree.sy());
        }
    }
    return null;
}
private static WeakReference<GuiGraphicsExtractor> frame = new WeakReference<>(null);
private static InventoryToastSpace space;
private static InventoryToastSpace.Column wrapped;
private static double groupFactor=1;
private static boolean stationary;
private static int gameplayStamp;
private static long shownStack = Long.MIN_VALUE;
private static double minimumFactor(MenuOptions o, List<?> list, double scale, boolean playing) {
    double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
    if (guiScale < 2) return 1;
    double min = Math.min(1, Math.max(.75, .75 / scale));
    if (guiScale < 3 && !playing) return min;
    double content = o.number("textScale"), padding = 2 * o.number("padding");
    for (var raw : list) {
        var t = ((ToastNativeAccess.Instance) raw).hudinfo$toast();
        content = Math.min(content, Math.min((outerWidth(t, o) - padding) / t.width(),
            (outerHeight(t, o) - padding) / t.height()));
    }
    double pixels = guiScale < 3 ? 1.0 : 1.3;
    if (content > 0) min = Math.min(min, Math.max(.35, pixels / (guiScale * scale * content)));
    return min;
}
private static boolean layout(MenuOptions o,int width,int height,GuiGraphicsExtractor graphics) {
    var client = Minecraft.getInstance();
    var play = client.gui.screen()==null && client.player!=null && !client.gui.hud.isHidden()
        ? HudInfoClient.instance().hud().lastPlan() : null;
    if (frame.get()!=graphics) {
        // A player can turn away and back without rebuilding a single measurement.
        gameplayStamp = play == null ? 0 : 31 * (31 * play.visible().hashCode()
            + play.positions().hashCode()) + play.nativeRegions().hashCode();
        frame=new WeakReference<>(graphics);
        space=InventoryToastSpace.read(Minecraft.getInstance().gui.screen());
    }
    int top=Math.max(4,toolbarInset());
    var foreground=foregroundBounds();
    long key=Objects.hash(o,width,height,top,foreground,space,play!=null,client.getWindow().getGuiScale());double maxW=0,maxH=0;var list=manager().hudinfo$visible();double scale=o.placement.scale;stride=((o.number("toastHeight")==0?32+o.number("padding")*2:o.number("toastHeight"))+o.number("gap"))*scale;
 for(var raw:list){var i=(ToastNativeAccess.Instance)raw;var t=i.hudinfo$toast();key=31*key+System.identityHashCode(t);key=31*key+t.width();key=31*key+t.height();key=31*key+i.hudinfo$slot();if(!supported(t)){reason="FOREIGN_OWNER";group=null;planKey=Long.MIN_VALUE;return false;}maxW=Math.max(maxW,outerWidth(t,o)*scale);maxH=Math.max(maxH,i.hudinfo$slot()*stride+outerHeight(t,o)*scale);}
    long requestedPlan = 31 * (31 * key + gameplayStamp) + HudInfoClient.instance().hud().geometryBuilds();
    if (space != null) requestedPlan = 31 * requestedPlan + HudInfoClient.instance().themes().resourceRevision();
    if (requestedPlan == planKey) return group != null;
    wrapped = null;
    planKey = requestedPlan;
    // Retain a still-clear position for the lifetime of the same stack. A look
    // away from a target must not stretch and shrink every line of a notice.
    if (play != null && stationary && group != null && key == shownStack
            && !hudCollision(new Box(group.x()-2, group.y()-2, group.width()+4, group.height()+4))) {
        reason = "RELOCATED";
        return true;
    }
    shownStack = key;
    builds++;
    group=null;groupFactor=1;stationary=space!=null;if(maxW<40||maxH<8||!Double.isFinite(scale)||scale<.25||scale>4){reason="UNSAFE_GEOMETRY";return false;}
 var l=o.placement;double x=l.anchor.x*(width-maxW)+l.x*width,y=l.anchor.y*(height-maxH)+l.y*height;if(space!=null){
        var preferred=new Box(x,y,maxW,maxH);
        group=space.place(preferred,width,height,top,minimumFactor(o,list,scale,false));
        if (group==null) {
            wrapped = space.wrap(list,width,height,top,client.getWindow().getGuiScale(),client.font,o);
            if (wrapped==null) { reason="NO_SPACE"; return false; }
            group=wrapped.bounds();
            reason="WRAPPED";
            return true;
        }
        groupFactor=group.width()/maxW;
        reason=group==preferred?"CUSTOM":"RELOCATED";
        return true;
    }
    Box[] candidates={new Box(x,y,maxW,maxH),new Box(width-maxW-4,top,maxW,maxH),new Box(4,top,maxW,maxH),new Box((width-maxW)/2,top,maxW,maxH),new Box(width-maxW-4,height-maxH-32,maxW,maxH),new Box(4,height-maxH-32,maxW,maxH)};for(var box:candidates)if(box.y>=top&&box.inside(width,height)&&(foreground==null?!hudCollision(box):!box.intersects(foreground)&&box.y+box.height<=height-48)){group=box;reason=box==candidates[0]?"CUSTOM":"RELOCATED";return true;}
    if (play != null) {
        var bounds = InventoryToastSpace.gameplay(play);
        group = bounds.place(candidates[0],width,height,top,minimumFactor(o,list,scale,true));
        if (group != null) {
            // A left-side gap must not send the animation across the targeting reticle.
            stationary = true;
            groupFactor = group.width()/maxW;
            reason = "RELOCATED";
            return true;
        }
    }
    reason="NO_SPACE";return false;
}
 public static boolean hudCollision(Box box){var app=HudInfoClient.instance();var mc=Minecraft.getInstance();if(app==null||app.hud()==null||mc.player==null||mc.gui.hud.isHidden())return false;var plan=app.hud().lastPlan();for(String id:plan.visible()){var b=plan.bounds(id);if(b!=null&&box.intersects(new Box(b.x(),b.y(),b.width(),b.height())))return true;}for(var b:plan.nativeRegions())if(box.intersects(new Box(b.x(),b.y(),b.width(),b.height())))return true;return false;}
 public static void render(ToastNativeAccess.Instance instance,Toast toast,GuiGraphicsExtractor g,Font font,long time,int width){observe(toast);var editorArea=studioArea();if(editorArea!=null){g.pose().pushMatrix();try{// ToastManager draws after Studio has restored the Minecraft projection.
        float unit=(float)dev.hudinfo.ui.StudioCoordinates.ratio();
        g.pose().translate((float)(editorArea.x*unit-toast.xPos(width,instance.hudinfo$portion())),
            (float)((editorArea.y+instance.hudinfo$slot()*32.)*unit-toast.yPos(instance.hudinfo$slot()))).scale(unit);
        toast.extractRenderState(g,font,time);
        reason="STUDIO_SAFE";}finally{g.pose().popMatrix();}return;}var o=options;if(o==null||!o.custom()||!supported(toast)||!layout(o,width,g.guiHeight(),g)){
    int dy=nativeInset();
    if(dy==0){toast.extractRenderState(g,font,time);return;}
    g.pose().pushMatrix();
    try {
        g.pose().translate(0,dy);
        toast.extractRenderState(g,font,time);
        reason="TOOLBAR_SAFE";
    } finally { g.pose().popMatrix(); }
    return;
}
    if (wrapped != null) {
        wrapped.draw(instance,toast,g,font,width,o);
        draws++;
        return;
    }
    var box=group;double scale=o.placement.scale*groupFactor,w=outerWidth(toast,o)*scale,h=outerHeight(toast,o)*scale;double x=box.x+switch(o.text("alignment")){case "END"->box.width-w;case "CENTER"->(box.width-w)/2;default->0;};double y=box.y+instance.hudinfo$slot()*stride*groupFactor;float phase=stationary||o.flag("reducedMotion")?1:instance.hudinfo$portion();double drawX=x+(1-phase)*(width-x);g.pose().pushMatrix();MenuOptions previous=PAINT.get();try{g.pose().translate((float)(drawX-toast.xPos(width,instance.hudinfo$portion())),(float)(y-toast.yPos(instance.hudinfo$slot())));g.pose().scale((float)scale);panel(g,o,(int)Math.round(w/scale),(int)Math.round(h/scale));double pad=o.number("padding"),content=Math.min(o.number("textScale"),Math.min((w/scale-2*pad)/toast.width(),(h/scale-2*pad)/toast.height()));if(content<=0){toast.extractRenderState(g,font,time);return;}g.pose().translate((float)(pad+(w/scale-2*pad-toast.width()*content)/2),(float)(pad+(h/scale-2*pad-toast.height()*content)/2)).scale((float)content);PAINT.set(o);toast.extractRenderState(g,font,time);draws++;}finally{if(previous==null)PAINT.remove();else PAINT.set(previous);g.pose().popMatrix();}}
 private static MenuOptions paletteA,paletteB;private static Map<net.minecraft.network.chat.Style,net.minecraft.network.chat.Style> stylesA=new HashMap<>(),stylesB=new HashMap<>();
 public static FormattedCharSequence styled(FormattedCharSequence text){var o=PAINT.get();return o==null?text:previewLine(o,text);}
 public static FormattedCharSequence previewLine(MenuOptions o,FormattedCharSequence text){Map<net.minecraft.network.chat.Style,net.minecraft.network.chat.Style> cache;if(paletteA==o)cache=stylesA;else if(paletteB==o)cache=stylesB;else{paletteB=paletteA;stylesB=stylesA;paletteA=o;stylesA=new HashMap<>();cache=stylesA;}int color=Integer.parseInt(o.text("text"),16);return sink->text.accept((i,original,cp)->{var display=cache.get(original);if(display==null){display=original.withColor(color).withShadowColor(o.flag("textShadow")?0xFF000000:net.minecraft.network.chat.Style.NO_SHADOW);if(cache.size()>=128)cache.clear();cache.put(original,display);}return sink.accept(i,display,cp);});}
 public static boolean shadow(boolean original){var o=PAINT.get();return o==null?original:o.flag("textShadow");}
 public static boolean painting(){return PAINT.get()!=null;}public static int textColor(int original){var o=PAINT.get();return o==null?original:ThemeStyle.argb(o.text("text"),o.opacity);}
 public static void panel(GuiGraphicsExtractor g,MenuOptions o,int w,int h){int bg=ThemeStyle.argb(o.text("background"),o.opacity*o.number("panelOpacity"));if(o.flag("gradientBackground")&&!o.text("menuStyle").equals("MINIMAL"))g.fillGradient(0,0,w,h,bg,ThemeStyle.argb(o.text("gradient"),o.opacity*o.number("panelOpacity")));else g.fill(0,0,w,h,bg);int n=(int)o.number("borderWidth");for(int a=0;a<n;a++)g.outline(a,a,w-a*2,h-a*2,ThemeStyle.argb(o.text("border"),o.opacity));if(o.text("menuStyle").equals("MODERN")||o.text("menuStyle").equals("RPG"))g.fill(0,0,3,h,ThemeStyle.argb(o.text("accent"),o.opacity));}
 public static Size sampleSize(MenuOptions o){return new Size(o.number("toastWidth")==0?200:o.number("toastWidth"),o.number("toastHeight")==0?116:Math.max(40,o.number("toastHeight"))*3);}
 public static void sample(HudPainter painter,MenuOptions o,boolean demo){var size=sampleSize(o);var g=painter.graphics();painter.text(Component.translatable(demo?"hudinfo.notice.demo":"hudinfo.notice.actual"),0,-12,false);if(!demo){var data=actual;if(data==null){painter.text(Component.translatable("hudinfo.menu.actual_unavailable"),4,4,false);return;}panel(g,o,(int)size.width(),(int)Math.min(100,size.height()));if(!data.icon.isEmpty())painter.item(data.icon,5,7);if(data.tutorial!=null)data.tutorial.extractRenderState(g,5,7);int y=6;for(var line:data.lines){g.text(Minecraft.getInstance().font,previewLine(o,line),28,y,ThemeStyle.argb(o.text("text"),o.opacity),o.flag("textShadow"));y+=11;if(y>size.height()-10)break;}return;}String[] kinds={"recipe","advancement","durability"};Item[] icons={Items.CRAFTING_TABLE,Items.DIAMOND,Items.IRON_PICKAXE};for(int i=0;i<3;i++){g.pose().pushMatrix();try{g.pose().translate(0,i*38);panel(g,o,(int)size.width(),34);painter.item(new ItemStack(icons[i]),5,7);g.text(Minecraft.getInstance().font,Component.translatable("hudinfo.notice.demo."+kinds[i]),28,7,ThemeStyle.argb(o.text("text"),o.opacity),o.flag("textShadow"));g.text(Minecraft.getInstance().font,Component.translatable("hudinfo.notice.demo_only"),28,19,ThemeStyle.argb(o.text("accent"),o.opacity),false);}finally{g.pose().popMatrix();}}}
 public static boolean toastFor(String policy,boolean hudVisible){return !policy.equals("HUD_ONLY")&&(!policy.equals("HUD_FIRST")||!hudVisible);}
 private NativeNotifications(){}
}
