package dev.hudinfo.chat;

import dev.hudinfo.HudInfoClient;import dev.hudinfo.config.*;import dev.hudinfo.menu.*;import dev.hudinfo.mixin.ChatNativeAccess;import dev.hudinfo.hud.*;import dev.hudinfo.theme.*;
import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;import java.util.function.*;
import net.minecraft.client.*;import net.minecraft.client.gui.components.*;import net.minecraft.client.multiplayer.chat.*;import net.minecraft.network.chat.*;import net.minecraft.util.FormattedCharSequence;

/** Presentation adapter over the native bounded history. Never sends or rewrites a message. */
public final class ChatPresentation {
 public static final String ID="chat";
 public record Receipt(String plain,String folded,String hm,String hms){}
 public record Layout(float x,float bottom,float scale,int width,int height,int rows,int timestamp){}
 public static final int INDEX_LIMIT=2048;private static final ArrayDeque<GuiMessage> arrival=new ArrayDeque<>();
 private static final IdentityHashMap<GuiMessage,Receipt> index=new IdentityHashMap<>();
 private static final IdentityHashMap<FormattedCharSequence,GuiMessage.Line> lines=new IdentityHashMap<>();
 private static final Set<GuiMessage> hits=Collections.newSetFromMap(new IdentityHashMap<>());
 private static final Predicate<GuiMessage> FILTER=ChatPresentation::visible;
 private static final DateTimeFormatter HM=DateTimeFormatter.ofPattern("HH:mm"),HMS=DateTimeFormatter.ofPattern("HH:mm:ss");
 private static MenuOptions options;private static Object connection;private static long lineRevision,indexRevision,filteredRevision=-1,filterBuilds;
 private static long presentedLines;public static long presentedLines(){return presentedLines;}
 private static boolean dirty=true,foreignFilter;private static String query="",view="ALL",keywords="";private static List<String> words=List.of();private static List<GuiMessage> matches=List.of();private static int selection;private static MenuOptions sampleOptions;private static long sampleRevision=-1,sampleResources=-1;private static boolean sampleDemo;private static int sampleWidth;private static List<FormattedCharSequence> sampleLines=List.of();
 private static Layout layout;private static long geometryKey=Long.MIN_VALUE;
 public static ChatComponent nativeChat(){return Minecraft.getInstance().gui.hud.getChat();}
 private static ChatNativeAccess access(){return (ChatNativeAccess)nativeChat();}
 public static void received(GuiMessage m){var t=LocalTime.now();String plain=m.content().getString();index.put(m,new Receipt(plain,plain.toLowerCase(Locale.ROOT),HM.format(t),HMS.format(t)));arrival.addLast(m);while(arrival.size()>INDEX_LIMIT)index.remove(arrival.removeFirst());dirty=true;indexRevision++;}
 public static void linesChanged(){lineRevision++;dirty=true;}
 public static void clearIndex(){index.clear();arrival.clear();lines.clear();hits.clear();matches=List.of();query="";selection=0;sampleLines=List.of();sampleOptions=null;dirty=true;indexRevision++;}
 public static int size(){return index.size();}public static int matchCount(){return matches.size();}public static int selected(){return matches.isEmpty()?0:selection+1;}public static long filterBuilds(){return filterBuilds;}public static String query(){return query;}public static String view(){return view;}public static Receipt receipt(GuiMessage m){return index.get(m);}
 public static boolean enabled(){return options!=null&&nativeChat().getClass()==ChatComponent.class&&(Minecraft.getInstance().gui.screen()==null||!(Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)||controlsSafe());}
 private static boolean controlsSafe(){var s=Minecraft.getInstance().gui.screen();return s!=null&&s.getClass()==net.minecraft.client.gui.screens.ChatScreen.class&&s instanceof ChatScreenAccess a&&a.hudinfo$controls()!=null&&a.hudinfo$controls().safe();}
 public static MenuOptions options(){return options;}
 private static UUID mentionOwner;
 private static String preferredView(){
     return options==null?"ALL":options.text("chatView");
 }
 /** The composer owns its temporary filter. The HUD uses the saved preference. */
 public static void screenClosed(){
     String preferred=preferredView();
     if(query.isEmpty()&&view.equals(preferred)&&selection==0)return;
     query="";
     view=preferred;
     selection=0;
     dirty=true;
     dirtyFilter=true;
 }
 private static void mentionWords(Minecraft mc,UUID player){
     mentionOwner=player;
     var w=new ArrayList<String>();
     if(options!=null){
         keywords=options.text("chatKeywords");
         for(var word:keywords.split(",")){
             word=word.strip().toLowerCase(Locale.ROOT);
             if(!word.isEmpty())w.add(word);
         }
         if(mc.player!=null)w.add(mc.player.getName().getString().toLowerCase(Locale.ROOT));
     }
     words=List.copyOf(w);
 }
 public static void tick(Minecraft mc){
     var app=HudInfoClient.instance();
     if(app==null||app.configs()==null)return;
     var cfg=app.hudPreview().effective(app.configs()).config();
     var m=cfg.modules.get(ID);
     var next=cfg.enabled&&m!=null&&m.enabled?app.themes().menu(cfg,ID):null;
     boolean session=connection!=mc.getConnection();
     boolean changed=options!=next;
     if(session){
         connection=mc.getConnection();
         clearIndex();
         foreignFilter=false;
     }
     if(changed||session){
         options=next;
         view=preferredView();
         if(next==null||!next.flag("chatTools")||!next.flag("toolbarVisible"))query="";
         selection=0;
         layout=null;
     }
     UUID player=mc.player==null?null:mc.player.getUUID();
     if(changed||session||!Objects.equals(player,mentionOwner)){
         mentionWords(mc,player);
         dirty=true;
         dirtyFilter=true;
     }
     if(changed)nativeChat().rescaleChat();
     var filter=access().hudinfo$filter();
     if(filter!=FILTER&&!filter.getClass().getName().startsWith(ChatComponent.class.getName()+"$$Lambda"))foreignFilter=true;
     if(dirty){reindex();dirty=false;}
     if(filteredRevision!=indexRevision||dirtyFilter){
         dirtyFilter=false;
         filteredRevision=indexRevision;
         filterBuilds++;
         if(!foreignFilter)nativeChat().setVisibleMessageFilter(FILTER);
         reindexLines();
     }
 }
 private static boolean dirtyFilter=true;
 private static void reindex(){var source=access().hudinfo$messages();var nativeMessages=source.subList(0,Math.min(INDEX_LIMIT,source.size()));var retained=Collections.newSetFromMap(new IdentityHashMap<GuiMessage,Boolean>());retained.addAll(nativeMessages);index.keySet().removeIf(m->!retained.contains(m));arrival.removeIf(m->!retained.contains(m));hits.clear();var needle=query.toLowerCase(Locale.ROOT);var result=new ArrayList<GuiMessage>();for(var m:nativeMessages){var r=index.get(m);if(r!=null&&(query.isEmpty()||r.folded.contains(needle))){hits.add(m);if(category(m))result.add(m);}}matches=List.copyOf(result);selection=Math.min(selection,Math.max(0,matches.size()-1));reindexLines();}
 private static void reindexLines(){lines.clear();var source=access().hudinfo$lines();for(int i=0;i<Math.min(8192,source.size());i++){var l=source.get(i);lines.put(l.content(),l);}}
 public static void controlsChanged(){dirtyFilter=true;}
 public static void search(String q){q=q.length()>128?q.substring(0,128):q;if(query.equals(q))return;query=q;selection=0;dirty=true;dirtyFilter=true;nativeChat().resetChatScroll();}
 public static void selectView(String v){if(!List.of("ALL","PLAYERS","SYSTEM","MENTIONS").contains(v))return;view=v;selection=0;dirty=true;dirtyFilter=true;nativeChat().resetChatScroll();}
 public static void all(){query="";view="ALL";selection=0;dirty=true;dirtyFilter=true;nativeChat().resetChatScroll();}
 private static boolean category(GuiMessage m){return switch(view){case "PLAYERS"->m.source()==GuiMessageSource.PLAYER;case "SYSTEM"->m.source()!=GuiMessageSource.PLAYER;case "MENTIONS"->mention(m);default->true;};}
 private static boolean mention(GuiMessage m){var r=index.get(m);return r!=null&&words.stream().anyMatch(r.folded::contains);}
 public static boolean visible(GuiMessage m){if(!enabled()||foreignFilter||options==null||!options.flag("chatTools")&&!options.flag("chatTabs"))return true;
  // No reliable critical-warning bit exists: retain ALL system/unknown messages and trust-tagged player messages.
  if(!index.containsKey(m)||m.source()!=GuiMessageSource.PLAYER||m.tag()!=null)return true;return category(m)&&(query.isEmpty()||hits.contains(m));}
 public static void navigate(int delta){if(matches.isEmpty())return;selection=Math.floorMod(selection+delta,matches.size());var target=matches.get(selection);var list=access().hudinfo$lines();for(int i=0;i<list.size();i++)if(list.get(i).parent()==target){nativeChat().resetChatScroll();nativeChat().scrollChat(i);return;}}
 public static void copySelected(){if(!matches.isEmpty()){var m=matches.get(selection);var r=index.get(m);if(r!=null)Minecraft.getInstance().keyboardHandler.setClipboard(r.plain);}}
 public static boolean custom(){return enabled()&&!foreignFilter&&options.custom()&&plan()!=null;}
 public static Layout plan(){if(options==null)return null;var mc=Minecraft.getInstance();var win=mc.getWindow();int w=win.getGuiScaledWidth(),h=win.getGuiScaledHeight();long key=Objects.hash(w,h,options,mc.options.chatScale().get(),mc.options.chatWidth().get(),mc.options.chatHeightFocused().get(),mc.options.chatLineSpacing().get());if(layout!=null&&geometryKey==key)return layout;layout=null;geometryKey=key;double scale=mc.options.chatScale().get()*options.placement.scale*options.number("textScale");if(!Double.isFinite(scale)||scale<.15||scale>4)return null;
  int width=(int)(options.number("chatWidth")==0?ChatComponent.getWidth(mc.options.chatWidth().get()):options.number("chatWidth"));int height=(int)(options.number("chatHeight")==0?ChatComponent.getHeight(mc.options.chatHeightFocused().get()):options.number("chatHeight"));
  width=Math.min(width,w-20);height=Math.min(height,(int)(h-100-Math.abs(options.placement.y*h)));int line=(int)(dev.hudinfo.theme.NativeTypography.lineHeight(mc.font)*(1+mc.options.chatLineSpacing().get())+options.number("gap"));int rows=Math.max(1,Math.min((int)options.number("chatRows"),(int)(height/(scale*line))));height=(int)Math.ceil(rows*line*scale);
  var l=options.placement;float x=(float)(l.anchor.x*(w-width)+l.x*w),top=(float)(l.anchor.y*(h-height)+l.y*h);int stamp=options.text("chatTimestamp").equals("HIDDEN")?0:mc.font.width(options.text("chatTimestamp").equals("HMS")?"00:00:00":"00:00")+(int)options.number("chatTimestampGap");
  if(width<80||height<9||x<4||top<(options.flag("chatTools")&&options.flag("chatTabs")?48:28)||x+width+8>w||top+height>h-48)return null;return layout=new Layout(x,top+height,(float)scale,width,height,rows,stamp);
 }
 /** Current bounded native history only: expired/unrendered lines do not reserve an empty chat pane. */
 public static HudGeometry.Bounds reservedBounds(){
  var mc=Minecraft.getInstance();if(mc.player==null||mc.gui.hud.isHidden()||mc.options.chatVisibility().get()==net.minecraft.world.entity.player.ChatVisiblity.HIDDEN||nativeChat().getClass()!=ChatComponent.class)return null;
  var source=access().hudinfo$lines();
  int start=Math.max(0,access().hudinfo$scroll());
  if(start>=source.size())return null;
  int now=mc.gui.hud.getGuiTicks(),count=0,maxWidth=0;
  boolean focused=mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
  var p=custom()?plan():null;
  boolean fade=!focused&&(p==null||options.flag("chatFade"));
  // The native renderer visits at most one page, including rows whose alpha reached zero.
  // Gameplay also has to avoid the full translucent line background. Screen controls
  // keep the tighter text reservation so a short message cannot evict an unrelated button.
  boolean backdrop=mc.gui.screen()==null&&mc.options.textBackgroundOpacity().get()>0;
  int limit=Math.min(source.size()-start,Math.max(1,nativeChat().getLinesPerPage()));
  for(int offset=0;offset<limit;offset++){
   var line=source.get(start+offset);
   if(fade&&now-line.addedTime()>=200)continue;
   count=offset+1;
   if(p==null&&!backdrop)maxWidth=Math.max(maxWidth,mc.font.width(line.content()));
  }
  if(count==0)return null;
  double scale=p==null?access().hudinfo$scale():p.scale;
  if(!Double.isFinite(scale)||scale<=0)return null;
  double bottom=p==null?Math.floor((mc.getWindow().getGuiScaledHeight()-40)/scale)*scale:p.bottom;
  double lineHeight=(p==null?9:dev.hudinfo.theme.NativeTypography.lineHeight(mc.font))*(1+mc.options.chatLineSpacing().get())+(p==null?0:options.number("gap"));
  double x=p==null?0:p.x;
  double width=p!=null?p.width:(backdrop?Math.ceil(access().hudinfo$width()/scale):maxWidth)*scale+12*scale;
  double height=Math.min(p==null?Double.MAX_VALUE:p.height,count*lineHeight*scale+4);
  return new HudGeometry.Bounds(x,bottom-height,Math.min(mc.getWindow().getGuiScaledWidth()-x,width),height+4,1);
 }
 public static int width(int original){if(!custom())return original;return Math.max(40,plan().width-(int)((plan().timestamp+options.number("padding")*2)*plan().scale));}
 public static int height(int original){return custom()?plan().height:original;}
 public static double scale(double original){return custom()?plan().scale:original;}
 public static int rows(int original){return custom()?plan().rows:original;}
 public static ChatComponent.ChatGraphicsAccess wrap(ChatComponent chat,ChatComponent.ChatGraphicsAccess nativeGraphics){if(!custom())return nativeGraphics;return new Paint(nativeGraphics,options,plan());}
 private static final class Paint implements ChatComponent.ChatGraphicsAccess {
  final ChatComponent.ChatGraphicsAccess d;final MenuOptions o;final Layout p;final float bottom,spacing;final int inset;float dx;
  Paint(ChatComponent.ChatGraphicsAccess d,MenuOptions o,Layout p){this.d=d;this.o=o;this.p=p;bottom=(float)Math.floor((Minecraft.getInstance().getWindow().getGuiScaledHeight()-40)/p.scale);spacing=(float)((dev.hudinfo.theme.NativeTypography.lineHeight(Minecraft.getInstance().font)*(1+Minecraft.getInstance().options.chatLineSpacing().get())+o.number("gap"))/(9*(1+Minecraft.getInstance().options.chatLineSpacing().get())));inset=(int)o.number("padding")+(o.text("chatTimestampAlign").equals("START")?p.timestamp:0);}
  public void updatePose(Consumer<org.joml.Matrix3x2f> nativePose){d.updatePose(m->{m.translate(p.x,p.bottom-bottom*p.scale).scale(p.scale,p.scale).translate(inset,0);});}
  int y(int v){return Math.round(bottom-(bottom-v)*spacing);}
  public void fill(int x,int y,int r,int b,int color){boolean scroll=Math.abs(r-x)<=3;int a=color>>>24;int c=ThemeStyle.argb(o.text(scroll?"scrollbarColor":"background"),a/255d*o.number("panelOpacity")*o.opacity);d.fill(x-inset,y(y),r+(int)o.number("padding"),y(b),c);if(!scroll&&o.number("borderWidth")>0){int edge=ThemeStyle.argb(o.text("border"),a/255d*o.opacity);int n=(int)o.number("borderWidth");d.fill(x-inset,y(y),x-inset+n,y(b),edge);if(o.text("menuStyle").equals("MODERN"))d.fill(r,y(y),r+n,y(b),edge);}}
  public boolean handleMessage(int y,float opacity,FormattedCharSequence nativeText){presentedLines++;var line=lines.get(nativeText);if(line==null)return d.handleMessage(y(y),opacity,nativeText);var mc=Minecraft.getInstance();var r=index.get(line.parent());boolean marked=(!query.isEmpty()&&hits.contains(line.parent()))||mention(line.parent());int yy=y(y)-(int)Math.floor(dev.hudinfo.theme.NativeTypography.metrics(mc.font).top());if(marked)d.fill(-1,yy-1,mc.font.width(nativeText)+1,yy+9,ThemeStyle.argb(o.text("accent"),.24*opacity));
   float shift=switch(o.text("alignment")){case "END"->Math.max(0,p.width/p.scale-inset-p.timestamp-mc.font.width(nativeText)-10);case "CENTER"->Math.max(0,(p.width/p.scale-inset-p.timestamp-mc.font.width(nativeText)-10)/2);default->0;};dx=shift;if(shift!=0)d.updatePose(m->m.translate(shift,0));
   if(r!=null&&line.endOfEntry()&&!o.text("chatTimestamp").equals("HIDDEN")){String stamp=o.text("chatTimestamp").equals("HMS")?r.hms:r.hm;float sx=o.text("chatTimestampAlign").equals("START")?-p.timestamp-shift:p.width/p.scale-inset-p.timestamp-shift;d.updatePose(m->m.translate(sx,0));d.handleMessage(yy,(float)(opacity*o.number("chatTimestampOpacity")),Component.literal(stamp).withStyle(s->s.withColor(Integer.parseInt(o.text("chatTimestampColor"),16))).getVisualOrderText());d.updatePose(m->m.translate(-sx,0));}
   FormattedCharSequence display=sink->nativeText.accept((i,s,c)->sink.accept(i,(s.getColor()==null?s.withColor(Integer.parseInt(o.text("text"),16)):s).withShadowColor(o.flag("textShadow")?0xFF000000:Style.NO_SHADOW),c));boolean hovered=d.handleMessage(yy,(float)(opacity*o.opacity),display);if(shift!=0)d.updatePose(m->m.translate(-shift,0));return hovered;
  }
  public void handleTag(int x,int y,int r,int b,float alpha,GuiMessageTag tag){d.handleTag(x,y(y),r,y(b),alpha,tag);}
  public void handleTagIcon(int x,int y,boolean hover,GuiMessageTag tag,GuiMessageTag.Icon icon){d.handleTagIcon(Math.round(x+dx),y(y),hover,tag,icon);}
 }
 public static HudGeometry.Size sampleSize(MenuOptions o){return new HudGeometry.Size(o.number("chatWidth")==0?280:o.number("chatWidth"),Math.min(150,o.number("chatHeight")==0?110:o.number("chatHeight")));}
 private static long sampleBuilds;public static long sampleBuilds(){return sampleBuilds;}
 public static List<FormattedCharSequence> sampleContent(MenuOptions o,boolean demo){var size=sampleSize(o);  int available=(int)size.width()-14;long dataRevision=indexRevision*31+lineRevision;long resources=HudInfoClient.instance().themes().resourceRevision();if(sampleOptions!=o||sampleRevision!=dataRevision||sampleDemo!=demo||sampleWidth!=available||sampleResources!=resources){sampleBuilds++;sampleOptions=o;sampleRevision=dataRevision;sampleDemo=demo;sampleWidth=available;sampleResources=resources;List<Component> content=demo?List.of(Component.literal("<Player> ArchUI — hello!"),Component.literal("[System] World ready"),Component.literal("<Guide> @Player: preview ✓").withStyle(st->st.withColor(0xAD7AFF)),Component.literal("A long controlled demo message wraps inside the native chat width.")):access().hudinfo$messages().stream().limit(4).map(GuiMessage::content).toList();var prepared=new ArrayList<FormattedCharSequence>();for(var line:content){Component shown=line;if(!o.text("chatTimestamp").equals("HIDDEN")){String stamp=demo?"12:34:56":access().hudinfo$messages().stream().limit(4).filter(m->m.content()==line).map(index::get).filter(Objects::nonNull).map(r->o.text("chatTimestamp").equals("HMS")?r.hms:r.hm).findFirst().orElse("");shown=Component.literal(stamp+" ").withStyle(st->st.withColor(Integer.parseInt(o.text("chatTimestampColor"),16))).append(line.copy());}prepared.addAll(Minecraft.getInstance().font.split(shown,available));}sampleLines=List.copyOf(prepared);}return sampleLines;}
 public static void sample(HudPainter painter,MenuOptions o,boolean demo){var g=painter.graphics();var size=sampleSize(o);g.fill(0,0,(int)size.width(),(int)size.height(),ThemeStyle.argb(o.text("background"),o.number("panelOpacity")));g.outline(0,0,(int)size.width(),(int)size.height(),ThemeStyle.argb(o.text("border"),o.opacity));painter.text(Component.translatable(demo?"hudinfo.chat.demo":"hudinfo.chat.actual"),5,4,false);
int y=20;for(var text:sampleContent(o,demo)){g.text(Minecraft.getInstance().font,text,6,y,ThemeStyle.argb(o.text("text"),o.opacity),o.flag("textShadow"));y+=11+(int)o.number("gap");if(y>size.height()-20)break;}g.fill(4,(int)size.height()-16,(int)size.width()-4,(int)size.height()-4,ThemeStyle.argb(o.text("chatInputColor"),o.number("chatInputOpacity")));g.text(Minecraft.getInstance().font,Minecraft.getInstance().font.plainSubstrByWidth(Component.translatable("hudinfo.chat.composer").getString(),(int)size.width()-112),7,(int)size.height()-14,-1,false);ChatControls.sample(g,o,(int)size.width(),(int)size.height());
 }
 private ChatPresentation(){}
}
