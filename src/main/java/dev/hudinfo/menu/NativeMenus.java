package dev.hudinfo.menu;
import dev.hudinfo.*;import dev.hudinfo.config.*;import dev.hudinfo.mixin.MenuButtonAccess;import dev.hudinfo.hud.HudGeometry.*;import dev.hudinfo.theme.*;import java.lang.ref.WeakReference;import java.util.*;import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.components.*;import net.minecraft.client.gui.screens.*;import net.minecraft.network.chat.*;import net.minecraft.network.chat.contents.TranslatableContents;
/** Native callback/objects remain authoritative. No action dispatch, fake level or item/network operations. */
public final class NativeMenus {
 private static final Map<String,WeakReference<Binding>> recent=new HashMap<>();public static String status(String id){var ref=recent.get(id);var b=ref==null?null:ref.get();return b==null?"VANILLA":b.reason();}
 private static final Map<AbstractWidget,String> roleNames=new WeakHashMap<>();public static <T extends AbstractWidget>T named(T widget,String role){roleNames.put(widget,role);return widget;}
 private static final Map<String,MenuModel> latest=new HashMap<>();private static WeakReference<net.minecraft.client.multiplayer.ClientLevel> pauseWorld=new WeakReference<>(null);
 public static String id(Screen s){return s!=null&&s.getClass()==DeathScreen.class?"death_screen":s!=null&&s.getClass()==TitleScreen.class?"main_menu":s!=null&&s.getClass()==PauseScreen.class&&((PauseScreen)s).showsPauseMenu()?"pause_menu":null;}
 public static MenuModel actual(String id){if(id.equals("pause_menu")&&(Minecraft.getInstance().level==null||pauseWorld.get()!=Minecraft.getInstance().level))return null;if(id.equals("death_screen")&&!(Minecraft.getInstance().gui.screen() instanceof DeathScreen))return null;return latest.get(id);}
 public static boolean knownRole(String id,String role){var ref=recent.get(id);var b=ref==null?null:ref.get();return b!=null&&b.screen.get()!=null&&b.owned.stream().anyMatch(o->o.primary&&o.role.equals(role));}
 public static Binding binding(Screen s){return s instanceof MenuScreenAccess a?a.hudinfo$menuBinding():null;}
 public static Binding attach(Screen s){String id=id(s);var value=id==null?null:new Binding(s,id);if(s instanceof MenuScreenAccess a)a.hudinfo$menuBinding(value);if(value!=null){recent.put(id,new WeakReference<>(value));value.refresh();}return value;}
 public static void refresh(){var b=binding(Minecraft.getInstance().gui.screen());if(b!=null)b.refresh();}
 private static boolean modMenu(AbstractWidget w){return w.getClass().getName().equals("com.terraformersmc.modmenu.gui.widget.SmallModMenuButtonWidget")&&net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("modmenu").map(m->Set.of("21.0.0","21.0.1").contains(m.getMetadata().getVersion().getFriendlyString())).orElse(false);}
 private record Rect(int x,int y,int w,int h){boolean matches(AbstractWidget b){return x==b.getX()&&y==b.getY()&&w==b.getWidth()&&h==b.getHeight();}void set(AbstractWidget b){b.setPosition(x,y);b.setWidth(w);b.setHeight(h);}boolean inside(int w,int h){return x>=2&&y>=2&&this.w>=12&&this.h>=12&&x+this.w<=w-2&&y+this.h<=h-2;}boolean intersects(Rect b){return x<b.x+b.w&&x+w>b.x&&y<b.y+b.h&&y+h>b.y;}}
 // Keep only detached rectangles. A previous screen at a different GUI size is not a layout template.
private static final Map<String,Obstacles> reserved=new HashMap<>();
static record Obstacles(int width,int height,List<Rect> rectangles) {}
static Obstacles reservations(String id,int width,int height) {
    var snapshot=reserved.get(id);
    return snapshot!=null&&snapshot.width==width&&snapshot.height==height&&actual(id)!=null?snapshot:null;
}
static MenuPlacement.Position position(String id,int width,int height,Bounds box,MenuOptions options,MenuModel.Plan plan,Obstacles snapshot) {
    double w=box.width(),h=box.height(),scale=box.scale();
    boolean main=id.equals("main_menu");
    var base=main?MenuPlacement.main(width,height,w,h,box.x(),box.y(),options.number("titleScale"),options.number("titleOffset"))
                 :MenuPlacement.resolve(width,height,w,h,box.x(),box.y(),0);
    if(!base.fits()||snapshot==null||snapshot.rectangles.isEmpty()||plan==null)return base;
    double x=base.x(),y=base.y();
    for(var candidate:new double[][]{{x,y},{x,y-30},{x,y+30},{4,y},{width-w-4,y},{x,4},{x,height-h-18}}){
        var pos=main?MenuPlacement.main(width,height,w,h,candidate[0],candidate[1],options.number("titleScale"),options.number("titleOffset"))
                    :MenuPlacement.resolve(width,height,w,h,candidate[0],candidate[1],0);
        if(!pos.fits())continue;
        boolean clear=true;
        for(var button:plan.boxes()){
            var r=new Rect((int)Math.round(pos.x()+button.x()*scale),(int)Math.round(pos.y()+button.y()*scale),
                           (int)Math.round(button.width()*scale),(int)Math.round(button.height()*scale));
            for(var area:snapshot.rectangles)if(r.intersects(area)){clear=false;break;}
            if(!clear)break;
        }
        if(clear)return pos;
    }
    // Binding validates again against the live screen, falling back to native controls if none fits.
    return base;
}
private record Owned(AbstractWidget widget,String role,Rect original,boolean primary){}
 public static final class Binding {
  private final WeakReference<Screen> screen;public final String id;private final List<Owned> owned=new ArrayList<>();private final Set<AbstractWidget> external=Collections.newSetFromMap(new IdentityHashMap<>());private final Set<Object> identities=Collections.newSetFromMap(new IdentityHashMap<>());private final Map<AbstractWidget,Rect> applied=new IdentityHashMap<>();private final Map<AbstractWidget,boolean[]> visibilityFlags=new IdentityHashMap<>();private final Map<AbstractWidget,Rect> visibilityRects=new IdentityHashMap<>();private final MenuModel model;private MenuOptions options;private int width,height;private boolean active,foreignMutation;private String reason="VANILLA";private boolean essentialGeometry;private Bounds panel;private long layouts;private int activeMask=-1;private Button studioButton;private String entryStatus="HIDDEN";private MenuOptions entryOptions;private Rect entryRect;private int entryWidth,entryHeight;
  Binding(Screen s,String id){screen=new WeakReference<>(s);this.id=id;var items=new ArrayList<MenuModel.Item>();String owner=s.getClass().getName()+"$$Lambda";var roles=new HashSet<String>();for(var child:s.children()){identities.add(child);if(child instanceof AbstractWidget other&&!((MenuScreenAccess)s).hudinfo$nativeMenuWidgets().contains(child)){external.add(other);continue;}if(!((MenuScreenAccess)s).hudinfo$nativeMenuWidgets().contains(child))continue;if(child instanceof StringWidget title&&s.getClass()==PauseScreen.class&&title.getMessage()==s.getTitle()){var r=new Rect(title.getX(),title.getY(),title.getWidth(),title.getHeight());owned.add(new Owned(title,"@title",r,false));continue;}if(!(child instanceof Button button)||!(button instanceof MenuButtonAccess access)||!access.hudinfo$nativePress().getClass().getName().startsWith("net.minecraft.")&&!access.hudinfo$nativePress().getClass().getName().startsWith("com.mojang.realmsclient."))continue;boolean primary=button.getClass()!=PlainTextButton.class;String role=roleNames.containsKey(button)?roleNames.get(button):button.getMessage().getContents() instanceof TranslatableContents t?t.getKey():primary?null:"copyright";if(role==null||!roles.add(role))continue;var rect=new Rect(button.getX(),button.getY(),button.getWidth(),button.getHeight());owned.add(new Owned(button,role,rect,primary));items.add(new MenuModel.Item(role,button.getMessage().copy(),rect.x,rect.y,rect.w,rect.h,button.isActive(),primary));}model=new MenuModel(items);if(!items.isEmpty()){latest.put(id,model);if(id.equals("pause_menu"))pauseWorld=new WeakReference<>(Minecraft.getInstance().level);}}
  public AbstractWidget widget(String role){return owned.stream().filter(o->o.role.equals(role)).map(Owned::widget).findFirst().orElse(null);}
  public MenuModel model(){return model;}public boolean active(){return active;}public String reason(){return reason;}public long layouts(){return layouts;}public Bounds panel(){return panel;}
  public Button studioButton(){return studioButton;}public String entryStatus(){return entryStatus;}public boolean replacesBackground(){return active&&(id.equals("main_menu")||id.equals("pause_menu"))&&MenuResources.replaces(options);}
  public List<AbstractWidget> widgets(){return owned.stream().map(Owned::widget).toList();}
  private int observedChildren=-1;
private Obstacles observe(Screen s) {
    var areas=new ArrayList<Rect>();
    for(var area:MenuOwners.foreignAreas(s))areas.add(new Rect(area.x(),area.y(),area.width(),area.height()));
    for(var c:s.children())if(c instanceof AbstractWidget w&&w!=studioButton&&w.visible&&
            !((MenuScreenAccess)s).hudinfo$nativeMenuWidgets().contains(c))areas.add(new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight()));
    var snapshot=new Obstacles(s.width,s.height,List.copyOf(areas));
    observedChildren=s.children().size();
    reserved.put(id,snapshot);
    return snapshot;
}
private boolean contract(Screen s){if(foreignMutation||!Objects.equals(id,id(s)))return false;for(var child:s.children())if(child instanceof AbstractWidget w&&!identities.contains(w)&&!((MenuScreenAccess)s).hudinfo$nativeMenuWidgets().contains(child)){identities.add(w);external.add(w);}if(s.children().size()!=identities.size()||s.children().stream().anyMatch(c->!identities.contains(c)))return false;for(var child:s.children())if(child instanceof AbstractWidget w&&w!=studioButton&&!external.contains(w)&&owned.stream().noneMatch(o->o.widget==w))return false;for(var o:owned){var expected=applied.getOrDefault(o.widget,o.original);if(!expected.matches(o.widget)){foreignMutation=true;return false;}}return owned.stream().filter(Owned::primary).count()>=(id.equals("death_screen")?2:4);}
  public void restore(){for(var o:owned){var expected=applied.get(o.widget);if(expected!=null&&expected.matches(o.widget))o.original.set(o.widget);}applied.clear();active=false;panel=null;}
  public void refresh(){restoreVisibility();try{refreshPresentation();}finally{applyVisibility();}}
  private void restoreVisibility(){for(var e:visibilityFlags.entrySet()){var w=e.getKey();var f=e.getValue();if(w.visible==f[2])w.visible=f[0];if(w.active==f[3])w.active=f[1];}visibilityFlags.clear();for(var e:visibilityRects.entrySet())e.getValue().set(e.getKey());visibilityRects.clear();}
  private void applyVisibility(){var s=screen.get();var app=HudInfoClient.instance();if(s==null||app==null||!MenuVisibility.supports(id)||dev.hudinfo.vanilla.PresentationVisibility.recovery())return;var cfg=app.hudPreview().effective(app.configs()).config();if(!cfg.enabled)return;
   for(var o:owned){if(!MenuVisibility.supportsRole(id,o.role))continue;var mode=MenuVisibility.state(cfg,id,o.role);if(mode==MenuVisibility.State.SHOW)continue;boolean v=o.widget.visible,a=o.widget.active;boolean nextVisible=v&&mode!=MenuVisibility.State.HIDE;o.widget.visible=nextVisible;o.widget.active=false;visibilityFlags.put(o.widget,new boolean[]{v,a,nextVisible,false});if(s.getFocused()==o.widget){o.widget.setFocused(false);s.setFocused(null);}}
   // Compact only whole empty native rows. Never relocate unknown or foreign widgets.
   if(active&&options!=null&&options.text("menuStyle").equals("MODERN")&&options.text("arrangement").equals("TWO_COLUMN"))return;if(essentialGeometry||reason.equals("EXTERNAL_OWNER")||reason.equals("FANCYMENU_OWNER")||foreignMutation||!contract(s))return;var primary=owned.stream().filter(Owned::primary).toList();var ys=primary.stream().map(o->o.widget.getY()).distinct().sorted().toList();int offset=0;
   var proposals=new IdentityHashMap<AbstractWidget,Rect>();for(int i=0;i<ys.size();i++){int y=ys.get(i);var row=primary.stream().filter(o->o.widget.getY()==y).toList();boolean empty=row.stream().noneMatch(o->o.widget.visible);if(empty){if(i+1<ys.size())offset+=ys.get(i+1)-y;continue;}if(offset>0)for(var o:row)if(o.widget.visible){var w=o.widget;proposals.put(w,new Rect(w.getX(),w.getY()-offset,w.getWidth(),w.getHeight()));}}
   for(var r:proposals.values())if(s.children().stream().anyMatch(c->c instanceof AbstractWidget w&&w.visible&&owned.stream().noneMatch(o->o.widget==w)&&w!=studioButton&&r.intersects(new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight()))))return;
   for(var e:proposals.entrySet()){var w=e.getKey();visibilityRects.put(w,new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight()));e.getValue().set(w);}
  }
  private void refreshPresentation(){var s=screen.get();var app=HudInfoClient.instance();if(s==null||app==null)return;if((id.equals("main_menu")||id.equals("pause_menu"))&&observedChildren!=s.children().size())observe(s);int mask=0,index=0;for(var o:owned)if(o.primary){if(o.widget.isActive())mask|=1<<index;index++;}if(mask!=activeMask){activeMask=mask;latest.put(id,new MenuModel(model.items().stream().map(item->{var widget=widget(item.role());return new MenuModel.Item(item.role(),item.label(),item.x(),item.y(),item.width(),item.height(),widget!=null&&widget.isActive(),item.primary());}).toList()));}
   var cfg=app.hudPreview().effective(app.configs()).config();var m=cfg.modules.get(id);var next=app.themes().menu(cfg,id);optional(s,next,!id.equals("death_screen")&&next.flag("studioButton"));if(!cfg.enabled||m==null||!m.enabled||m.layout.opacity<=0||!next.presentation()){restore();options=next;reason="VANILLA";return;}boolean mainPause=id.equals("main_menu")||id.equals("pause_menu");boolean essentialNow=mainPause&&MenuOwners.essential();String owner=next.text("layoutOwner");if(mainPause&&(owner.equals("EXTERNAL")||owner.equals("AUTO")&&MenuOwners.fancy(s))){restore();essentialGeometry=essentialNow;options=next;reason=owner.equals("EXTERNAL")?"EXTERNAL_OWNER":"FANCYMENU_OWNER";return;}if(!contract(s)){restore();options=next;reason="FOREIGN_OWNER";return;}if(active&&essentialGeometry==essentialNow&&options==next&&width==s.width&&height==s.height){boolean collision=MenuOwners.foreignAreas(s).stream().anyMatch(f->applied.values().stream().anyMatch(r->f.x()<r.x+r.w&&f.x()+f.width()>r.x&&f.y()<r.y+r.h&&f.y()+f.height()>r.y))||applied.values().stream().anyMatch(r->external.stream().anyMatch(w->w.visible&&r.intersects(new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight()))));if(!collision)return;}restore();essentialGeometry=essentialNow;options=next;width=s.width;height=s.height;layouts++;
   if(!next.custom()||essentialGeometry){for(var o:owned)if(o.primary)applied.put(o.widget,o.original);var primary=owned.stream().filter(Owned::primary).toList();if(!primary.isEmpty()){int x=primary.stream().mapToInt(a->a.original.x).min().orElse(0),y=primary.stream().mapToInt(a->a.original.y).min().orElse(0),right=primary.stream().mapToInt(a->a.original.x+a.original.w).max().orElse(x),bottom=primary.stream().mapToInt(a->a.original.y+a.original.h).max().orElse(y);panel=new Bounds(x,y,right-x,bottom-y,1);}active=true;reason=essentialGeometry?"ESSENTIAL_GEOMETRY":"CUSTOM";return;}
   var p=model.plan(next,m.settings);var l=m.layout;double scale=l.scale;double w=p.size().width()*scale,h=p.size().height()*scale;double x=l.anchor.x*(s.width-w)+l.x*s.width,y=l.anchor.y*(s.height-h)+l.y*s.height;var placement=position(id,s.width,s.height,new Bounds(x,y,w,h,scale),next,p,mainPause?observe(s):null);
