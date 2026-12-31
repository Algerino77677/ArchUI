package dev.hudinfo.vanilla;

import dev.hudinfo.config.*;
import dev.hudinfo.hud.*;
import dev.hudinfo.mixin.*;
import dev.hudinfo.theme.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.*;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.BossEvent;
import net.minecraft.world.scores.*;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.RenderPipelines;

/** Native observations sampled once per tick, revision-keyed options, dependency-keyed layouts.
 * No server model, item actions, extra HUD registration or retained extraction context. */
public final class NativePanels {
    public record Boss(UUID id,Component name,float progress,BossEvent.BossBarColor color,BossEvent.BossBarOverlay overlay){}
    public record Score(String owner,Component name,Component value,int score){}
    public record Sidebar(Object identity,Component title,List<Score> rows){}
    public record Plan(HudGeometry.Bounds bounds,int width,int height,int cellWidth,int cellHeight,List<List<net.minecraft.util.FormattedCharSequence>> names,List<Integer> scoreWidths){
        public Plan(HudGeometry.Bounds bounds,int width,int height,int cellWidth,int cellHeight,List<List<net.minecraft.util.FormattedCharSequence>> names){
            this(bounds,width,height,cellWidth,cellHeight,names,List.of());
        }
    }
    private final ConfigStore configs;private final ThemeManager themes;
    private final NativeContextHud context;public NativeContextHud context(){return context;}
    private final NativeTabList tabs;public NativeTabList tabs(){return tabs;}
    private final NativeMessages messages;public NativeMessages messages(){return messages;}
    private PreviewSession.Runtime preview;
    private long rendered;public long rendered(){return rendered;}
    private long revision=-1,previewRevision=-1,resource=-1,builds;
    private final EnumMap<VanillaPart,NativePanelOptions> options=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,Object> nativeBoxKeys=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,VanillaGeometry.NativeBox> nativeBoxes=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,Plan> plans=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,Object> keys=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,Plan> demoPlans=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,Object> demoKeys=new EnumMap<>(VanillaPart.class);
    private HudConfig effectiveConfig,editorConfig;private int editorTick=-1;
    private final EnumMap<VanillaPart,VanillaOptions> placements=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,NativePanelOptions> editorOptions=new EnumMap<>(VanillaPart.class);
    private final EnumMap<VanillaPart,VanillaOptions> editorPlacements=new EnumMap<>(VanillaPart.class);
    private List<Component> bossNames=List.of();
    private Object world;private List<Boss> bosses=List.of();private Sidebar sidebar;
    public NativePanels(ConfigStore c,ThemeManager t){configs=c;themes=t;messages=new NativeMessages(c,t);tabs=new NativeTabList(c,t);context=new NativeContextHud(c,t,messages);}
    public void previewRuntime(PreviewSession.Runtime p){preview=p;messages.previewRuntime(p);tabs.previewRuntime(p);context.previewRuntime(p);}
    public void clear(){messages.clear();context.clear();tabs.clear();unavailable=false;nativeBoxes.clear();nativeBoxKeys.clear();world=null;bosses=List.of();sidebar=null;options.clear();placements.clear();keys.clear();plans.clear();demoKeys.clear();demoPlans.clear();bossNames=List.of();effectiveConfig=null;editorConfig=null;revision=-1;}
    public long builds(){return builds;}public List<Boss> bosses(){return bosses;}public Sidebar sidebar(){return sidebar;}
    private boolean unavailable;
    public boolean unavailable(){return unavailable;}
    public void tick(Minecraft mc){messages.tick(mc);if(world!=mc.level)unavailable=false;if(unavailable&&mc.level!=null)return;try{observe(mc);tabs.tick(mc);context.tick(mc);}catch(RuntimeException|LinkageError ex){clear();world=mc.level;unavailable=true;dev.hudinfo.HudInfoClient.LOG.warn("Unsupported native HUD data; using original layers",ex);}}
    private void dropLivePanel(VanillaPart part){
        keys.remove(part);
        plans.remove(part);
        nativeBoxKeys.remove(part);
        nativeBoxes.remove(part);
    }
    private void observe(Minecraft mc){
        if(mc.level==null||mc.player==null||!configs.current().enabled){clear();return;}
        if(world!=mc.level){clear();world=mc.level;}
        var events=((BossEventsAccess)mc.gui.hud.getBossOverlay()).hudinfo$events();
        if(events.isEmpty()){
            if(!bosses.isEmpty())dropLivePanel(VanillaPart.BOSS_BAR);
            bosses=List.of();
            bossNames=List.of();
        }else{
            bosses=events.values().stream()
                .map(e->new Boss(e.getId(),e.getName(),e.getProgress(),e.getColor(),e.getOverlay())).toList();
            var names=bosses.stream().map(Boss::name).toList();
            if(!names.equals(bossNames))bossNames=names;
        }
        var board=mc.level.getScoreboard();Objective objective=null;var team=board.getPlayersTeam(mc.player.getScoreboardName());
        if(team!=null&&team.getColor().isPresent())objective=board.getDisplayObjective(team.getColor().get().displaySlot());
        if(objective==null)objective=board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if(objective==null){if(sidebar!=null)dropLivePanel(VanillaPart.SCOREBOARD);sidebar=null;return;}
        var format=objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        var rows=board.listPlayerScores(objective).stream().filter(e->!e.isHidden()).sorted(SidebarOrderAccess.hudinfo$order()).limit(15)
            .map(e->new Score(e.owner(),PlayerTeam.formatNameForTeam(board.getPlayersTeam(e.owner()),e.ownerName()),e.formatValue(format),e.value())).toList();
        var next=new Sidebar(objective,objective.getDisplayName(),rows);if(!next.equals(sidebar))sidebar=next;
    }
    private HudConfig effective(){var p=preview==null?null:preview.effective(configs);long token=p==null?0:p.previewRevision();
        var c=token==0?configs.current():p.config();if(revision!=configs.nativeStatusRevision()||previewRevision!=token||resource!=themes.resourceRevision()){
            revision=configs.nativeStatusRevision();previewRevision=token;resource=themes.resourceRevision();options.clear();keys.clear();plans.clear();
            for(var part:List.of(VanillaPart.BOSS_BAR,VanillaPart.SCOREBOARD)){options.put(part,NativePanelOptions.read(c,part));placements.put(part,VanillaOptions.read(c,part));}
        }effectiveConfig=c;return c;
    }
    public boolean present(VanillaPart p){if(p.contextual())return context.present(p);if(p.tab())return tabs.present(p);if(p.message())return messages.present(p);var mc=Minecraft.getInstance();if(world!=mc.level||mc.level==null)return false;return p==VanillaPart.BOSS_BAR?!bosses.isEmpty():sidebar!=null;}
    public boolean configured(VanillaPart p){if(p.contextual())return context.configured(p);if(p.tab())return tabs.configured();if(p.message())return messages.configured(p);if(!p.panel()||unavailable)return false;var c=effective();return c.enabled&&placements.get(p).enabled()&&options.get(p).style()!=NativePanelOptions.Style.VANILLA;}
    private void editor(HudConfig c){var mc=Minecraft.getInstance();int tick=mc.player==null?(int)(System.nanoTime()/50_000_000):mc.player.tickCount;if(editorConfig!=c||editorTick!=tick){editorConfig=c;editorTick=tick;editorOptions.clear();editorPlacements.clear();}}
    private NativePanelOptions options(HudConfig c,VanillaPart p){if(c==effectiveConfig&&options.containsKey(p))return options.get(p);editor(c);return editorOptions.computeIfAbsent(p,k->NativePanelOptions.read(c,p));}
    private VanillaOptions placement(HudConfig c,VanillaPart p){if(c==effectiveConfig&&placements.containsKey(p))return placements.get(p);editor(c);return editorPlacements.computeIfAbsent(p,k->VanillaOptions.read(c,p));}
    private static final Map<Integer,List<Boss>> DEMO_BOSSES=new HashMap<>();
    private static List<Boss> demoBosses(int count){return DEMO_BOSSES.computeIfAbsent(count,NativePanels::createDemoBosses);}
    private static List<Boss> createDemoBosses(int count){var list=new ArrayList<Boss>();for(int i=0;i<count;i++)list.add(new Boss(new UUID(0,i+1),Component.translatable("hudinfo.demo.panel.boss",Component.translatable(List.of("entity.minecraft.ender_dragon","entity.minecraft.wither","entity.minecraft.guardian","event.minecraft.raid","hudinfo.demo.panel.ancient").get(i))),.83f-i*.13f,BossEvent.BossBarColor.values()[i%7],BossEvent.BossBarOverlay.values()[i%5]));return List.copyOf(list);}
    private static Sidebar demoBoard;private static long demoSecond=-1;
    private static Sidebar demoSidebar(){long second=System.currentTimeMillis()/1000;if(demoSecond!=second){demoSecond=second;demoBoard=createDemoSidebar();}return demoBoard;}
    private static Sidebar createDemoSidebar(){return new Sidebar("demo",Component.translatable("hudinfo.demo.panel.boss","ArchUI"),List.of(new Score("a",Component.translatable("hudinfo.demo.panel.league").withStyle(net.minecraft.ChatFormatting.GREEN),Component.literal("1,250").withStyle(net.minecraft.ChatFormatting.GOLD),1250),new Score("b",Component.translatable("hudinfo.demo.panel.long"),Component.literal("42"),42),new Score("c",Component.translatable("hudinfo.demo.panel.score",System.currentTimeMillis()/1000%10),Component.literal(Long.toString(System.currentTimeMillis()/1000%10)),1)));}
    public Plan plan(VanillaPart p,HudConfig c,int w,int h,boolean demo){
        if(p.contextual()){var b=context.bounds(p,c,w,h,demo);return new Plan(b,(int)b.width(),(int)b.height(),0,0,List.of());}if(p.tab()){var b=tabs.bounds(p,c,w,h,demo);return new Plan(b,(int)b.width(),(int)b.height(),0,0,List.of());}
        if(p.message()){var plan=messages.plan(p,c,w,h,demo);return new Plan(plan.bounds(),plan.width(),plan.height(),plan.width(),plan.height(),List.of());}
        var o=options(c,p);var v=placement(c,p);var bs=demo&&p==VanillaPart.BOSS_BAR?demoBosses(o.integer("demoBosses")):bosses;var sb=demo?demoSidebar():sidebar;
        Object data=p==VanillaPart.BOSS_BAR?(demo?bs.stream().map(Boss::name).toList():bossNames):sb;
        // The lower-priority panel follows the current bounds of its peer.
        // Include the measured rectangle, never its live progress or objective.
        HudGeometry.Bounds upper=null;
        if(!v.positioned()&&v.enabled()&&o.style()!=NativePanelOptions.Style.VANILLA){
            var other=p==VanillaPart.BOSS_BAR?VanillaPart.SCOREBOARD:VanillaPart.BOSS_BAR;
            var peer=placement(c,other);
            if((demo||present(other))&&peer.enabled()&&peer.visible()&&!peer.positioned()){
                var style=options(c,other);
                if(style.style()!=NativePanelOptions.Style.VANILLA&&o.integer("priority")<style.integer("priority"))
                    upper=plan(other,c,w,h,demo).bounds();
            }
        }
        Object key=List.of(w,h,demo,data==null?"absent":data,o,v,themes.resourceRevision(),upper==null?"none":upper);
        var cache=demo?demoPlans:plans;var cacheKeys=demo?demoKeys:keys;
        if(key.equals(cacheKeys.get(p)))return cache.get(p);
        if(o.style()==NativePanelOptions.Style.VANILLA||!v.enabled()){var source=nativeBoxFor(p,w,h,bs,sb);var b=VanillaGeometry.resolve(v.enabled()?v:VanillaOptions.DEFAULT,source,w,h);var nativePlan=new Plan(b,(int)source.width(),(int)source.height(),182,19,List.of());cache.put(p,nativePlan);cacheKeys.put(p,key);builds++;return nativePlan;}
        var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);int pad=o.integer("padding"),width=o.integer("panelWidth"),gap=o.integer("gap"),line=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font))*o.number("textScale"));
        int count=p==VanillaPart.BOSS_BAR?Math.max(1,bs.size()):1,cellHeight;var lines=new ArrayList<List<net.minecraft.util.FormattedCharSequence>>();
        var scoreWidths=new ArrayList<Integer>();
  if(p==VanillaPart.BOSS_BAR){
   int inner=width-2*pad;
   int labelWidth=bossNameWidth(o,inner);
   for(var boss:bs)lines.add(font.split(boss.name(),Math.max(1,(int)(labelWidth/o.number("textScale")))));
   int titleLines=lines.stream().mapToInt(List::size).max().orElse(1);
   int bar=barHeight(o);
   int title=o.flag("showTitle")?titleLines*line+(bar==0?0:2):0;
   int percent=o.flag("showPercent")&&labelWidth==inner?line+1:0;
   cellHeight=pad*2+title+bar+percent;
  }else{
   double scale=o.number("textScale");
   int rowGap=o.style()==NativePanelOptions.Style.COMPACT?0:gap;
   if(sb!=null&&o.flag("autoWidth")){
    int titleWidth=o.flag("showTitle")?font.width(boardTitle(sb,o)):0;
    int widest=sb.rows().stream().mapToInt(r->font.width(r.name())+
            (o.flag("showScores")&&font.width(r.value())>0?font.width(r.value())+8:0)).max().orElse(40);
    width=Math.min(width,Math.max(80,(int)Math.ceil(Math.max(titleWidth,widest)*scale)+2*pad+4));
   }
   if(sb!=null)for(var row:sb.rows()){
    int score=scoreWidth(o,row,width-2*pad);
    scoreWidths.add(score);
    int available=Math.max(1,(int)((width-2*pad-score-(score>0?4:0))/scale));
    var name=o.text("longText").equals("WRAP")?font.split(row.name(),available):List.of(fit(row.name(),available));
    lines.add(name.isEmpty()?List.of(net.minecraft.util.FormattedCharSequence.EMPTY):name);
   }
   cellHeight=pad*2+(o.flag("showTitle")?line+(lines.isEmpty()?0:gap):0)
       +lines.stream().mapToInt(l->l.size()*line).sum()+Math.max(0,lines.size()-1)*rowGap;
  }
  cellHeight=Math.max(12,cellHeight);int naturalW=p==VanillaPart.BOSS_BAR&&o.flag("horizontal")?count*width+(count-1)*gap:width;
        int naturalH=p==VanillaPart.BOSS_BAR&&!o.flag("horizontal")?count*cellHeight+(count-1)*gap:cellHeight;
        double maxH=p==VanillaPart.SCOREBOARD?Math.min(h*o.number("maxHeight"),Math.max(24,h*.7-52)):h*.30;
        double scale=Math.min(v.scale(),Math.min((w-8.)/naturalW,Math.min((h-8.)/naturalH,maxH/naturalH)));
        double x=p==VanillaPart.BOSS_BAR?(w-naturalW*scale)/2:w-naturalW*scale-4,y=p==VanillaPart.BOSS_BAR?4:h*.30;
        if(v.positioned()){
            // Studio stores offsets against the whole GUI. Apply the fitted scale
            // to the anchor first, then clamp the origin, never shrink on drag.
            scale=Math.min(scale,Math.max(1,h-56.)/naturalH);
            var manual=v.layout();
            manual.scale=scale;
            var b=HudGeometry.resolve(manual,new HudGeometry.Size(naturalW,naturalH),w,h);
            x=b.x();
            y=Math.min(b.y(),h-52-naturalH*scale);
        }else{
            if(upper!=null&&x<upper.x()+upper.width()&&x+naturalW*scale>upper.x()
                &&y<upper.y()+upper.height()&&y+naturalH*scale>upper.y())
                y=Math.min(h-naturalH*scale-4,upper.y()+upper.height()+4);
            if(y+naturalH*scale>h-52){
                scale=Math.min(scale,Math.max(8,h-52-y)/naturalH);
                // After making room vertically, keep the original horizontal anchor.
                x=p==VanillaPart.BOSS_BAR?(w-naturalW*scale)/2:w-naturalW*scale-4;
            }
        }
        var bounds=new HudGeometry.Bounds(Math.clamp(x,4,Math.max(4,w-naturalW*scale-4)),Math.clamp(y,4,Math.max(4,h-naturalH*scale-4)),naturalW*scale,naturalH*scale,scale);
        var result=new Plan(bounds,naturalW,naturalH,width,cellHeight,List.copyOf(lines),List.copyOf(scoreWidths));{cache.put(p,result);cacheKeys.put(p,key);builds++;}return result;
    }
    private static Object oValues(NativePanelOptions o,VanillaPart p){return NativePanelOptions.fields(p).stream().map(f->o.value(f.key())).toList();}
    public HudGeometry.Bounds liveBounds(VanillaPart p,int w,int h){if(p.contextual())return context.liveBounds(p,w,h);if(p.tab())return tabs.liveBounds(p,w,h);if(p.message())return messages.liveBounds(p,w,h);if(!present(p))return null;var c=effective();if(!placement(c,p).visible())return null;return plan(p,c,w,h,false).bounds();}
    public VanillaGeometry.NativeBox nativeBox(VanillaPart p,int w,int h){if(p.contextual())return context.nativeBox(p,w,h);if(p.tab()){var b=tabs.bounds(p,effective(),w,h,false);return new VanillaGeometry.NativeBox(b.x(),b.y(),b.width(),b.height());}if(p.message())return messages.nativeBox(p,w,h);
        var key=List.of(w,h,p==VanillaPart.BOSS_BAR?bossNames:sidebar==null?"absent":sidebar,themes.resourceRevision());if(key.equals(nativeBoxKeys.get(p)))return nativeBoxes.get(p);var box=nativeBoxFor(p,w,h,bosses,sidebar);nativeBoxes.put(p,box);nativeBoxKeys.put(p,key);return box;
    }
    private static VanillaGeometry.NativeBox nativeBoxFor(VanillaPart p,int w,int h,List<Boss> bosses,Sidebar sidebar){
        if(p==VanillaPart.BOSS_BAR){int count=Math.min(bosses.size(),Math.max(1,(int)Math.ceil((h/3.-12)/19)));int width=Math.max(182,bosses.stream().limit(count).mapToInt(b->dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).width(b.name())).max().orElse(182));return new VanillaGeometry.NativeBox((w-width)/2.,3,width,Math.max(14,(Math.max(1,count)-1)*19+14));}
        var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);int width=sidebar==null?160:Math.max(font.width(sidebar.title()),sidebar.rows().stream().mapToInt(r->font.width(r.name())+font.width(r.value())+6).max().orElse(0));int rows=sidebar==null?3:sidebar.rows().size();int height=(rows+1)*9+1;
        return new VanillaGeometry.NativeBox(Math.max(0,w-width-5),Math.max(0,h/2+(rows*9)/3-rows*9-10),Math.max(1,width+4),Math.max(1,height));
    }
    public boolean render(VanillaPart p,GuiGraphicsExtractor target){
        var c=effective();if(!configured(p))return false;if(!present(p))return true;if(!placement(c,p).visible())return true;
        try{var state=new GuiRenderState();var g=new GuiGraphicsExtractor(Minecraft.getInstance(),state,0,0);g.pose().set(target.pose());var clip=target.scissorStack.peek();if(clip!=null)g.scissorStack.push(clip);
            draw(g,p,c,false);((StatusRenderTransaction)target.guiRenderState).hudinfo$append(state);rendered++;return true;
        }catch(RuntimeException|LinkageError ex){dev.hudinfo.HudInfoClient.LOG.error("Native panel fallback {}",p,ex);return false;}
    }
    private static int barHeight(NativePanelOptions o){
  return o.style()==NativePanelOptions.Style.NUMERIC?0:o.style()==NativePanelOptions.Style.COMPACT?Math.min(4,o.integer("panelHeight")):o.integer("panelHeight");
 }
 private static int bossNameWidth(NativePanelOptions o,int inner){
  if(!o.flag("showTitle")||!o.flag("showPercent")||!o.text("titlePosition").equals("INLINE"))return inner;
  int percent=(int)Math.ceil(NativeTypography.normalize(Minecraft.getInstance().font).width("100%")*o.number("textScale"))+4;
  return inner-percent>=Math.ceil(18*o.number("textScale"))?inner-percent:inner;
 }
 private static Component boardTitle(Sidebar board,NativePanelOptions o){
  return o.text("titleStyle").equals("BOLD")?board.title().copy().withStyle(net.minecraft.ChatFormatting.BOLD):board.title();
 }
 private static int scoreWidth(NativePanelOptions o,Score row,int inner){
  if(!o.flag("showScores"))return 0;
  var font=NativeTypography.normalize(Minecraft.getInstance().font);
  int pixels=(int)Math.ceil(font.width(row.value())*o.number("textScale"));
  if(pixels<=0)return 0;
  // Keep a readable name column even if the server supplies a paragraph as the number format.
  int reserve=Math.min((int)Math.ceil(font.width(row.name())*o.number("textScale")),Math.max(12,inner/3));
  return Math.min(pixels+4,Math.max(0,inner-reserve-4));
 }
 private static net.minecraft.util.FormattedCharSequence fit(Component text,int width){
  var font=NativeTypography.normalize(Minecraft.getInstance().font);
  if(font.width(text)<=width)return text.getVisualOrderText();
  int ellipsis=font.width("…");
  FormattedText clipped=width<=ellipsis?font.substrByWidth(text,Math.max(1,width)):
          FormattedText.composite(font.substrByWidth(text,width-ellipsis),Component.literal("…"));
  return net.minecraft.locale.Language.getInstance().getVisualOrder(clipped);
 }
 public void draw(GuiGraphicsExtractor g,VanillaPart p,HudConfig c,boolean demo){if(p.contextual()){context.draw(g,p,c,demo);return;}if(p.tab()){if(p==VanillaPart.PLAYER_LIST)tabs.draw(g,c,demo);return;}if(p.message()){messages.draw(g,p,c,demo,0);return;}
        if(!demo&&!present(p))return;var o=options(c,p);var v=placement(c,p);if(v.enabled()&&!v.visible())return;
        if(!demo&&(o.style()==NativePanelOptions.Style.VANILLA||!v.enabled()||!c.enabled)){var source=nativeBox(p,g.guiWidth(),g.guiHeight());var target=VanillaGeometry.resolve(v.enabled()?v:VanillaOptions.DEFAULT,source,g.guiWidth(),g.guiHeight());g.pose().pushMatrix();try{g.pose().translate((float)target.x(),(float)target.y()).scale((float)target.scale()).translate((float)-source.x(),(float)-source.y());if(p==VanillaPart.BOSS_BAR)Minecraft.getInstance().gui.hud.getBossOverlay().extractRenderState(g);else if(sidebar.identity() instanceof Objective objective)((SidebarRenderAccess)Minecraft.getInstance().gui.hud).hudinfo$sidebar(g,objective);}finally{g.pose().popMatrix();}return;}
        var plan=plan(p,c,g.guiWidth(),g.guiHeight(),demo);var b=plan.bounds();var bs=demo&&p==VanillaPart.BOSS_BAR?demoBosses(o.integer("demoBosses")):bosses;var sb=demo?demoSidebar():sidebar;
        g.pose().pushMatrix();try{g.pose().translate((float)b.x(),(float)b.y()).scale((float)b.scale());
            if(o.style()==NativePanelOptions.Style.VANILLA||!v.enabled()){drawNativeDemo(g,p,bs,sb,plan);return;}
            if(p==VanillaPart.BOSS_BAR){int i=0;for(var boss:bs){int x=o.flag("horizontal")?i*(plan.cellWidth()+o.integer("gap")):0,y=o.flag("horizontal")?0:i*(plan.cellHeight()+o.integer("gap"));boss(g,boss,o,x,y,plan.cellWidth(),plan.cellHeight(),plan.names().get(i));i++;}}
            else if(sb!=null)scoreboard(g,sb,o,plan);
        }finally{g.pose().popMatrix();}
    }
    private static void drawNativeDemo(GuiGraphicsExtractor g,VanillaPart p,List<Boss> bosses,Sidebar sidebar,Plan plan){
        var font=Minecraft.getInstance().font;
        if(p==VanillaPart.BOSS_BAR){int y=0;for(var boss:bosses){if(y+14>plan.height())break;int x=(plan.width()-182)/2;String name=boss.color().name().toLowerCase(Locale.ROOT);g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("boss_bar/"+name+"_background"),x,y+9,182,5);int fill=(int)(Math.clamp(boss.progress(),0,1)*182);if(fill>0)g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("boss_bar/"+name+"_progress"),182,5,0,0,x,y+9,fill,5);
            if(boss.overlay()!=BossEvent.BossBarOverlay.PROGRESS){String overlay=boss.overlay().name().toLowerCase(Locale.ROOT);g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("boss_bar/"+overlay+"_background"),x,y+9,182,5);if(fill>0)g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("boss_bar/"+overlay+"_progress"),182,5,0,0,x,y+9,fill,5);}g.text(font,boss.name(),(plan.width()-font.width(boss.name()))/2,y,0xFFFFFFFF);y+=19;}}
        else if(sidebar!=null){g.fill(0,0,plan.width(),10,0x66000000);g.fill(0,10,plan.width(),plan.height(),0x4D000000);g.text(font,sidebar.title(),(plan.width()-font.width(sidebar.title()))/2,1,0xFFFFFFFF,false);int y=11;for(var row:sidebar.rows()){g.text(font,row.name(),2,y,0xFFFFFFFF,false);g.text(font,row.value(),plan.width()-font.width(row.value())-2,y,0xFFFFFFFF,false);y+=9;}}
    }
    private static void frame(GuiGraphicsExtractor g,NativePanelOptions o,int x,int y,int w,int h){if(o.flag("showBackground"))g.fill(x,y,x+w,y+h,ThemeStyle.argb(o.text("panelBackground"),o.number("opacity")*o.number("backgroundOpacity")));if(o.flag("showBorder"))HudPainter.outline(g,x,y,w,h,o.color("panelBorder"));}
    private static int bossColor(BossEvent.BossBarColor c){return switch(c){case PINK->0xFFEF75CF;case BLUE->0xFF5887EF;case RED->0xFFE75C62;case GREEN->0xFF6DD560;case YELLOW->0xFFF4D35C;case PURPLE->0xFFB174EB;case WHITE->0xFFFFFFFF;};}
    private static void text(GuiGraphicsExtractor g,Component text,NativePanelOptions o,int x,int y,int w,int color){var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);double scale=o.number("textScale");var cut=fit(text,Math.max(1,(int)(w/scale)));int size=(int)(font.width(cut)*scale);int dx=o.text("textAlign").equals("CENTER")?(w-size)/2:o.text("textAlign").equals("END")?w-size:0;
        g.pose().pushMatrix();try{g.pose().translate(x+dx,y).scale((float)scale);g.text(font,cut,0,0,color,false);}finally{g.pose().popMatrix();}}
    private static void boss(GuiGraphicsExtractor g,Boss boss,NativePanelOptions o,int x,int y,int w,int h,List<net.minecraft.util.FormattedCharSequence> title){
        frame(g,o,x,y,w,h);if(o.style()==NativePanelOptions.Style.HYBRID)g.fill(x+1,y+1,x+w-1,y+3,o.color("panelBorder"));int pad=o.integer("padding"),line=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font))*o.number("textScale")),inner=w-2*pad;
        int bh=barHeight(o),titleWidth=bossNameWidth(o,inner);
        boolean below=o.text("titlePosition").equals("BELOW");
        int by=y+pad+(o.flag("showTitle")&&!below?title.size()*line+2:0);
        if(bh>0){g.fill(x+pad,by,x+pad+inner,by+bh,ThemeStyle.argb(o.text("panelBackground"),o.number("opacity")));
            float f=Math.clamp(boss.progress(),0,1);int amount=Math.round(inner*f);int color=o.flag("nativeColor")?ThemeStyle.argb(String.format(java.util.Locale.ROOT,"%06X",bossColor(boss.color())&0xFFFFFF),o.number("opacity")):o.color("fillColor");
            int from=o.flag("reverse")?inner-amount:0,to=o.flag("reverse")?inner:amount;g.fill(x+pad+from,by,x+pad+to,by+bh,color);
            int segments=switch(boss.overlay()){case PROGRESS->0;case NOTCHED_6->6;case NOTCHED_10->10;case NOTCHED_12->12;case NOTCHED_20->20;};if(o.style()==NativePanelOptions.Style.SEGMENTED&&segments==0)segments=10;
            for(int n=1;n<segments;n++){int sx=x+pad+inner*n/segments;g.fill(sx,by,sx+1,by+bh,o.color("panelBackground"));}
        }
        if(o.flag("showTitle")){int ty=below&&bh>0?by+bh+2:y+pad;for(var part:title){g.pose().pushMatrix();try{int tw=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).width(part)*o.number("textScale"));int align=o.text("textAlign").equals("CENTER")?(titleWidth-tw)/2:o.text("textAlign").equals("END")?titleWidth-tw:0;g.pose().translate(x+pad+align,ty).scale((float)o.number("textScale"));g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),part,0,0,o.color("textColor"),false);}finally{g.pose().popMatrix();}ty+=line;}}
        if(o.flag("showPercent")){
            boolean inline=titleWidth<inner;
            int percent=inline?inner-titleWidth-4:inner;
            text(g,Component.literal(Math.round(boss.progress()*100)+"%"),o,
                 inline?x+w-pad-percent:x+pad,inline?y+pad:y+h-line-pad,percent,o.color("textColor"));
        }
    }
    private static void scoreboard(GuiGraphicsExtractor g,Sidebar board,NativePanelOptions o,Plan plan){
        frame(g,o,0,0,plan.width(),plan.height());int pad=o.integer("padding"),y=pad,line=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font))*o.number("textScale")),gap=o.integer("gap");
        if(o.flag("showTitle")){Component title=boardTitle(board,o);text(g,title,o,pad,y,plan.width()-pad*2,o.text("titleStyle").equals("ACCENT")?o.color("titleColor"):o.color("textColor"));y+=line+gap;}
        if(o.style()==NativePanelOptions.Style.HYBRID&&o.flag("showTitle"))g.fill(pad,y-2,plan.width()-pad,y-1,o.color("panelBorder"));
        if(o.style()==NativePanelOptions.Style.COMPACT)gap=0;
        int index=0;for(var row:board.rows()){
            var lines=plan.names().get(index);int scoreWidth=plan.scoreWidths().get(index++);
            for(var part:lines){g.pose().pushMatrix();try{g.pose().translate(pad,y).scale((float)o.number("textScale"));g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),part,0,0,o.color("textColor"),false);}finally{g.pose().popMatrix();}y+=line;}
            if(scoreWidth>0){int sy=y-lines.size()*line;if(o.text("scoreStyle").equals("PILL"))g.fill(plan.width()-pad-scoreWidth,sy-1,plan.width()-pad,sy+line,o.color("panelBorder"));
                // Keep the native NumberFormat component, including blank/fixed/styled formats.
                text(g,row.value(),o,plan.width()-pad-scoreWidth,sy,scoreWidth,o.text("scoreStyle").equals("NATIVE")?o.color("textColor"):o.color("titleColor"));}y+=gap;
        }
    }
}
