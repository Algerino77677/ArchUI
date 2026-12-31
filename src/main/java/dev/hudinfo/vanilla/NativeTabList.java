package dev.hudinfo.vanilla;

import dev.hudinfo.config.*;import dev.hudinfo.hud.*;import dev.hudinfo.theme.*;import dev.hudinfo.mixin.*;
import java.util.*;import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.components.*;import net.minecraft.client.multiplayer.PlayerInfo;import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.*;import net.minecraft.network.chat.numbers.StyledFormat;import net.minecraft.world.scores.*;import net.minecraft.world.scores.criteria.ObjectiveCriteria;import net.minecraft.world.level.GameType;import net.minecraft.util.FormattedCharSequence;

/** Presentation adapter over the native listed-player oracle. No registry, input handler or skin loader. */
public final class NativeTabList {
 public record Row(PlayerInfo player,Component name,int latency,Component score,int scoreValue,boolean spectator){}
 public record Layout(HudGeometry.Bounds bounds,int width,int height,int columns,int rows,int cellWidth,int rowHeight,int rowTop,int headerHeight,int footerTop,int footerHeight,int avatarWidth,int nameWidth,int pingWidth,int scoreWidth,boolean safe){}
 private final ConfigStore configs;private final ThemeManager themes;private PreviewSession.Runtime preview;private Object world;private List<Row> rows=List.of();private Component header,footer;private Objective objective;private boolean heads,visible;
 private record Frame(HudConfig config,int tick,int width,int height,long revision,long resource){}
 private final Map<Boolean,Frame> frames=new HashMap<>();
 private final Map<Boolean,EnumMap<VanillaPart,HudGeometry.Bounds>> boundCaches=new HashMap<>();private final Map<Boolean,Boolean> safety=new HashMap<>();
 private final EnumMap<VanillaPart,VanillaOptions> places=new EnumMap<>(VanillaPart.class),editorPlaces=new EnumMap<>(VanillaPart.class);
 private static final List<VanillaPart> ENTRY_PARTS=List.of(VanillaPart.TAB_AVATAR,VanillaPart.TAB_NAME,VanillaPart.TAB_PING,VanillaPart.TAB_SCORE);
 private boolean registering,foreignOwner;public void ownRegistration(boolean value){registering=value;}public void layerReplaced(){if(!registering)foreignOwner=true;}public boolean foreignOwner(){return foreignOwner;}
 private boolean nativeLayer;public void nativeLayer(boolean allowed){nativeLayer=allowed;}
 private int sampleTick=-1;private long revision=-1,token=-1,resource=-1,builds,draws;private HudConfig runtime,editor;private int editorTick=-1;
 private final EnumMap<VanillaPart,NativePanelOptions> opts=new EnumMap<>(VanillaPart.class),editorOpts=new EnumMap<>(VanillaPart.class);
 private final Map<Boolean,Object> keys=new HashMap<>();private final Map<Boolean,Layout> layouts=new HashMap<>();
 public NativeTabList(ConfigStore c,ThemeManager t){configs=c;themes=t;}public void previewRuntime(PreviewSession.Runtime p){preview=p;}
 public long builds(){return builds;}public long draws(){return draws;}public List<Row> rows(){return rows;}public Component header(){return header;}public Component footer(){return footer;}public Objective objective(){return objective;}
 private static PlayerTabOverlay overlay(){return Minecraft.getInstance().gui.hud.getTabList();}private static PlayerTabAccess access(){return (PlayerTabAccess)overlay();}
 public void clear(){nativeRegion=null;delegated=false;world=null;rows=List.of();header=null;footer=null;objective=null;sampleTick=-1;opts.clear();editorOpts.clear();places.clear();editorPlaces.clear();boundCaches.clear();safety.clear();frames.clear();keys.clear();layouts.clear();runtime=null;editor=null;revision=-1;visible=false;}
 public void tick(Minecraft mc){if(mc.level==null||mc.player==null||!configs.current().enabled){clear();return;}if(world!=mc.level){clear();world=mc.level;}visible=access().hudinfo$visible();boolean editing=mc.gui.screen()!=null&&mc.gui.screen().getClass().getName().startsWith("dev.hudinfo.ui.");if(!visible&&!mc.options.keyPlayerList.isDown()&&!editing){nativeRegion=null;delegated=false;sampleTick=-1;rows=List.of();header=null;footer=null;objective=null;keys.remove(false);layouts.remove(false);return;}sample(mc);}
 private void sample(Minecraft mc){int tick=mc.gui.hud.getGuiTicks();if(sampleTick==tick)return;sampleTick=tick;nativeRegion=null;world=mc.level;
  var nativeRows=access().hudinfo$players();objective=mc.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST);heads=mc.getConnection().onlineMode();header=access().hudinfo$header();footer=access().hudinfo$footer();var next=new ArrayList<Row>(nativeRows.size());
  for(var player:nativeRows){var score=objective==null?null:mc.level.getScoreboard().getPlayerScoreInfo(ScoreHolder.fromGameProfile(player.getProfile()),objective);Component formatted=score==null?Component.empty():score.formatValue(objective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT));next.add(new Row(player,overlay().getNameForDisplay(player),player.getLatency(),formatted,score==null?0:score.value(),player.getGameMode()==GameType.SPECTATOR));}
  rows=List.copyOf(next);var ids=new HashSet<UUID>();for(var r:rows)ids.add(r.player.getProfile().id());access().hudinfo$healthStates().keySet().retainAll(ids);
 }
 public boolean present(VanillaPart p){return world==Minecraft.getInstance().level&&world!=null&&!rows.isEmpty()&&(p!=VanillaPart.TAB_HEADER||header!=null)&&(p!=VanillaPart.TAB_FOOTER||footer!=null);}
 private HudConfig effective(){var e=preview==null?null:preview.effective(configs);long next=e==null?0:e.previewRevision();var c=next==0?configs.current():e.config();if(revision!=configs.nativeStatusRevision()||token!=next||resource!=themes.resourceRevision()){revision=configs.nativeStatusRevision();token=next;resource=themes.resourceRevision();opts.clear();places.clear();boundCaches.clear();safety.clear();frames.clear();keys.clear();layouts.clear();}runtime=c;return c;}
 private NativePanelOptions opt(HudConfig c,VanillaPart p){if(c==runtime)return opts.computeIfAbsent(p,k->NativePanelOptions.read(c,p));int tick=Minecraft.getInstance().gui.hud.getGuiTicks();if(editor!=c||editorTick!=tick){editor=c;editorTick=tick;editorOpts.clear();editorPlaces.clear();}return editorOpts.computeIfAbsent(p,k->NativePanelOptions.read(c,p));}
 private VanillaOptions placement(HudConfig c,VanillaPart p){opt(c,p);return (c==runtime?places:editorPlaces).computeIfAbsent(p,k->VanillaOptions.read(c,p));}
 public boolean configured(){var c=effective();return c.enabled&&placement(c,VanillaPart.PLAYER_LIST).enabled()&&!opt(c,VanillaPart.PLAYER_LIST).text("panelStyle").equals("VANILLA");}
 private static final Map<Integer,List<Row>> DEMOS=new HashMap<>();
 private List<Row> data(HudConfig c,boolean demo){if(!demo)return rows;int count=opt(c,VanillaPart.PLAYER_LIST).integer("demoPlayers");return DEMOS.computeIfAbsent(count,n->{var result=new ArrayList<Row>();for(int i=0;i<n;i++)result.add(new Row(null,Component.translatable(i%5==0?"hudinfo.demo.tab.team":"hudinfo.demo.tab.player",String.format(Locale.ROOT,"%02d",i+1)).withStyle(i%3==0?net.minecraft.ChatFormatting.AQUA:net.minecraft.ChatFormatting.WHITE),i%7==0?-1:35+i*53,Component.literal(Integer.toString(20+i)),20+i,i%11==0));return List.copyOf(result);});}
 private Component text(boolean top,boolean demo){return demo?Component.translatable(top?"hudinfo.demo.tab.header":"hudinfo.demo.tab.footer"):top?header:footer;}
 private boolean shown(HudConfig c,VanillaPart p){var v=placement(c,p);return !(v.enabled()&&!v.visible())&&opt(c,p).flag("showPart");}
 private static int textLine(){return dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font));}
 private int textHeight(HudConfig c,VanillaPart p,Component text,int width){if(text==null||!shown(c,p))return 0;var o=opt(c,p);width=Math.min(width,o.integer("maxWidth"));return (int)Math.ceil(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).split(text,Math.max(8,(int)(width/o.number("textScale"))-2*o.integer("padding"))).size()*textLine()*o.number("textScale"))+o.integer("padding")*2;}
 public Layout layout(HudConfig c,int w,int h,boolean demo){var frame=new Frame(c,Minecraft.getInstance().gui.hud.getGuiTicks(),w,h,configs.nativeStatusRevision(),themes.resourceRevision());if(frame.equals(frames.get(demo))&&layouts.containsKey(demo))return layouts.get(demo);frames.put(demo,frame);var o=opt(c,VanillaPart.PLAYER_LIST);var rs=data(c,demo);var av=opt(c,VanillaPart.TAB_AVATAR);var no=opt(c,VanillaPart.TAB_NAME);var po=opt(c,VanillaPart.TAB_PING);var so=opt(c,VanillaPart.TAB_SCORE);var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);
  int avatar=(demo||heads)&&shown(c,VanillaPart.TAB_AVATAR)?(int)Math.ceil(8*av.number("textScale"))+av.integer("padding")*2:0;
  int nw=0,pw=0,sw=0;boolean hearts=!demo&&objective!=null&&objective.getRenderType()==ObjectiveCriteria.RenderType.HEARTS;
  for(var r:rs){nw=Math.max(nw,(int)Math.ceil(Math.min(font.width(r.name),no.integer("nameWidth"))*no.number("textScale")));if(shown(c,VanillaPart.TAB_PING))pw=Math.max(pw,(int)Math.ceil((po.text("pingMode").equals("NUMERIC")?font.width(r.latency<0?"?":r.latency+" ms"):10)*po.number("textScale")));if(shown(c,VanillaPart.TAB_SCORE)&&(demo||objective!=null)&&!r.spectator)sw=Math.max(sw,hearts?(int)Math.ceil(90*so.number("textScale")):(int)Math.ceil(font.width(r.score)*so.number("textScale")));}
  if(!shown(c,VanillaPart.TAB_NAME))nw=0;int pad=o.integer("padding"),gap=o.integer("columnGap"),field=o.integer("fieldGap"),margin=o.integer("outerPadding");int required=avatar+nw+pw+sw+field*3+pad*2;
  int columns=Math.max((rs.size()+o.integer("maxRows")-1)/o.integer("maxRows"),o.integer("columns"));columns=Math.clamp(columns,1,4);int count=Math.max(1,(rs.size()+columns-1)/columns);int cell=Math.max(required,o.integer("columnWidth"));
  int textPixels=(int)Math.ceil(textLine()*Math.max(no.number("textScale"),Math.max(po.number("textScale"),so.number("textScale"))));int rowHeight=Math.max(o.integer("rowHeight"),textPixels);rowHeight=Math.max(rowHeight,avatar);if(o.text("panelStyle").equals("COMPACT"))rowHeight=Math.max(Math.max(textPixels,avatar),rowHeight-2);
  double rowFactor=placement(c,VanillaPart.TAB_ROWS).scale()*opt(c,VanillaPart.TAB_ROWS).number("textScale");int tableWidth=(int)Math.ceil((columns*cell+(columns-1)*gap)*rowFactor);int headHeight=textHeight(c,VanillaPart.TAB_HEADER,text(true,demo),tableWidth);int rowTop=pad+headHeight+(headHeight>0?o.integer("gap"):0);int footerTop=rowTop+(int)Math.ceil((count*(rowHeight+o.integer("rowGap"))-o.integer("rowGap"))*rowFactor)+o.integer("gap");int footHeight=textHeight(c,VanillaPart.TAB_FOOTER,text(false,demo),tableWidth);int height=footerTop+footHeight+pad,width=tableWidth+pad*2;
  var v=placement(c,VanillaPart.PLAYER_LIST);double scale=Math.min(v.scale()*o.number("textScale"),Math.min(Math.min(w-2.*margin,o.number("maxWidth"))/Math.max(1,width),Math.min(h-2.*margin,h*o.number("maxHeight"))/Math.max(1,height)));boolean safe=scale>=.45&&rs.size()<=80&&count<=o.integer("maxRows");
  var sizes=new ArrayList<Object>();for(var r:rs)sizes.add(List.of(font.width(r.name),r.spectator));var optionKey=new ArrayList<Object>();for(var p:VanillaPart.values())if(p.tab())optionKey.add(List.of(opt(c,p),placement(c,p)));
  var key=Arrays.asList(w,h,rs.size(),sizes,nw,pw,sw,heads,hearts,text(true,demo),text(false,demo),optionKey,themes.resourceRevision());if(key.equals(keys.get(demo)))return layouts.get(demo);
  double x=o.text("textAlign").equals("START")?margin:o.text("textAlign").equals("END")?w-width*scale-margin:(w-width*scale)/2,y=12;var b=v.positioned()?HudGeometry.resolve(v.layout(),new HudGeometry.Size(width,height),w,h):new HudGeometry.Bounds(Math.max(margin,x),y,width*scale,height*scale,scale);if(b.x()<0||b.y()<0||b.x()+b.width()>w||b.y()+b.height()>h)safe=false;
  boundCaches.remove(demo);safety.remove(demo);var plan=new Layout(b,width,height,columns,count,cell,rowHeight,rowTop,headHeight,footerTop,footHeight,avatar,nw,pw,sw,safe);keys.put(demo,key);layouts.put(demo,plan);builds++;return plan;
 }
 public HudGeometry.Bounds bounds(VanillaPart p,HudConfig c,int w,int h,boolean demo){layout(c,w,h,demo);var cache=boundCaches.computeIfAbsent(demo,k->new EnumMap<>(VanillaPart.class));var existing=cache.get(p);if(existing!=null)return existing;var computed=computeBounds(p,c,w,h,demo);cache.put(p,computed);return computed;}
 private HudGeometry.Bounds computeBounds(VanillaPart p,HudConfig c,int w,int h,boolean demo){var l=layout(c,w,h,demo);var b=l.bounds;if(p==VanillaPart.PLAYER_LIST)return b;var root=opt(c,VanillaPart.PLAYER_LIST);int pad=root.integer("padding"),gap=root.integer("fieldGap");var v=placement(c,p);var o=opt(c,p);double x=pad,y=l.rowTop,ww=l.width-pad*2,hh=l.rows*(l.rowHeight+root.integer("rowGap"))-root.integer("rowGap");double scale=b.scale()*v.scale();
  if(p==VanillaPart.TAB_HEADER){y=pad;hh=Math.max(textLine(),l.headerHeight);ww=Math.min(ww,o.number("maxWidth"));}
  else if(p==VanillaPart.TAB_FOOTER){y=l.footerTop;hh=Math.max(textLine(),l.footerHeight);ww=Math.min(ww,o.number("maxWidth"));}
  else if(p==VanillaPart.TAB_ROWS){ww=l.columns*l.cellWidth+(l.columns-1)*root.integer("columnGap");scale*=o.number("textScale");}
  else{hh=l.rowHeight;if(p==VanillaPart.TAB_AVATAR)ww=Math.max(8,l.avatarWidth);if(p==VanillaPart.TAB_NAME){x+=l.avatarWidth+gap;ww=Math.max(8,l.nameWidth);}if(p==VanillaPart.TAB_SCORE){x+=l.cellWidth-pad-l.pingWidth-gap-l.scoreWidth;ww=Math.max(8,l.scoreWidth);}if(p==VanillaPart.TAB_PING){x+=l.cellWidth-pad-l.pingWidth;ww=Math.max(10,l.pingWidth);}if(!v.positioned()){var rows=bounds(VanillaPart.TAB_ROWS,c,w,h,demo);scale=rows.scale()*v.scale();return new HudGeometry.Bounds(rows.x()+(x-pad+o.number("offsetX"))*rows.scale(),rows.y()+(y-l.rowTop+o.number("offsetY"))*rows.scale(),ww*scale,hh*scale,scale);}}
  if(v.positioned()){var local=v.layout();if(p==VanillaPart.TAB_ROWS)local.scale*=o.number("textScale");return HudGeometry.resolve(local,new HudGeometry.Size(Math.max(1,ww),Math.max(1,hh)),w,h);}
  return new HudGeometry.Bounds(b.x()+(x+o.number("offsetX"))*b.scale(),b.y()+(y+o.number("offsetY"))*b.scale(),Math.max(1,ww)*scale,Math.max(1,hh)*scale,scale);
 }