if(!placement.fits()){reason="COMPOSITION_TOO_LARGE";return;}x=placement.x();y=placement.y();
var proposed=new IdentityHashMap<AbstractWidget,Rect>();var boxes=new ArrayList<Rect>();for(var box:p.boxes()){var o=owned.stream().filter(a->a.role.equals(box.role())).findFirst().orElseThrow();var r=new Rect((int)Math.round(x+box.x()*scale),(int)Math.round(y+box.y()*scale),(int)Math.round(box.width()*scale),(int)Math.round(box.height()*scale));if(!r.inside(s.width,s.height)||boxes.stream().anyMatch(r::intersects)){reason="UNSAFE_GEOMETRY";return;}boxes.add(r);proposed.put(o.widget,r);}
   if(id.equals("main_menu")){double ts=next.number("titleScale");var title=new Rect((int)((s.width-310*ts)/2),(int)(30+next.number("titleOffset")),(int)(310*ts),(int)(74*ts));if(boxes.stream().anyMatch(title::intersects)){reason="UNSAFE_TITLE";return;}}
   for(var o:owned)if(o.role.equals("@title")){double ts=next.number("titleScale");var r=new Rect((int)Math.round((s.width-o.original.w*ts)/2),(int)Math.round(o.original.y+next.number("titleOffset")),(int)Math.round(o.original.w*ts),(int)Math.round(o.original.h*ts));if(r.x<0||r.y<0||r.x+r.w>s.width||r.y+r.h>s.height||boxes.stream().anyMatch(r::intersects)){reason="UNSAFE_TITLE";return;}proposed.put(o.widget,new Rect(o.original.x,(int)Math.round(o.original.y+next.number("titleOffset")),o.original.w,o.original.h));}
   for(var o:owned)if(!o.primary&&!o.role.equals("@title")&&boxes.stream().anyMatch(r->r.intersects(o.original))){reason="NATIVE_AUXILIARY";return;}if(id.equals("death_screen")&&!DeathPresentation.safe((DeathScreen)s,next,new Bounds(x,y,w,h,scale))){reason="UNSAFE_GEOMETRY";return;}if(MenuOwners.foreignUnknown(s)||MenuOwners.foreignAreas(s).stream().anyMatch(f->boxes.stream().anyMatch(r->f.x()<r.x+r.w&&f.x()+f.width()>r.x&&f.y()<r.y+r.h&&f.y()+f.height()>r.y))){reason="FOREIGN_WIDGET_OVERLAP";return;}for(var foreign:external)if(foreign.visible&&boxes.stream().anyMatch(r->r.intersects(new Rect(foreign.getX(),foreign.getY(),foreign.getWidth(),foreign.getHeight())))){reason="FOREIGN_WIDGET_OVERLAP";return;}placeEntry(s,next,boxes);for(var e:proposed.entrySet())e.getValue().set(e.getKey());applied.putAll(proposed);panel=new Bounds(x,y,w,h,scale);active=true;reason="CUSTOM";
  }
  private Component studioKey;
  private net.minecraft.locale.Language entryLanguage;
  private void optional(Screen s,MenuOptions o,boolean enabled){
   if(!enabled&&studioButton!=null){
    if(s.getFocused()==studioButton)s.setFocused(null);
    net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(s).remove(studioButton);
    identities.remove(studioButton);studioButton=null;studioKey=null;
   }
   if(!enabled){entryStatus="HIDDEN";return;}
   if(studioButton==null){
    studioButton=Button.builder(Component.translatable("hudinfo.menu.open_studio"),button->HudInfoClient.instance().openSettings(Minecraft.getInstance()))
     .bounds(0,0,20,20).createNarration(unused->Component.translatable("gui.narrate.button",
      HudInfoClient.instance().studioEntryHint())).build();
    net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(s).add(studioButton);
    identities.add(studioButton);
   }
   var key=HudInfoClient.instance().studioKeyLabel();
   if(!key.equals(studioKey)||entryLanguage!=net.minecraft.locale.Language.getInstance()){
    studioKey=key;entryLanguage=net.minecraft.locale.Language.getInstance();
    studioButton.setTooltip(Tooltip.create(HudInfoClient.instance().studioEntryHint()));
   }
   placeEntry(s,o,null);
  }
  // Preserve the chosen edge when a positive offset would put the icon
  // outside the viewport or inside the footer. Never change stored offsets.
  private static List<Rect> entryCandidates(Screen screen,Rect wanted){
   int w=wanted.w,h=wanted.h;
   int right=Math.max(4,screen.width-w-4);
   int bottom=Math.max(4,screen.height-h-18);
   int x=Math.clamp(wanted.x,4,right),y=Math.clamp(wanted.y,4,bottom);
   var choices=new ArrayList<Rect>(14);
   choices.add(wanted);
   choices.add(new Rect(x,y,w,h));
   // If a menu or mod owns the nearest point, try alignments on the same
   // row or column as well as the previous gutter and corner positions.
   for(int edge:new int[]{4,right}){
    choices.add(new Rect(edge,y,w,h));
    choices.add(new Rect(edge,4,w,h));
    choices.add(new Rect(edge,bottom,w,h));
    choices.add(new Rect(edge,screen.height-h-28,w,h));
    choices.add(new Rect(edge,(screen.height-h)/2,w,h));
   }
   choices.add(new Rect(x,4,w,h));
   choices.add(new Rect(x,bottom,w,h));
   choices.sort(Comparator.comparingLong(r->{
    long dx=(long)r.x-wanted.x,dy=(long)r.y-wanted.y;
    return dx*dx+dy*dy;
   }));
   return choices;
  }
  private boolean overlapsLogo(Screen s,MenuOptions o,boolean planned,Rect entry){
   if(!id.equals("main_menu"))return false;
   double scale=planned?o.number("titleScale"):titleScale();
   double offset=planned?o.number("titleOffset"):titleOffset();
   return entry.intersects(new Rect((int)Math.floor((s.width-310*scale)/2)-4,
           (int)Math.floor(30+offset)-4,(int)Math.ceil(310*scale)+9,(int)Math.ceil(74*scale)+9));
  }
  private void placeEntry(Screen s,MenuOptions o,List<Rect> planned){if(studioButton==null)return;var foreignAreas=MenuOwners.foreignAreas(s);if(MenuOwners.foreignUnknown(s)){studioButton.visible=false;entryStatus="FOREIGN_GEOMETRY_UNAVAILABLE";if(s.getFocused()==studioButton)s.setFocused(null);return;}if(studioButton.visible&&entryOptions==o&&entryWidth==s.width&&entryHeight==s.height&&entryRect!=null&&entryRect.matches(studioButton)&&!overlapsLogo(s,o,planned!=null,entryRect)){boolean clear=foreignAreas.stream().noneMatch(r->r.x()<entryRect.x+entryRect.w&&r.x()+r.width()>entryRect.x&&r.y()<entryRect.y+entryRect.h&&r.y()+r.height()>entryRect.y);for(var child:s.children())if(child instanceof AbstractWidget w&&w!=studioButton&&w.visible&&(planned==null||owned.stream().noneMatch(n->n.primary&&n.widget==w))&&entryRect.x<w.getX()+w.getWidth()&&entryRect.x+entryRect.w>w.getX()&&entryRect.y<w.getY()+w.getHeight()&&entryRect.y+entryRect.h>w.getY()){clear=false;break;}if(clear&&planned!=null)for(var r:planned)if(entryRect.intersects(r)){clear=false;break;}if(clear)return;}double scale=o.number("studioScale");int w=Math.max(12,(int)Math.round(20*scale)),h=w;var anchor=dev.hudinfo.hud.Anchor.valueOf(o.text("studioAnchor"));var wanted=new Rect((int)Math.round(anchor.x*(s.width-w)+o.number("studioX")),(int)Math.round(anchor.y*(s.height-h)+o.number("studioY")),w,h);for(var r:entryCandidates(s,wanted)){if(!r.inside(s.width,s.height))continue;if(foreignAreas.stream().anyMatch(f->f.x()<r.x+r.w&&f.x()+f.width()>r.x&&f.y()<r.y+r.h&&f.y()+f.height()>r.y))continue;if(overlapsLogo(s,o,planned!=null,r))continue;if(r.intersects(new Rect(0,s.height-14,s.width,14)))continue;if(planned!=null&&planned.stream().anyMatch(r::intersects))continue;if(s.children().stream().anyMatch(c->c instanceof AbstractWidget a&&a!=studioButton&&a.visible&&(planned==null||owned.stream().noneMatch(n->n.primary&&n.widget==a))&&r.intersects(new Rect(a.getX(),a.getY(),a.getWidth(),a.getHeight()))))continue;r.set(studioButton);entryRect=r;entryOptions=o;entryWidth=s.width;entryHeight=s.height;studioButton.visible=true;entryStatus=r.equals(wanted)?"PLACED":"RELOCATED";return;}studioButton.visible=false;entryStatus="NO_SPACE";if(s.getFocused()==studioButton)s.setFocused(null);}
  public boolean drawHeader(AbstractWidget widget,GuiGraphicsExtractor g){if(!active||owned.stream().noneMatch(o->o.widget==widget&&o.role.equals("@title")))return false;g.pose().pushMatrix();try{g.pose().translate((float)(widget.getX()+widget.getWidth()*(1-options.number("titleScale"))/2),widget.getY()).scale((float)options.number("titleScale"));g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),widget.getMessage(),0,0,titleColor(-1),options.flag("textShadow"));}finally{g.pose().popMatrix();}return true;}
  public boolean reducedMotion(){return active&&options.flag("reducedMotion");}
  public boolean drawSpriteBackground(AbstractWidget widget,GuiGraphicsExtractor g){if(!active||options.buttonsNative()||!(widget instanceof SpriteIconButton)||!applied.containsKey(widget))return false;double alpha=((dev.hudinfo.mixin.MenuWidgetAccess)widget).hudinfo$menuAlpha()*options.opacity;int x=widget.getX(),y=widget.getY(),w=widget.getWidth(),h=widget.getHeight();boolean focused=widget.isFocused();boolean hot=widget.isHoveredOrFocused();g.fill(x,y,x+w,y+h,ThemeStyle.argb(!widget.isActive()?options.text("background"):hot?options.text("hover"):options.text("buttonBackground"),options.number("buttonOpacity")*alpha));for(int n=0;n<(int)options.number("borderWidth");n++)g.outline(x+n,y+n,w-2*n,h-2*n,ThemeStyle.argb(focused?options.text("accent"):options.text("border"),alpha));return true;}
  private static final net.minecraft.resources.Identifier STUDIO_IDLE=net.minecraft.resources.Identifier.withDefaultNamespace("widget/button");
  private static final net.minecraft.resources.Identifier STUDIO_HOVER=net.minecraft.resources.Identifier.withDefaultNamespace("widget/button_highlighted");
  private static final net.minecraft.resources.Identifier STUDIO_DISABLED=net.minecraft.resources.Identifier.withDefaultNamespace("widget/button_disabled");

  // Keep the full translated label for accessibility. Only the visual content is compact.
  private void drawStudio(GuiGraphicsExtractor g,int mx,int my,float alpha){
   var b=studioButton;
   int x=b.getX(),y=b.getY(),w=b.getWidth(),h=b.getHeight();
   boolean active=b.isActive(),hover=active&&(b.isFocused()||b.isMouseOver(mx,my));
   boolean styled=options.text("studioStyle").equals("ARCHUI")
       || options.text("studioStyle").equals("INHERIT")&&!options.buttonsNative();
   if(styled){
    visual(g,Component.empty(),x,y,w,h,active,b.isFocused(),hover,options,alpha);
   }else{
    var sprite=!active?STUDIO_DISABLED:hover?STUDIO_HOVER:STUDIO_IDLE;
    g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,sprite,x,y,w,h,alpha);
   }
   int ink=ThemeStyle.argb(styled?options.text(active?"text":"disabled"):active?"FFFFFF":"AAAAAA",alpha);
   int shadow=ThemeStyle.argb("181029",.85*alpha);
   float scale=Math.min(w,h)/20f;
   g.pose().pushMatrix();
   try{
    g.pose().translate(x,y).scale(scale);
    NativeGlyph.layers(g,4,6,shadow);
    NativeGlyph.layers(g,4,5,ink);
   }finally{g.pose().popMatrix();}
  }
  public boolean drawButton(AbstractWidget widget,GuiGraphicsExtractor g,int mx,int my,float alpha){
   if(widget==studioButton&&widget.visible){drawStudio(g,mx,my,alpha);return true;}
   if(!active||options.buttonsNative()||!widget.getClass().getName().equals("net.minecraft.client.gui.components.Button$Plain")||!applied.containsKey(widget))return false;visual(g,widget.getMessage(),widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight(),widget.isActive(),widget.isFocused(),widget.isMouseOver(mx,my),options,alpha*options.opacity);return true;}
  public void background(GuiGraphicsExtractor g){if(!active)return;if(id.equals("main_menu")||id.equals("pause_menu"))MenuResources.paint(g,options,g.guiWidth(),g.guiHeight(),false);else{double opacity=options.number("overlayOpacity")*options.opacity;int a=ThemeStyle.argb(options.text("background"),opacity),b=ThemeStyle.argb(options.text("gradient"),opacity);if(!options.flag("panorama"))g.fill(0,0,g.guiWidth(),g.guiHeight(),0xff000000);if(options.flag("gradientBackground"))g.fillGradient(0,0,g.guiWidth(),g.guiHeight(),a,b);else g.fill(0,0,g.guiWidth(),g.guiHeight(),a);}if(options.flag("panel")&&panel!=null){int x=(int)panel.x(),y=(int)panel.y(),w=(int)panel.width(),h=(int)panel.height();NativeSurface.panel(g,x,y,w,h,ThemeStyle.argb(options.text("background"),options.number("panelOpacity")*options.opacity),ThemeStyle.argb(options.text("border"),options.opacity),ThemeStyle.argb(options.text("accent"),options.opacity),true);if(options.text("menuStyle").equals("MODERN")&&options.text("arrangement").equals("TWO_COLUMN")){var font=NativeTypography.font();g.text(font,Component.translatable(id.equals("main_menu")?"hudinfo.menu.section.play":"hudinfo.menu.section.game"),x+12,y+9,ThemeStyle.argb(options.text("text"),options.opacity),false);g.fill(x+12,y+26,x+w-12,y+27,ThemeStyle.argb(options.text("border"),options.opacity*.6));}}}
  public double titleScale(){return active?options.number("titleScale"):1;}public double titleOffset(){return active?options.number("titleOffset"):0;}public int titleColor(int original){return active?ThemeStyle.argb(options.text("titleColor"),options.opacity):original;}
 }
 public static void visual(GuiGraphicsExtractor g,Component text,int x,int y,int w,int h,boolean enabled,boolean focused,boolean hovered,MenuOptions o,double alpha){double opacity=o.number("buttonOpacity")*alpha;String fill=!enabled?o.text("background"):focused||hovered?o.text("hover"):o.text("buttonBackground");dev.hudinfo.theme.NativeSurface.panel(g,x,y,w,h,ThemeStyle.argb(fill,opacity),0,focused?ThemeStyle.argb(o.text("accent"),alpha):0,false);int border=(int)o.number("borderWidth");for(int n=0;n<border;n++)g.outline(x+n,y+n,w-n*2,h-n*2,ThemeStyle.argb(focused?o.text("accent"):o.text("border"),alpha));var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);float scale=(float)Math.min(o.number("textScale"),Math.min((w-8.)/Math.max(1,font.width(text)),(h-4.)/dev.hudinfo.theme.NativeTypography.lineHeight(font)));g.pose().pushMatrix();try{g.pose().translate(x+w*.5f,y+(h-dev.hudinfo.theme.NativeTypography.lineHeight(font)*scale)*.5f).scale(scale);g.text(font,text,-font.width(text)/2,0,ThemeStyle.argb(enabled?o.text("text"):o.text("disabled"),alpha),o.flag("textShadow"));}finally{g.pose().popMatrix();}}
 public static boolean beforeInput(Screen s){dev.hudinfo.menu.ListScreens.before(s);var b=binding(s);if(b==null)return true;boolean active=b.active();b.refresh();return !active||b.active();}
 public static void before(Screen s){var b=binding(s);if(b!=null)b.refresh();}
 private NativeMenus(){}
}
