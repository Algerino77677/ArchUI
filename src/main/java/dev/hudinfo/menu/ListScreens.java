package dev.hudinfo.menu;
import java.lang.ref.WeakReference;import java.util.*;import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.components.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.gui.screens.multiplayer.*;import net.minecraft.client.gui.screens.achievement.StatsScreen;import net.minecraft.network.chat.Component;import dev.hudinfo.mixin.ListNativeAccess;import dev.hudinfo.theme.ThemeStyle;
/** Screen-local native list lease. No server database, pinger, statistics provider or strong global screen roots. */
@SuppressWarnings({"rawtypes","unchecked"})public final class ListScreens {
 private static final Map<String,WeakReference<State>> recent=new HashMap<>();
 public static String id(Screen s){if(s==null)return null;Class<?> c=s.getClass();return c==JoinMultiplayerScreen.class||c==ManageServerScreen.class||c==DirectJoinServerScreen.class?"multiplayer_screen":c==StatsScreen.class?"statistics_screen":null;}
 public static boolean actual(String id){return id.equals(id(Minecraft.getInstance().gui.screen()))&&state(Minecraft.getInstance().gui.screen())!=null;}
 public static String status(String id){var r=recent.get(id);var s=r==null?null:r.get();return s==null?"VANILLA":s.reason;}
 public static State state(Screen screen){return screen instanceof ListScreenAccess a?a.hudinfo$listScreen():null;}
 public static void attach(Screen screen){if(id(screen)==null)return;var a=(ListScreenAccess)screen;var old=a.hudinfo$listScreen();var s=new State(screen);
  if(old!=null){
   s.query=old.query();
   s.resumeSearch=old.resumeSearch||old.search!=null&&old.search.isFocused();
  }
  a.hudinfo$listScreen(s);recent.put(s.id,new WeakReference<>(s));s.refresh();}
 public static void leavingForStudio(Screen parent){
  var state=state(parent);
  if(state!=null)state.resumeSearch=state.search!=null&&state.search.visible&&state.search.isFocused();
 }
 public static void beforeInit(Screen screen){var s=state(screen);if(s!=null)for(var list:s.lists)rows(list).reset();} public static void before(Screen screen){var s=state(screen);if(s!=null)s.refresh();}
 public static Rows rows(AbstractSelectionList list){var a=(ListAccess)list;var r=a.hudinfo$rows();if(r==null){r=new Rows(list);a.hudinfo$rows(r);}return r;}
 public static MenuOptions rowOptions(AbstractSelectionList.Entry entry){var list=((dev.hudinfo.mixin.ListEntryAccess)entry).hudinfo$list();if(list==null)return null;var r=((ListAccess)list).hudinfo$rows();return r!=null&&r.active?r.options:null;}
 private record Rect(int x,int y,int w,int h){static Rect of(AbstractWidget w){return new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight());}void set(AbstractWidget b){b.setPosition(x,y);b.setWidth(w);b.setHeight(h);}}
 public static final class State {
  final WeakReference<Screen> screen;public final String id;final Set<AbstractWidget> origins;final Map<AbstractWidget,Rect> formRects=new IdentityHashMap<>();final Map<EditBox,int[]> editColors=new IdentityHashMap<>();final Set<AbstractSelectionList> lists=Collections.newSetFromMap(new IdentityHashMap<>());public MenuOptions options;public boolean active;public String reason="VANILLA";public EditBox search;private String query="";private boolean resumeSearch;private int screenW,screenH;
  State(Screen screen){this.screen=new WeakReference<>(screen);id=id(screen);origins=((ListScreenAccess)screen).hudinfo$listOrigins();}
  boolean allowed(AbstractWidget w,Screen s){if(w==search||origins.contains(w))return true;if(w.getClass()==StringWidget.class&&w.getMessage()==s.getTitle())return true;if(s.getClass()==JoinMultiplayerScreen.class)return w==((ListNativeAccess.Join)s).hudinfo$list();if(s.getClass()==StatsScreen.class)return w==((ListNativeAccess.Stats)s).hudinfo$tabs()||w instanceof StatsListOwner own&&own.hudinfo$statsOwner()==s;return false;}
  public void refresh(){var s=screen.get();var app=dev.hudinfo.HudInfoClient.instance();if(s==null||app==null||app.configs()==null)return;var cfg=app.hudPreview().effective(app.configs()).config();var m=cfg.modules.get(id);options=app.themes().menu(cfg,id);boolean valid=cfg.enabled&&m!=null&&m.enabled&&options.opacity>0&&options.custom()&&(!(s instanceof ManageServerScreen||s instanceof DirectJoinServerScreen)||options.flag("formsStyled"));if(s.children().stream().anyMatch(child->!(child instanceof AbstractWidget w)||!allowed(w,s))){valid=false;reason="FOREIGN_OWNER";}else reason=valid?"CUSTOM":"VANILLA";if(s instanceof StatsScreen&&((ListNativeAccess.Stats)s).hudinfo$loading()){valid=false;reason="VANILLA";}lists.removeIf(list->{if(!s.children().contains(list)){rows(list).restore();return true;}return false;});active=valid;if(active&&(s instanceof ManageServerScreen||s instanceof DirectJoinServerScreen)){int width=(int)Math.round(options.number("formWidth")*options.placement.scale);if(width<140||width>s.width-24){active=false;reason="UNSAFE_GEOMETRY";}else for(var widget:origins){formRects.putIfAbsent(widget,Rect.of(widget));widget.setX((s.width-width)/2);widget.setWidth(width);}}
   for(var child:s.children())if(child instanceof AbstractSelectionList list){lists.add(list);var r=rows(list);if(!r.layout(this,s)){active=false;reason=r.reason;}}
   if(!active){for(var e:formRects.entrySet())e.getValue().set(e.getKey());for(var list:lists)rows(list).restore();for(var e:editColors.entrySet()){e.getKey().setTextColor(e.getValue()[0]);e.getKey().setTextColorUneditable(e.getValue()[1]);}if(search!=null){search.visible=false;search.active=false;if(s.getFocused()==search){search.setFocused(false);s.setFocused(s.children().stream().filter(child->child instanceof AbstractWidget widget&&widget!=search&&widget.visible&&widget.active).findFirst().orElse(null));}}return;}
   for(var child:s.children())if(child instanceof EditBox edit&&edit!=search){editColors.computeIfAbsent(edit,k->new int[]{((ListNativeAccess.Edit)edit).hudinfo$textColor(),((ListNativeAccess.Edit)edit).hudinfo$disabledColor()});edit.setTextColor(ThemeStyle.argb(options.text("text"),options.opacity));edit.setTextColorUneditable(ThemeStyle.argb(options.text("disabled"),options.opacity));}
   if((s instanceof JoinMultiplayerScreen||s instanceof StatsScreen)&&s.height>=210){if(search==null){search=new EditBox(dev.hudinfo.theme.NativeTypography.input(Minecraft.getInstance().font),0,0,120,18,Component.translatable("hudinfo.menu.list_search"));search.setMaxLength(128);search.setValue(query);search.setHint(Component.translatable("hudinfo.menu.list_search"));search.setResponder(value->{query=value;for(var list:lists)rows(list).filter(value);});net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(s).add(search);}search.visible=true;search.active=true;search.setPosition(Math.max(12,(s.width-Math.min(300,s.width-24))/2),36);search.setWidth(Math.min(300,s.width-24));}
   if(resumeSearch&&s==Minecraft.getInstance().gui.screen()&&search!=null&&search.visible&&search.active){
    resumeSearch=false;
    s.setFocused(search);
    search.setFocused(true);
   }
   screenW=s.width;screenH=s.height;
  }
  public void emptyResult(GuiGraphicsExtractor graphics){
   if(!active||query.isBlank()||search==null||!search.visible||!(screen.get() instanceof StatsScreen))return;
   for(var list:lists){
    if(!list.visible||!rows(list).active)continue;
   // A filter keeps the native sort header even when the last item disappears.
   int top=list.getY()+12;
   if(!list.children().isEmpty()){
    if(list.children().size()!=1||!(list.children().getFirst() instanceof AbstractSelectionList.Entry header)
       || !header.getClass().getName().endsWith("$ItemStatisticsList$HeaderEntry")) continue;
    top=Math.max(top,header.getY()+header.getHeight()+5);
   }
    var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);
    var text=dev.hudinfo.hud.HudText.fit(font,Component.translatable("hudinfo.menu.no_stats"),Math.max(1,list.getWidth()-12));
    if(top+font.lineHeight<=list.getBottom())graphics.text(font,text,list.getX()+(list.getWidth()-font.width(text))/2,top,ThemeStyle.argb(options.text("text"),options.opacity),true);
   }
  }
  public String query(){return query;}public void query(String text){if(search!=null)search.setValue(text);}
  public void background(GuiGraphicsExtractor g){if(active){LoadingPresentation.background(g,options);var s=screen.get();if(s!=null&&!(s instanceof JoinMultiplayerScreen||s instanceof StatsScreen)&&options.flag("panel")&&!origins.isEmpty()){int x=origins.stream().mapToInt(AbstractWidget::getX).min().orElse(0)-(int)options.number("padding"),y=origins.stream().mapToInt(AbstractWidget::getY).min().orElse(0)-22,w=origins.stream().mapToInt(AbstractWidget::getWidth).max().orElse(200)+2*(int)options.number("padding"),bottom=origins.stream().mapToInt(a->a.getY()+a.getHeight()).max().orElse(y);g.fill(x,y,x+w,bottom+8,ThemeStyle.argb(options.text("background"),options.number("panelOpacity")));g.outline(x,y,w,bottom-y+8,ThemeStyle.argb(options.text("border"),options.opacity));}}}
  public boolean button(AbstractWidget w,GuiGraphicsExtractor g,int x,int y,float alpha){if(!active||!origins.contains(w)||!w.getClass().getName().equals("net.minecraft.client.gui.components.Button$Plain"))return false;NativeMenus.visual(g,w.getMessage(),w.getX(),w.getY(),w.getWidth(),w.getHeight(),w.isActive(),w.isFocused(),w.isMouseOver(x,y),options,alpha*options.opacity);return true;}
 }
 public static final class Rows {
  private final WeakReference<AbstractSelectionList> list;private List<AbstractSelectionList.Entry> all=new ArrayList<>();private final Map<AbstractSelectionList.Entry,Integer> heights=new IdentityHashMap<>();private Rect original;public boolean active,busy;public MenuOptions options;private MenuOptions previous;private int sx,sy,sw,sh;private String query="";private WeakReference<AbstractSelectionList.Entry> parked=new WeakReference<>(null);public String reason="VANILLA";public long layouts;
  Rows(AbstractSelectionList widget){list=new WeakReference<>(widget);}
  boolean known(AbstractSelectionList.Entry e){var n=e.getClass().getName();return n.equals("net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$OnlineServerEntry")||n.equals("net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$NetworkServerEntry")||n.equals("net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$LANHeader")||n.startsWith("net.minecraft.client.gui.screens.achievement.StatsScreen$")&&!e.getClass().isAnonymousClass();}
  public void source(Collection entries){if(busy)return;var old=parked.get();all=new ArrayList<>(entries);if(old instanceof ServerSelectionList.OnlineServerEntry saved)for(var e:all)if(e instanceof ServerSelectionList.OnlineServerEntry candidate&&candidate.getServerData()==saved.getServerData())parked=new WeakReference<>(e);heights.keySet().retainAll(all);for(var e:all)if(e.getHeight()>0)heights.putIfAbsent(e,e.getHeight());previous=null;}
  public List<AbstractSelectionList.Entry> source(){return List.copyOf(all);}
  boolean layout(State owner,Screen screen){var widget=list.get();if(widget==null)return true;if(original==null){original=Rect.of(widget);source(widget.children());}
   // Both native screens call repositionElements on a list that may already be active.
   // Only recognize the native full-width server list owned by this screen.
   boolean moved=active&&(widget.getX()!=sx||widget.getY()!=sy||widget.getWidth()!=sw||widget.getHeight()!=sh);
   if(moved&&(screen instanceof StatsScreen&&widget instanceof StatsListOwner own&&own.hudinfo$statsOwner()==screen
           ||screen instanceof JoinMultiplayerScreen&&widget==((ListNativeAccess.Join)screen).hudinfo$list()
                 &&widget.getX()==0&&widget.getWidth()==screen.width)){
       original=Rect.of(widget);
       previous=null;
   }
   if(!owner.active){restore();return true;}if(all.stream().anyMatch(e->!known(e))){reason="FOREIGN_OWNER";restore();return false;}options=owner.options;var l=options.placement;int width=(int)Math.min(screen.width-24,Math.round(options.number("listWidth")*l.scale)),bottom=screen.height-66,available=bottom-64,height=(int)Math.min(available,Math.round(options.number("listHeight")*l.scale));int x=(int)Math.round(l.anchor.x*(screen.width-width)+l.x*screen.width),y=(int)Math.round(64+l.anchor.y*(available-height)+l.y*screen.height);boolean itemTable=widget.getClass().getName().contains("ItemStatisticsList");if(width<(itemTable?380:180)||height<65||x<6||y<60||x+width>screen.width-6||y+height>bottom){reason="UNSAFE_GEOMETRY";restore();return false;}active=true;reason="CUSTOM";if(previous!=options||sx!=x||sy!=y||sw!=width||sh!=height){double scroll=widget.scrollAmount();for(var e:all){heights.putIfAbsent(e,e.getHeight());int base=heights.get(e);boolean header=e.getClass().getName().endsWith("HeaderEntry");int body=Math.max(base,(int)Math.round((options.number("rowHeight")==0?base:options.number("rowHeight"))*l.scale));
if(e instanceof ServerSelectionList.OnlineServerEntry)body=serverBody(options,body);
else if(widget instanceof ServerSelectionList&&options.flag("showMotd"))body+=(int)options.number("motdOffset");
e.setHeight(header?base:body+2*(int)options.number("entryPadding")+(int)options.number("rowGap"));}widget.updateSizeAndPosition(width,height,x,y);((ListAccess)widget).hudinfo$reposition();widget.setScrollAmount(scroll);previous=options;sx=x;sy=y;sw=width;sh=height;layouts++;}if(!query.equals(owner.query))filter(owner.query);return true;}
  public void filter(String next){var widget=list.get();if(widget==null)return;query=active?next:"";if(all.isEmpty())source(widget.children());var selected=(AbstractSelectionList.Entry)widget.getSelected();if(selected!=null)parked=new WeakReference<>(selected);var visible=new ArrayList<AbstractSelectionList.Entry>();String token=query.strip().toLowerCase(Locale.ROOT);for(var e:all){boolean header=e.getClass().getName().endsWith("HeaderEntry")||e.getClass().getName().endsWith("LANHeader");boolean match;if(header||token.isEmpty())match=true;else if(e instanceof ServerSelectionList.OnlineServerEntry saved){var d=saved.getServerData();match=(d.name+" "+d.ip).toLowerCase(Locale.ROOT).contains(token);}else if(e instanceof ServerSelectionList.NetworkServerEntry)match=true;else match=label(e).toLowerCase(Locale.ROOT).contains(token);if(token.isEmpty()||header||match)visible.add(e);}if(!same(widget.children(),visible)){busy=true;previous=null;try{widget.replaceEntries(visible);if(selected!=null&&!visible.contains(selected))widget.setSelected(null);var p=parked.get();if(p!=null&&visible.contains(p)&&widget.getSelected()==null)widget.setSelected(p);}finally{busy=false;}}}
  public void restore(){var widget=list.get();if(widget==null||original==null)return;boolean was=active;active=false;if(!query.isEmpty()){query="";filter("");}if(was){for(var e:all)e.setHeight(heights.getOrDefault(e,e.getHeight()));original.set(widget);((ListAccess)widget).hudinfo$reposition();previous=null;}}
  public void reset(){restore();original=null;previous=null;} public boolean filtered(){return !query.isBlank();}public void parked(AbstractSelectionList.Entry e){parked=new WeakReference<>(e);}
  public int visibleSaved(){var w=list.get();return w==null?0:(int)w.children().stream().filter(ServerSelectionList.OnlineServerEntry.class::isInstance).count();}
 }
 private static boolean same(List a,List b){if(a.size()!=b.size())return false;for(int n=0;n<a.size();n++)if(a.get(n)!=b.get(n))return false;return true;}
 private static String label(AbstractSelectionList.Entry entry){
  // Keep narration intact for accessibility. Its sentences ("never been ...")
  // must not make a search for the Bee match every species.
  if(entry instanceof ListNativeAccess.MobRow mob)return mob.hudinfo$mobName().getString();
  if(entry instanceof net.minecraft.client.gui.components.ObjectSelectionList.Entry row)return row.getNarration().getString();
  return ((EntryLabel)entry).hudinfo$label();
 }
 public interface EntryLabel {String hudinfo$label();}
 public static void nativeReplace(AbstractSelectionList list,Collection next){String name=list.getClass().getName();if(!name.equals("net.minecraft.client.gui.screens.multiplayer.ServerSelectionList")&&!Set.of("net.minecraft.client.gui.screens.achievement.StatsScreen$GeneralStatisticsList","net.minecraft.client.gui.screens.achievement.StatsScreen$ItemStatisticsList","net.minecraft.client.gui.screens.achievement.StatsScreen$MobsStatisticsList").contains(name))return;var r=rows(list);if(!r.busy)r.source(next);}
 public static void afterReplace(AbstractSelectionList list){var r=((ListAccess)list).hudinfo$rows();if(r!=null&&!r.busy&&r.active)r.filter(r.query);}
 public static void rowBackground(AbstractSelectionList.Entry e,GuiGraphicsExtractor g,boolean hover){var o=rowOptions(e);if(o==null)return;var list=((dev.hudinfo.mixin.ListEntryAccess)e).hudinfo$list();row(g,o,e.getX(),e.getY(),e.getWidth(),e.getHeight()-(int)o.number("rowGap"),list.getSelected()==e,hover);}
 private static void row(GuiGraphicsExtractor g,MenuOptions o,int x,int y,int w,int h,boolean selected,boolean hover){g.fill(x,y,x+w,y+h,ThemeStyle.argb(selected?o.text("selectedColor"):hover?o.text("hover"):o.text("rowBackground"),o.number("panelOpacity")*o.opacity));for(int n=0;n<o.number("borderWidth");n++)g.outline(x+n,y+n,w-n*2,h-n*2,ThemeStyle.argb(o.text("border"),o.opacity));} 