// The informational cards are laid out before the player-list layer. Reserve the
// current native footprint when the renderer belongs to Minecraft, including a
// delegating third-party layer. Never feed the rejected scaled plan back into HUD.
private HudGeometry.Bounds nativeRegion;
private int nativeWidth, nativeHeight;
private long nativeFontEpoch;
private boolean delegated;
private HudGeometry.Bounds nativeBounds(int w,int h){
    if(nativeRegion!=null&&w==nativeWidth&&h==nativeHeight&&nativeFontEpoch==themes.resourceRevision())return nativeRegion;
    var font=Minecraft.getInstance().font;
    int names=0,scores=0;
    boolean hearts=objective!=null&&objective.getRenderType()==ObjectiveCriteria.RenderType.HEARTS;
    for(var row:rows){
        names=Math.max(names,font.width(row.name));
        if(objective!=null&&!hearts)scores=Math.max(scores,font.width(row.score));
    }
    if(hearts)scores=90;
    else if(scores>0)scores+=font.width(" ");
    int cols=Math.max(1,(rows.size()+19)/20);
    int lines=(rows.size()+cols-1)/cols;
    int available=Math.max(1,w-50);
    int natural=(heads?9:0)+names+scores+13;
    int column=Math.min(natural,available/cols);
    int width=cols*column+5*(cols-1);
    int bottom=10+lines*9;
    if(header!=null){
        var text=font.split(header,available);
        for(var line:text)width=Math.max(width,font.width(line));
        bottom+=1+text.size()*9;
    }
    if(footer!=null){
        var text=font.split(footer,available);
        for(var line:text)width=Math.max(width,font.width(line));
        bottom+=1+text.size()*9;
    }
    int left=Math.max(0,w/2-width/2-1);
    // Native text can extend past a width-limited final column.
    int right=Math.min(w,w/2+width/2+1+Math.max(0,natural-column));
    nativeWidth=w;nativeHeight=h;nativeFontEpoch=themes.resourceRevision();
    return nativeRegion=new HudGeometry.Bounds(left,9,Math.max(1,right-left),Math.max(1,Math.min(h,bottom)-9),1);
}
public HudGeometry.Bounds liveBounds(VanillaPart p,int w,int h){
    if(p.tabChild()||!access().hudinfo$visible()||!present(p))return null;
    if(foreignOwner||delegated||!configured())return nativeBounds(w,h);
    var c=effective();
    if(!safeGeometry(c,w,h,false))return nativeBounds(w,h);
    return shown(c,p)?bounds(p,c,w,h,false):null;
}
 public boolean safeGeometry(HudConfig c,int w,int h,boolean demo){var l=layout(c,w,h,demo);if(safety.containsKey(demo))return safety.get(demo);boolean safe=checkGeometry(c,w,h,demo,l);safety.put(demo,safe);return safe;}
 private boolean checkGeometry(HudConfig c,int w,int h,boolean demo,Layout l){if(!l.safe)return false;for(var part:VanillaPart.values())if(part.tabChild()&&shown(c,part)){var b=bounds(part,c,w,h,demo);double dx=part==VanillaPart.TAB_HEADER||part==VanillaPart.TAB_FOOTER||part==VanillaPart.TAB_ROWS?0:(l.columns-1)*(l.cellWidth+opt(c,VanillaPart.PLAYER_LIST).integer("columnGap"))*bounds(VanillaPart.TAB_ROWS,c,w,h,demo).scale();double dy=part==VanillaPart.TAB_HEADER||part==VanillaPart.TAB_FOOTER||part==VanillaPart.TAB_ROWS?0:(l.rows-1)*(l.rowHeight+opt(c,VanillaPart.PLAYER_LIST).integer("rowGap"))*bounds(VanillaPart.TAB_ROWS,c,w,h,demo).scale();if(b.x()<0||b.y()<0||b.x()+b.width()+dx>w+.01||b.y()+b.height()+dy>h+.01)return false;}return true;}
 public boolean render(GuiGraphicsExtractor target){delegated=!nativeLayer;if(foreignOwner||delegated||!configured())return false;var mc=Minecraft.getInstance();sample(mc);var c=effective();var l=layout(c,target.guiWidth(),target.guiHeight(),false);if(!safeGeometry(c,target.guiWidth(),target.guiHeight(),false))return false;try{var state=new GuiRenderState();var g=new GuiGraphicsExtractor(mc,state,0,0);g.pose().set(target.pose());var clip=target.scissorStack.peek();if(clip!=null)g.scissorStack.push(clip);draw(g,c,false);((StatusRenderTransaction)target.guiRenderState).hudinfo$append(state);draws++;return true;}catch(RuntimeException|LinkageError ex){delegated=true;dev.hudinfo.HudInfoClient.LOG.warn("Player List native fallback",ex);return false;}}
 public void draw(GuiGraphicsExtractor g,HudConfig c,boolean demo){if(!demo&&!present(VanillaPart.PLAYER_LIST))return;if(!shown(c,VanillaPart.PLAYER_LIST))return;var l=layout(c,g.guiWidth(),g.guiHeight(),demo);if(!l.safe)return;var o=opt(c,VanillaPart.PLAYER_LIST);box(g,l.bounds,o);drawText(g,c,VanillaPart.TAB_HEADER,text(true,demo),l,demo);drawText(g,c,VanillaPart.TAB_FOOTER,text(false,demo),l,demo);if(!shown(c,VanillaPart.TAB_ROWS))return;var rs=data(c,demo);var childBoxes=new EnumMap<VanillaPart,HudGeometry.Bounds>(VanillaPart.class);for(var part:ENTRY_PARTS)childBoxes.put(part,bounds(part,c,g.guiWidth(),g.guiHeight(),demo));var rowBounds=bounds(VanillaPart.TAB_ROWS,c,g.guiWidth(),g.guiHeight(),demo);int pad=o.integer("padding"),gap=o.integer("fieldGap");
  for(int i=0;i<rs.size();i++){var r=rs.get(i);double dx=(i/l.rows)*(l.cellWidth+o.integer("columnGap"))*rowBounds.scale(),dy=(i%l.rows)*(l.rowHeight+o.integer("rowGap"))*rowBounds.scale();var cell=new HudGeometry.Bounds(rowBounds.x()+dx,rowBounds.y()+dy,l.cellWidth*rowBounds.scale(),l.rowHeight*rowBounds.scale(),rowBounds.scale());box(g,cell,opt(c,VanillaPart.TAB_ROWS));
   for(var part:ENTRY_PARTS){if(!shown(c,part))continue;var raw=childBoxes.get(part);var b=new HudGeometry.Bounds(raw.x()+dx,raw.y()+dy,raw.width(),raw.height(),raw.scale());var style=opt(c,part);box(g,b,style);g.pose().pushMatrix();try{g.pose().translate((float)b.x(),(float)b.y()).scale((float)(b.scale()*style.number("textScale")));
    if(part==VanillaPart.TAB_AVATAR){if(!demo&&heads){boolean flip=false;var entity=Minecraft.getInstance().level.getPlayerByUUID(r.player.getProfile().id());if(entity!=null)flip=net.minecraft.client.renderer.entity.player.AvatarRenderer.isPlayerUpsideDown(entity);PlayerFaceExtractor.extractRenderState(g,r.player.getSkin().body().texturePath(),style.integer("padding"),0,8,r.player.showHat(),flip,-1);}else if(demo){g.fill(0,0,8,8,0xff7189a9);g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),Component.literal("D"),1,0,0xffffffff,false);}}
    else if(part==VanillaPart.TAB_PING){if(style.text("pingMode").equals("ICONS")){if(!demo)access().hudinfo$ping(g,10,0,0,r.player);else{String sprite=r.latency<0?"unknown":Integer.toString(r.latency<150?5:r.latency<300?4:r.latency<600?3:r.latency<1000?2:1);g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.withDefaultNamespace("icon/ping_"+sprite),0,0,10,8);}}else{int color=r.latency<0?0xffaaaaaa:r.latency<150?0xff67e8a0:r.latency<600?0xffffd56a:0xffff7777;g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),Component.literal(r.latency<0?"?":r.latency+" ms"),0,0,color,style.flag("shadow"));}}
    else if(part==VanillaPart.TAB_SCORE){if((demo||objective!=null)&&!r.spectator){if(!demo&&objective.getRenderType()==ObjectiveCriteria.RenderType.HEARTS)access().hudinfo$hearts(0,0,90,r.player.getProfile().id(),g,r.scoreValue);else drawLine(g,r.score,style,(int)(l.scoreWidth/style.number("textScale")),r.spectator);}}
    else drawLine(g,r.name,style,(int)(l.nameWidth/style.number("textScale")),r.spectator);
   }finally{g.pose().popMatrix();}}
  }
 }
 private void drawText(GuiGraphicsExtractor g,HudConfig c,VanillaPart p,Component text,Layout l,boolean demo){if(text==null||!shown(c,p))return;var b=bounds(p,c,g.guiWidth(),g.guiHeight(),demo);var o=opt(c,p);box(g,b,o);g.pose().pushMatrix();try{g.pose().translate((float)b.x(),(float)b.y()).scale((float)b.scale());var lines=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).split(text,Math.max(8,(int)(b.width()/b.scale()/o.number("textScale"))-o.integer("padding")*2));int y=o.integer("padding");for(var line:lines){g.pose().pushMatrix();try{g.pose().translate(o.integer("padding"),y).scale((float)o.number("textScale"));line(g,line,o,(int)(b.width()/b.scale()/o.number("textScale"))-o.integer("padding")*2,false);}finally{g.pose().popMatrix();}y+=(int)Math.ceil(textLine()*o.number("textScale"));}}finally{g.pose().popMatrix();}}
private static void drawLine(GuiGraphicsExtractor g,Component text,NativePanelOptions o,int max,boolean spectator){
    if(max<=0)return;
    var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);
    int width=font.width(text);
    if(width<=max){line(g,text.getVisualOrderText(),o,max,spectator);return;}
    if(o.text("longText").equals("FIT")){
        // The table already shrinks on small screens. Preserve the row's text height.
        g.pose().pushMatrix();
        try{
            g.pose().scale(max/(float)width,1f);
            line(g,text.getVisualOrderText(),o,width,spectator);
        }finally{g.pose().popMatrix();}
        return;
    }
    int room=max-font.width("…");
    if(room<0)return;
    var prefix=net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(text,room));
    line(g,FormattedCharSequence.composite(prefix,Component.literal("…").getVisualOrderText()),o,max,spectator);
}
 private static void line(GuiGraphicsExtractor g,FormattedCharSequence source,NativePanelOptions o,int max,boolean spectator){var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);FormattedCharSequence seq=o.flag("nativeTextColor")?source:sink->source.accept((i,s,cp)->sink.accept(i,s.withColor(o.color("textColor")&0xffffff),cp));int x=o.text("textAlign").equals("END")?max-font.width(seq):o.text("textAlign").equals("CENTER")?(max-font.width(seq))/2:0;int color=(spectator?0x90ffffff:0xffffffff);color=((int)((color>>>24)*o.number("opacity"))<<24)|(o.color("textColor")&0xffffff);g.text(font,seq,x,0,color,o.flag("shadow"));}
 private static void box(GuiGraphicsExtractor g,HudGeometry.Bounds b,NativePanelOptions o){double alpha=o.number("opacity");String mode=o.text("panelStyle");if(o.flag("showBackground")&&!mode.equals("MINIMAL")&&!mode.equals("VANILLA"))g.fill((int)b.x(),(int)b.y(),(int)Math.ceil(b.x()+b.width()),(int)Math.ceil(b.y()+b.height()),ThemeStyle.argb(o.text("panelBackground"),alpha*o.number("backgroundOpacity")));if(o.flag("showBorder")&&(mode.equals("MODERN")||mode.equals("CUSTOM")))for(int j=0;j<o.integer("borderWidth");j++)HudPainter.outline(g,(int)b.x()+j,(int)b.y()+j,(int)b.width()-j*2,(int)b.height()-j*2,ThemeStyle.argb(o.text("panelBorder"),alpha));}
 private static NativePanelOptions.Field num(String k,double v,double min,double max,double step,String scope){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.NUMBER,v,min,max,step,List.of(),scope);}private static NativePanelOptions.Field bool(String k,boolean v,String scope){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.BOOLEAN,v,0,0,0,List.of(),scope);}private static NativePanelOptions.Field choice(String k,String v,String scope,String...values){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.CHOICE,v,0,0,0,List.of(values),scope);}private static NativePanelOptions.Field color(String k,String v){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.COLOR,v,0,0,0,List.of(),"theme");}
 private static final Map<VanillaPart,List<NativePanelOptions.Field>> FIELDS=createFields();
 private static Map<VanillaPart,List<NativePanelOptions.Field>> createFields(){var result=new EnumMap<VanillaPart,List<NativePanelOptions.Field>>(VanillaPart.class);for(var p:VanillaPart.values())if(p.tab()){var f=new ArrayList<>(List.of(choice("panelStyle","VANILLA","theme","VANILLA","COMPACT","STANDARD","MODERN","MINIMAL","CUSTOM"),num("group",0,0,3,1,"layout"),bool("showPart",true,"behavior"),num("textScale",1,.5,2,.05,"layout"),num("padding",p==VanillaPart.PLAYER_LIST?5:0,0,16,1,"layout"),num("offsetX",0,-200,200,1,"layout"),num("offsetY",0,-200,200,1,"layout"),choice("textAlign",p==VanillaPart.PLAYER_LIST?"CENTER":"START","layout","START","CENTER","END"),choice("longText","FIT","layout","FIT","ELLIPSIS"),color("textColor","FFFFFF"),bool("nativeTextColor",true,"theme"),color("panelBackground","101522"),color("panelBorder","A879FF"),bool("showBackground",p==VanillaPart.PLAYER_LIST||p==VanillaPart.TAB_ROWS,"theme"),bool("showBorder",p==VanillaPart.PLAYER_LIST,"theme"),num("borderWidth",1,0,4,1,"theme"),num("opacity",1,0,1,.05,"theme"),num("backgroundOpacity",.65,0,1,.05,"theme"),bool("shadow",true,"theme")));
 if(p==VanillaPart.PLAYER_LIST)f.addAll(List.of(num("maxWidth",700,100,1600,1,"layout"),num("maxHeight",.85,.2,.95,.05,"layout"),num("columns",0,0,4,1,"layout"),num("maxRows",20,5,20,1,"layout"),num("columnWidth",0,0,400,1,"layout"),num("rowHeight",12,9,40,1,"layout"),num("rowGap",1,0,16,1,"layout"),num("columnGap",6,0,24,1,"layout"),num("fieldGap",4,0,16,1,"layout"),num("outerPadding",8,0,32,1,"layout"),num("gap",4,0,30,1,"layout"),num("demoPlayers",5,1,80,1,"behavior")));
 if(p==VanillaPart.TAB_HEADER||p==VanillaPart.TAB_FOOTER)f.add(num("maxWidth",700,60,1600,1,"layout"));
 if(p==VanillaPart.TAB_NAME)f.add(num("nameWidth",140,30,400,1,"layout"));if(p==VanillaPart.TAB_PING)f.add(choice("pingMode","ICONS","behavior","ICONS","NUMERIC"));if(p==VanillaPart.PLAYER_LIST)f.removeIf(v->Set.of("offsetX","offsetY","longText").contains(v.key()));if(p==VanillaPart.TAB_ROWS)f.removeIf(v->Set.of("padding","textAlign","longText").contains(v.key()));result.put(p,List.copyOf(f));}return Map.copyOf(result);}
 public static List<NativePanelOptions.Field> fields(VanillaPart p){return FIELDS.get(p);}public static boolean known(String scope,String key){return FIELDS.values().stream().flatMap(List::stream).anyMatch(f->f.scope().equals(scope)&&f.key().equals(key));}
}