// Keep the native 32px icon and 10px connection indicator at their original hit targets.
// Only the visual text between them may shrink. The saved name and narration stay intact.
private static int serverLine(MenuOptions o){
    return (int)Math.ceil(9 * o.number("textScale"));
}
private static int serverDescriptionTop(MenuOptions o){
    return 2 + (int)Math.ceil(10 * o.number("textScale")) + (int)o.number("motdOffset");
}
private static int serverBody(MenuOptions o,int base){
    if(!o.flag("showMotd"))return base;
    return Math.max(base+(int)o.number("motdOffset"),6+serverDescriptionTop(o)+2*serverLine(o));
}
public static int serverWrap(MenuOptions o,int width){
    return Math.max(1,(int)Math.floor((width-3)/Math.max(1,o.number("textScale"))));
}
private static void serverLabel(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,MenuOptions o,
        Component label,Component status,boolean name,boolean warning,int left,int top,int right){
    int x=left+35+(int)o.number("nameOffset");
    int stop=right-20; // ping glyph, padding and gap as in OnlineServerEntry
    float scale=(float)o.number("textScale");
    int occupied=Math.min(Math.max(0,(stop-x)/2),(int)Math.ceil(font.width(status)*scale));
    int room=name?stop-occupied-5-x:occupied;
    if(room<=0)return;
    Component fitted=dev.hudinfo.hud.HudText.fit(font,label,(int)Math.floor(room/(double)scale+0.0001));
    if(!name)x=stop-(int)Math.ceil(font.width(fitted)*scale);
    String color=name?"nameColor":warning?"versionColor":"playerCountColor";
    g.pose().pushMatrix();
    try{
        g.pose().translate(x,top+1).scale(scale);
        g.text(font,fitted,0,0,ThemeStyle.argb(o.text(color),o.opacity),o.flag("textShadow"));
    }finally{g.pose().popMatrix();}
}
public static void onlineLabel(ServerSelectionList.OnlineServerEntry entry,GuiGraphicsExtractor g,
        net.minecraft.client.gui.Font font,MenuOptions options,Component label,boolean name){
    var data=entry.getServerData();
    boolean warning=data.state()==net.minecraft.client.multiplayer.ServerData.State.INCOMPATIBLE;
    var status=name?(warning?data.version:data.status):label;
    serverLabel(g,font,options,label,status==null?Component.empty():status,name,warning,
        entry.getContentX(),entry.getContentY(),entry.getContentRight());
}
private static void serverDescription(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,MenuOptions o,
        net.minecraft.util.FormattedCharSequence text,int x,int top,int right,int line){
    float scale=(float)Math.min(o.number("textScale"),(right-x-2.)/Math.max(1,font.width(text)));
    if(scale<=0)return;
    g.pose().pushMatrix();
    try{
        g.pose().translate(x,top+serverDescriptionTop(o)+line*serverLine(o)).scale(scale);
        g.text(font,text,0,0,ThemeStyle.argb(o.text("motdColor"),o.opacity),o.flag("textShadow"));
    }finally{g.pose().popMatrix();}
}
public static void text(AbstractSelectionList.Entry e,GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,net.minecraft.util.FormattedCharSequence text,int x,int y,int color,boolean name,boolean motd){var o=rowOptions(e);if(o==null){g.text(font,text,x,y,color);return;}if(motd){
    if(o.flag("showMotd"))serverDescription(g,font,o,text,x,e.getContentY(),e.getContentRight(),Math.max(0,(y-e.getContentY()-12)/9));
    return;
}
float scale=(float)Math.min(o.number("textScale"),Math.max(.5,(e.getContentRight()-x-2.-(name?o.number("nameOffset"):0))/Math.max(1,font.width(text))));g.pose().pushMatrix();try{g.pose().translate(x+(name?(float)o.number("nameOffset"):0),y+(motd?(float)o.number("motdOffset"):0)).scale(scale);g.text(font,text,0,0,ThemeStyle.argb(o.text(name?"nameColor":motd?"motdColor":e instanceof ServerSelectionList.OnlineServerEntry saved?saved.getServerData().state()==net.minecraft.client.multiplayer.ServerData.State.INCOMPATIBLE?"versionColor":"playerCountColor":"valueColor"),o.opacity),o.flag("textShadow"));}finally{g.pose().popMatrix();}}
 private record DemoWrap(long revision,int width,List<net.minecraft.util.FormattedCharSequence> lines){}
 /** Only immutable example text is cached; never ServerData, stats or native screen references. */
 private static final Map<MenuOptions,DemoWrap> demoWraps=new WeakHashMap<>();
 private static List<net.minecraft.util.FormattedCharSequence> demoMotd(MenuOptions o,int width){long revision=dev.hudinfo.HudInfoClient.instance().themes().resourceRevision();var old=demoWraps.get(o);if(old==null||old.revision()!=revision||old.width()!=width){old=new DemoWrap(revision,width,List.copyOf(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).split(Component.translatable("hudinfo.menu.demo_long_motd"),Math.max(40,width))));demoWraps.put(o,old);}return old.lines();}
 private static void sampleText(GuiGraphicsExtractor g,MenuOptions o,Component label,int x,int y,int width,String color){var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);float scale=(float)Math.min(o.number("textScale"),Math.max(.15,width/(double)Math.max(1,font.width(label))));g.pose().pushMatrix();try{g.pose().translate(x,y).scale(scale);g.text(font,label,0,0,ThemeStyle.argb(o.text(color),o.opacity),o.flag("textShadow"));}finally{g.pose().popMatrix();}}
 public static void demo(GuiGraphicsExtractor g,MenuOptions o,boolean demo){if(!demo){g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),Component.translatable("hudinfo.menu.actual_unavailable"),0,0,-1);return;}int w=(int)o.number("listWidth"),h=(int)o.number("listHeight");LoadingPresentation.sampleBackdrop(g,o,w,h);g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),Component.translatable("hudinfo.menu.demo"),4,3,-1);if(o.text("demoCase").equals("EMPTY")){g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),Component.translatable("hudinfo.menu.demo_empty"),8,30,-1);return;}g.enableScissor(0,18,w,h-2);try{int pad=(int)o.number("entryPadding"),gap=(int)o.number("rowGap");if(o.id.equals("multiplayer_screen")){int height=serverBody(o,Math.max(36,(int)o.number("rowHeight")))+pad*2+gap;int count=o.text("demoCase").equals("WARNING")?1:3;for(int n=0;n<count;n++){int y=20+n*height,x=5+pad,cy=y+pad+2;boolean warning=count==1||n==2;row(g,o,3,y,w-6,height-gap,n==0,false);float iconScale=(float)o.number("iconScale");g.pose().pushMatrix();try{g.pose().translate(x+16,cy+16).scale(iconScale).translate(-16,-16);g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.withDefaultNamespace("textures/misc/unknown_server.png"),0,0,0,0,32,32,32,32);}finally{g.pose().popMatrix();}g.outline(x,cy,32,32,ThemeStyle.argb(o.text("iconBorder"),o.opacity));var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);
        var status=Component.literal(warning?"⚠ 1.0":n==0?"23 ms · 3/20":"? ms · ?/?");
        var label=Component.translatable("hudinfo.menu.demo_server").append(" "+(n+1));
        int right=w-5-pad;
        serverLabel(g,font,o,label,status,true,warning,x,cy,right);
        serverLabel(g,font,o,status,status,false,warning,x,cy,right);
        if(o.flag("showMotd")){
            var lines=demoMotd(o,serverWrap(o,right-x-34));
            for(int line=0;line<Math.min(2,lines.size());line++)
                serverDescription(g,font,o,lines.get(line),x+35,cy,right,line);
        }
    }
    return;
}
 boolean items=o.text("demoCase").equals("ITEMS"),mobs=o.text("demoCase").equals("MOBS");sampleText(g,o,Component.translatable(items?"stat.itemsButton":mobs?"stat.mobsButton":"stat.generalButton"),8,20,w-16,"nameColor");Component[] names=items?new Component[]{Component.translatable("hudinfo.menu.demo_long_item"),Component.translatable("item.minecraft.apple")}:mobs?new Component[]{Component.translatable("hudinfo.menu.demo_long_mob"),Component.translatable("entity.minecraft.zombie")}:new Component[]{Component.translatable("stat.minecraft.play_time"),Component.translatable("stat.minecraft.jump")};String[] values=items?new String[]{"24 / 8","9"}:mobs?new String[]{"3 / 1","3 / 0"}:new String[]{net.minecraft.stats.StatFormatter.TIME.format(90000),"17"};for(int n=0;n<names.length;n++){int y=36+n*(30+gap);row(g,o,3,y,w-6,30,n==0,false);int x=8+pad;if(items){g.item((n==0?net.minecraft.world.item.Items.STONE:net.minecraft.world.item.Items.APPLE).getDefaultInstance(),x,y+5);x+=22;}sampleText(g,o,names[n],x,y+7,w-x-100,"nameColor");sampleText(g,o,Component.literal(values[n]),w-90,y+7,82,"valueColor");}
 }finally{g.disableScissor();}} private ListScreens(){}
}
