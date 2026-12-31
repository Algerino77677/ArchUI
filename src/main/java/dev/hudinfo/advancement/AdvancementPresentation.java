package dev.hudinfo.advancement;
import dev.hudinfo.*;import dev.hudinfo.config.*;import dev.hudinfo.menu.*;import dev.hudinfo.mixin.*;import dev.hudinfo.theme.*;import java.util.*;import java.lang.ref.WeakReference;import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.gui.screens.advancements.*;import net.minecraft.client.gui.components.*;import net.minecraft.client.input.*;import net.minecraft.advancements.*;import net.minecraft.network.chat.Component;import net.minecraft.world.item.*;import net.minecraft.resources.Identifier;import net.fabricmc.fabric.api.client.screen.v1.*;import com.mojang.blaze3d.platform.InputConstants;
/** Presentation over original native tabs/widgets. Search never builds an alternative tree. */
public final class AdvancementPresentation{
 private static WeakReference<Binding> current=new WeakReference<>(null);private static final Map<Identifier,ItemStack> icons=new LinkedHashMap<>();private static final Map<String,Card> cards=new LinkedHashMap<>();private static long builds;
 public static long builds(){return builds;}public static void clear(){cards.clear();icons.clear();treePlan=null;treeKey="";}
 public static MenuOptions options(String id){var a=HudInfoClient.instance();return a.themes().menu(a.hudPreview().effective(a.configs()).config(),id);}
 public static Binding binding(){var b=current.get();return b!=null&&b.screen.get()==Minecraft.getInstance().gui.screen()?b:null;}
 public static MenuOptions nativeOptions(){var b=binding();return b!=null&&b.wasActive?b.options:null;}
 public static void attach(Screen screen){if(screen.getClass()!=AdvancementsScreen.class)return;var b=new Binding((AdvancementsScreen)screen);current=new WeakReference<>(b);Screens.getWidgets(screen).add(b.search);Screens.getWidgets(screen).add(b.filter);Screens.getWidgets(screen).add(b.result);Screens.getWidgets(screen).add(b.pin);Screens.getWidgets(screen).add(b.expand);b.refresh();ScreenEvents.afterForeground(screen).register((s,g,x,y,d)->b.overlay(g,x,y));ScreenEvents.remove(screen).register(s->b.close());}
 public record Plan(double x,double y,double sx,double sy,int nx,int ny){public double ix(double x){return nx+(x-this.x)/sx;}public double iy(double y){return ny+(y-this.y)/sy;}public double px(double x){return this.x+(x-nx)*sx;}public double py(double y){return this.y+(y-ny)*sy;}public void push(GuiGraphicsExtractor g){g.pose().pushMatrix();g.pose().translate((float)x,(float)y).scale((float)sx,(float)sy).translate(-nx,-ny);}}
 public static final class Binding{
  private final WeakReference<AdvancementsScreen> screen;private final Set<Object> children=Collections.newSetFromMap(new IdentityHashMap<>());private final EditBox search;private final Button filter,result,pin,expand;private MenuOptions options;private Plan plan;private boolean expanded,foreign,wasActive,initialized;private int index;private String query="",filterValue="ALL";private List<AdvancementData.View> results=List.of();private AdvancementHolder selected;private long seen=-1;private String language="";private int fingerprint;private double pointerX=Double.NaN,pointerY=Double.NaN;
  Binding(AdvancementsScreen s){screen=new WeakReference<>(s);children.addAll(s.children());search=new EditBox(Minecraft.getInstance().font,8,28,160,16,AdvancementData.text("search"));search.setHint(AdvancementData.text("search"));search.setMaxLength(128);search.setResponder(v->{query=v;index=0;reindex();});filter=Button.builder(AdvancementData.text("filter"),b->{var all=List.of("ALL","COMPLETE","INCOMPLETE","CURRENT_TAB","TASK","GOAL","CHALLENGE");filterValue=all.get((all.indexOf(filterValue)+1)%all.size());index=0;reindex();}).bounds(170,28,100,16).build();result=Button.builder(AdvancementData.text("results",0),b->{if(!results.isEmpty()){choose(results.get(index%results.size()).holder());index=(index+1)%results.size();}}).bounds(8,48,262,16).build();pin=new PinButton();pin.setTooltip(Tooltip.create(AdvancementData.text("pin")));expand=Button.builder(AdvancementData.text("open_search"),b->{expanded=!expanded;refresh();s.setFocused(expanded?search:b);}).bounds(8,28,66,16).build();expand.setTooltip(Tooltip.create(AdvancementData.text("search")));children.addAll(List.of(search,filter,result,pin,expand));}
  public boolean dragging;public boolean treeHit(double x,double y){return x>=plan.x()-32*plan.sx()&&x<plan.x()+284*plan.sx()&&y>=plan.y()-32*plan.sy()&&y<plan.y()+172*plan.sy();}
  public boolean active(){return wasActive;}public String status(){return foreign?"FOREIGN_OWNER":wasActive?"CUSTOM":"VANILLA";}public Plan plan(){return plan;}
  public List<AdvancementData.View> results(){reindexIfNeeded();return results;}public EditBox search(){return search;}public Button pin(){return pin;}
  public void refresh(){var s=screen.get();if(s==null)return;var cfg=HudInfoClient.instance().hudPreview().effective(HudInfoClient.instance().configs()).config();options=options("advancements_screen");if(!initialized){filterValue=options.text("advFilter");initialized=true;}boolean changed=s.children().stream().anyMatch(c->!children.contains(c));if(changed&&!foreign){foreign=true;wasActive=false;s.onAdvancementsUpdated();}boolean enable=cfg.enabled&&cfg.module("advancements_screen").enabled&&!foreign;boolean custom=enable&&options.custom();var a=(AdvancementScreenAccess)s;int nx=(s.width-252)/2,ny=(s.height-140)/2;double sx=custom?options.number("advWidth")/252*options.number("advScale")*options.placement.scale:1,sy=custom?options.number("advHeight")/140*options.number("advScale"):1;double fit=Math.min(1,Math.min((s.width-76)/Math.max(1,252*sx),(s.height-144)/Math.max(1,140*sy)));if(custom){sx*=Math.max(.25,fit);sy*=Math.max(.25,fit);}var l=options.placement;double x=custom?36+(s.width-72-252*sx)*l.anchor.x+l.x*s.width:nx,y=custom?96+(s.height-140-140*sy)*l.anchor.y+l.y*s.height:ny;x=Math.clamp(x,34,Math.max(34,s.width-252*sx-34));y=Math.clamp(y,76,Math.max(76,s.height-140*sy-40));plan=new Plan(custom?x:nx,custom?y:ny,sx,sy,nx,ny);wasActive=custom;
   int hash=Objects.hash(options.value("cardWidth"),options.value("cardHeight"),options.value("cardScale"),custom);if(fingerprint!=hash){fingerprint=hash;s.onAdvancementsUpdated();}fingerprint=hash;
  layoutSearch(s, a, enable && options.flag("advSearch"));
   reindexIfNeeded();var tab=a.hudinfo$selected();double mx=Minecraft.getInstance().mouseHandler.getScaledXPos(Minecraft.getInstance().getWindow()),my=Minecraft.getInstance().mouseHandler.getScaledYPos(Minecraft.getInstance().getWindow());boolean moved=mx!=pointerX||my!=pointerY;pointerX=mx;pointerY=my;if(tab!=null&&moved&&!(pin.visible&&pin.isMouseOver(mx,my))){var t=(AdvancementTabAccess)tab;int hx=(int)plan.ix(mx)-a.hudinfo$left()-9,hy=(int)plan.iy(my)-a.hudinfo$top()-18;if(hx>=0&&hx<234&&hy>=0&&hy<113)for(var w:t.hudinfo$widgets().values())if(w.isMouseOver((int)Math.floor(t.hudinfo$x()),(int)Math.floor(t.hudinfo$y()),hx,hy)&&AdvancementData.view(w.getAdvancement())!=null){selected=w.getAdvancement();break;}}var node=selected==null?null:a.hudinfo$data().tree().get(selected);var widget=node==null?null:s.getAdvancementWidget(node);var view=AdvancementData.view(selected);pin.visible=pin.active=enable&&view!=null&&widget!=null&&tab!=null&&tab.getWidget(selected)==widget;if(pin.visible){var t=(AdvancementTabAccess)tab;int px=(int)plan.px(a.hudinfo$left()+9+Math.floor(t.hudinfo$x())+widget.getX()+24),py=(int)plan.py(a.hudinfo$top()+18+Math.floor(t.hudinfo$y())+widget.getY());positionPin(s,px,py,mx,my);pin.setMessage(Objects.equals(AdvancementData.pinnedId(),selected.id())?removeGoal:addGoal);}}
  private void reindexIfNeeded(){var s=screen.get();if(s==null)return;String lang=Minecraft.getInstance().options.languageCode;var tab=((AdvancementScreenAccess)s).hudinfo$selected();int stamp=Objects.hash(AdvancementData.revision(),lang,tab==null?null:tab.getRootAdvancement());if(seen!=stamp){seen=stamp;language=lang;reindex();}}
  private AdvancementHolder pinTarget;
    private int pinAnchorX, pinAnchorY;
    private void positionPin(AdvancementsScreen screen,int x,int y,double mouseX,double mouseY) {
        int right = Math.clamp(x,8,screen.width-22);
        int top = Math.clamp(y,76,screen.height-54);
        var toasts = dev.hudinfo.notification.NativeNotifications.reservations(screen.width);
        if (pinTarget == selected && x == pinAnchorX && y == pinAnchorY && pin.isMouseOver(mouseX,mouseY)
                && !covered(pin.getX(),pin.getY(),toasts)) return;
        pinTarget = selected;
        pinAnchorX = x;
        pinAnchorY = y;
        if (covered(right,top,toasts)) {
            int left = Math.clamp(x-(int)Math.round(24*plan.sx())-14,8,screen.width-22);
            int below = Math.clamp(y+(int)Math.round(26*plan.sy()),76,screen.height-54);
            if (!covered(left,top,toasts)) right = left;
            else if (!covered(right,below,toasts)) top = below;
            else if (!covered(left,below,toasts)) { right=left; top=below; }
        }
        pin.setPosition(right,top);
    }
    private static boolean covered(int x,int y,List<dev.hudinfo.notification.NativeNotifications.Box> toasts) {
        for (var box : toasts)
            if (x < box.x()+box.width() && x+14 > box.x() && y < box.y()+box.height() && y+14 > box.y()) return true;
        return false;
    }
    private final Component openCaption = AdvancementData.text("open_search");
    private final Component closeCaption = Component.literal("×");
    private boolean wasExpanded;

    // Keep the controls clear of the vanilla title, tabs, tree and Done button even at 320 x 240.
    private void layoutSearch(AdvancementsScreen s, AdvancementScreenAccess data, boolean enabled) {
        boolean compact = s.width < 500;
        boolean full = enabled && (!compact || expanded);
        expand.visible = expand.active = enabled && compact;
        if (wasExpanded != expanded) {
            wasExpanded = expanded;
            expand.setMessage(expanded ? closeCaption : openCaption);
            expand.setTooltip(Tooltip.create(AdvancementData.text(expanded ? "close_search" : "search")));
        }
        expand.setPosition(6, 5);
        expand.setWidth(expanded ? 18 : 66);
        search.visible = search.active = filter.visible = filter.active = full;
        result.visible = result.active = full && (!query.isBlank() || !filterValue.equals("ALL"));
        if (!full) return;

        boolean header = compact || plan.y() - 32 * plan.sy() < 68;
        int x = compact ? 28 : 8;
        if (header) {
            int side = Math.max(84, (s.width - Minecraft.getInstance().font.width(s.getTitle())) / 2 - 12);
            int filterWidth = Math.min(160, side - 8);
            search.setPosition(x, 5);
            search.setWidth(Math.max(48, side - x));
            filter.setPosition(s.width - filterWidth - 8, 5);
            filter.setWidth(filterWidth);
        } else {
            search.setPosition(8, 28);
            search.setWidth(s.width - 180);
            filter.setPosition(s.width - 168, 28);
            filter.setWidth(160);
        }
        int y = header ? 26 : 48;
        if (y + 18 > plan.y() - 32 * plan.sy()) {
            // Below the frame there is a clear row before Done unless the tree has bottom tabs.
            if (data.hudinfo$tabs().size() > 8 || s.height - 48 < plan.y() + 140 * plan.sy()) {
                result.setPosition(6, s.height - 24);
                result.setWidth(Math.max(42, (s.width - 200) / 2 - 12));
                return;
            }
            y = s.height - 46;
        }
        result.setPosition(8, y);
        result.setWidth(s.width - 16);
    }
    public int toolbarBottom() {
        if (result.visible && result.getY() <= 48) return result.getBottom();
        return search.visible ? search.getBottom() : expand.visible ? expand.getBottom() : 0;
    }
    public boolean toolbarHit(double x, double y) {
        return (search.visible && search.isMouseOver(x, y)) || (filter.visible && filter.isMouseOver(x, y))
            || (result.visible && result.isMouseOver(x, y)) || (expand.visible && expand.isMouseOver(x, y));
    }
    private void reindex(){var s=screen.get();if(s==null)return;var access=(AdvancementScreenAccess)s;var list=new ArrayList<AdvancementData.View>();String q=query.toLowerCase(Locale.ROOT);for(var tab:access.hudinfo$tabs().values())for(var w:((AdvancementTabAccess)tab).hudinfo$widgets().values()){var v=AdvancementData.view(w.getAdvancement());if(v==null)continue;if(filterValue.equals("COMPLETE")&&!v.done()||filterValue.equals("INCOMPLETE")&&v.done()||filterValue.equals("CURRENT_TAB")&&tab!=access.hudinfo$selected()||Set.of("TASK","GOAL","CHALLENGE").contains(filterValue)&&!v.display().type().name().equals(filterValue))continue;if((v.display().title().getString()+" "+v.display().description().getString()).toLowerCase(Locale.ROOT).contains(q))list.add(v);}results=List.copyOf(list);if(index>=results.size())index=0;filter.setMessage(AdvancementData.text("filter."+filterValue.toLowerCase(Locale.ROOT)));result.setMessage(results.isEmpty()?AdvancementData.text("results",0):AdvancementData.text("result",results.size(),results.get(index).display().title()));result.setTooltip(Minecraft.getInstance().font.width(result.getMessage())>result.getWidth()-10?Tooltip.create(result.getMessage()):null);}
  public void choose(AdvancementHolder holder){var s=screen.get();var data=AdvancementData.source();if(s==null||data==null||AdvancementData.view(holder)==null)return;var node=data.tree().get(holder);if(node==null)return;var root=node.root().holder();data.setSelectedTab(root,true);var a=(AdvancementScreenAccess)s;var tab=a.hudinfo$tabs().get(root);if(tab==null)return;var widget=tab.getWidget(holder);if(widget==null)return;var t=(AdvancementTabAccess)tab;t.hudinfo$x(117-widget.getX()-13);t.hudinfo$y(56-widget.getY()-13);t.hudinfo$centered(true);selected=holder;pointerX=Minecraft.getInstance().mouseHandler.getScaledXPos(Minecraft.getInstance().getWindow());pointerY=Minecraft.getInstance().mouseHandler.getScaledYPos(Minecraft.getInstance().getWindow());s.setFocused(pin);refresh();}
  private final Component addGoal = Component.literal("+"), removeGoal = Component.literal("−");
    private boolean foregroundPin;
    private final class PinButton extends Button.Plain {
        PinButton() {
            super(0, 0, 14, 14, addGoal, button -> {
                if (AdvancementData.view(selected) != null) AdvancementData.toggle(selected);
            }, DEFAULT_NARRATION);
        }
        // Screen draws its regular children before the advancement frame.
        @Override protected void extractContents(GuiGraphicsExtractor graphics, int mx, int my, float delta) {
            if (foregroundPin) super.extractContents(graphics, mx, my, delta);
        }
    }
    public void overlay(GuiGraphicsExtractor g,int mx,int my) {
        refresh();
        if (foreign || !pin.visible) return;
        foregroundPin = true;
        try { pin.extractRenderState(g,mx,my,0); }
        finally { foregroundPin = false; }
    }
  void close(){selected=null;results=List.of();children.clear();search.setValue("");}
 }
 public record Card(List<net.minecraft.util.FormattedCharSequence> lines,int height){}
 private static Card card(AdvancementData.View v,MenuOptions o,int width,String mode){var font=Minecraft.getInstance().font;String key=v.id()+"|"+v.known()+"|"+v.done()+"|"+v.percent()+"|"+v.display().hashCode()+"|"+v.completed().hashCode()+"|"+v.remaining().hashCode()+"|"+mode+"|"+width+"|"+Minecraft.getInstance().options.languageCode+"|"+HudInfoClient.instance().themes().resourceRevision()+"|"+o.flag("cardDescriptions")+o.flag("cardCriteria");var old=cards.get(key);if(old!=null)return old;var lines=new ArrayList<Component>();lines.add(v.display().title());if(mode.equals("DETAILED")&&o.flag("cardDescriptions"))lines.add(v.display().description());lines.add(v.done()?AdvancementData.text("complete"):v.known()?AdvancementData.text("progress",v.progress()==null?Component.literal(String.format(Locale.ROOT,"%.0f%%",v.percent()*100)):v.progress(),String.format(Locale.ROOT,"%.0f",v.percent()*100)):AdvancementData.text("unknown"));if(mode.equals("DETAILED")&&o.flag("cardCriteria")){for(String c:v.completed())lines.add(AdvancementData.text("criterion_done",c));for(String c:v.remaining())lines.add(AdvancementData.text("criterion_remaining",c));}var wrapped=lines.stream().flatMap(c->font.split(c,Math.max(40,width)).stream()).limit(40).toList();var result=new Card(wrapped,wrapped.size()*11);cards.put(key,result);while(cards.size()>256)cards.remove(cards.keySet().iterator().next());builds++;return result;}
 public static void node(GuiGraphicsExtractor g,AdvancementWidget widget,int x,int y){var o=nativeOptions();var v=AdvancementData.view(widget.getAdvancement());if(o==null||v==null)return;var b=binding();drawCard(g,v,x+widget.getX(),y+widget.getY(),o,b!=null&&Objects.equals(b.selected,widget.getAdvancement()));}
 private static void drawCard(GuiGraphicsExtractor g,AdvancementData.View v,int x,int y,MenuOptions o,boolean focus){if(o.opacity<=0)return;int w=(int)(o.number("cardWidth")*o.number("cardScale")),h=(int)(o.number("cardHeight")*o.number("cardScale"));int px=x+3,py=y;int pad=Math.min((int)o.number("cardPadding"),Math.max(1,(h-16)/2));String state=v.done()?"completedColor":v.display().type()==AdvancementType.GOAL?"goalColor":v.display().type()==AdvancementType.CHALLENGE?"challengeColor":"incompleteColor";int border=argb(o,focus?"focusColor":state);g.fill(px,py,px+w,py+h,argb(o,"cardBackground"));int thickness=focus?Math.max(1,(int)o.number("borderWidth")):(int)o.number("borderWidth");for(int i=0;i<thickness;i++)g.outline(px+i,py+i,w-2*i,h-2*i,i==0?border:argb(o,"cardBorder"));if(o.flag("cardIcons")){g.pose().pushMatrix();try{float scale=(float)Math.min(1,(h-2*pad)/16.);g.pose().translate(px+pad,py+pad).scale(scale);g.item(icon(v),0,0);}finally{g.pose().popMatrix();}}if(o.flag("cardTitles")&&w>=48){float ts=(float)o.number("textScale");g.pose().pushMatrix();try{g.pose().translate(px+22,py+pad).scale(ts);g.text(Minecraft.getInstance().font,Minecraft.getInstance().font.plainSubstrByWidth(v.display().title().getString(),(int)((w-23)/ts)),0,0,argb(o,"cardText"),o.flag("textShadow"));}finally{g.pose().popMatrix();}}if(v.percent()!=null){int size=(int)((w-4)*Math.clamp(v.percent(),0,1));g.fill(px+2,py+h-3,px+2+size,py+h-1,argb(o,v.done()?"completedColor":"incompleteColor"));}}
 public static void hover(GuiGraphicsExtractor g,AdvancementWidget widget,int mx,int my){var o=nativeOptions();var v=AdvancementData.view(widget.getAdvancement());if(o==null||v==null)return;var c=card(v,o,Math.min(260,Minecraft.getInstance().getWindow().getGuiScaledWidth()-24),o.text("cardMode"));g.setTooltipForNextFrame(Minecraft.getInstance().font,c.lines(),mx,my);}
 public static int argb(MenuOptions o,String key){return ((int)(o.number("panelOpacity")*o.opacity*255)<<24)|Integer.parseInt(o.text(key),16);}
 public static ItemStack icon(AdvancementData.View v){
     var hit=icons.get(v.id());
     if(hit!=null)return hit;
     var template=v.display().icon();
     var stack=new ItemStack(template.item(),template.count(),template.components());
     // Eviction inside computeIfAbsent mutates the same map during its mapping operation.
     if(icons.size()>=512)icons.remove(icons.keySet().iterator().next());
     icons.put(v.id(),stack);
     return stack;
 }
 public static void frame(GuiGraphicsExtractor g,AdvancementsScreen s,int mx,int my){var a=(AdvancementScreenAccess)s;var o=nativeOptions();int x=a.hudinfo$left(),y=a.hudinfo$top(),bg=argb(o,"background"),border=argb(o,"border");g.fill(x,y,x+252,y+18,bg);g.fill(x,y+131,x+252,y+140,bg);g.fill(x,y,x+9,y+140,bg);g.fill(x+243,y,x+252,y+140,bg);int n=(int)o.number("borderWidth");if(n>0){g.fill(x,y,x+252,y+n,border);g.fill(x,y+140-n,x+252,y+140,border);g.fill(x,y,x+n,y+140,border);g.fill(x+252-n,y,x+252,y+140,border);}g.text(Minecraft.getInstance().font,AdvancementData.text("title"),x+8,y+5,argb(o,"text"),o.flag("textShadow"));if(a.hudinfo$tabs().size()>1)for(var t:a.hudinfo$tabs().values()){int tx=x+t.getType().getX(t.getIndex()),ty=y+t.getType().getY(t.getIndex());g.fill(tx,ty,tx+t.getType().getWidth(),ty+t.getType().getHeight(),argb(o,t==a.hudinfo$selected()?"activeTabColor":"background"));t.extractIcon(g,x,y);}}
 public static int sampleHeight(MenuOptions o,boolean demo){var v=demo?AdvancementData.demo():AdvancementData.pinned();int pad=(int)o.number("padding");return v==null?28:Math.max(30,(int)Math.ceil(card(v,o,(int)((o.number("trackerWidth")-34-pad)/o.number("textScale")),o.text("trackerMode")).height()*o.number("textScale"))+2*pad+6);}
 public static void sample(HudPainter p,MenuOptions o,boolean demo,boolean tracker){if(!tracker){p.graphics().pose().pushMatrix();try{p.graphics().pose().scale((float)(o.number("advWidth")*o.number("advScale")/252),(float)(o.number("advHeight")*o.number("advScale")/140));treeSample(p,o,demo);}finally{p.graphics().pose().popMatrix();}return;}trackerSample(p,o,demo,true);}
 private static void trackerSample(HudPainter p,MenuOptions o,boolean demo,boolean tracker){var view=demo?AdvancementData.demo():tracker?AdvancementData.pinned():AdvancementData.available().stream().findFirst().orElse(null);if(view==null){p.text(AdvancementData.text("unavailable"),4,6,false);return;}int w=tracker?(int)o.number("trackerWidth"):252,h=tracker?sampleHeight(o,demo):140,pad=(int)o.number("padding");var g=p.graphics();int alpha=(int)(255*p.opacity()*o.number("panelOpacity"));g.fill(0,0,w,h,(alpha<<24)|Integer.parseInt(o.text("background"),16));int border=(alpha<<24)|Integer.parseInt(o.text("border"),16);for(int n=0;n<(int)o.number("borderWidth");n++)g.outline(n,n,w-2*n,h-2*n,border);String mode=tracker?o.text("trackerMode"):o.text("cardMode");float ts=(float)o.number("textScale");var card=card(view,o,(int)((w-34-pad)/ts),mode);if(o.flag("cardIcons"))p.item(icon(view),pad,pad);g.pose().pushMatrix();try{g.pose().translate(30,pad).scale(ts);int y=0;for(var line:card.lines()){g.text(Minecraft.getInstance().font,dev.hudinfo.notification.NativeNotifications.previewLine(o,line),0,y,((int)(255*p.opacity())<<24)|Integer.parseInt(o.text("text"),16),o.flag("textShadow"));y+=11;}}finally{g.pose().popMatrix();}if(view.percent()!=null){g.fill(pad,h-pad-3,w-pad,h-pad,(alpha<<24)|Integer.parseInt(o.text("border"),16));g.fill(pad,h-pad-3,pad+(int)((w-2*pad)*view.percent()),h-pad,(alpha<<24)|Integer.parseInt(o.text(tracker?"trackerProgressColor":"completedColor"),16));}if(!tracker&&demo){g.fill(32,70,192,71,argb(o,"lineColor"));for(int n=0;n<3;n++){int x=20+n*78;g.fill(x,58,x+32,84,argb(o,n==0?"completedColor":"incompleteColor"));g.item(new ItemStack(n==0?Items.OAK_LOG:n==1?Items.IRON_PICKAXE:Items.DIAMOND),x+7,62);}p.text(AdvancementData.text("demo_hidden"),6,96,false);}}
 private record Projection(AdvancementData.View view,net.minecraft.advancements.AdvancementNode node,int x,int y){}
 private record TreePlan(List<Projection> nodes,Map<AdvancementHolder,Projection> lookup,int minX,int minY,int width,int height){}
 private static String treeKey="";private static TreePlan treePlan;
 private static TreePlan projected(MenuOptions o){var source=AdvancementData.source();if(source==null)return null;var active=binding();var root=active==null?null:((AdvancementScreenAccess)active.screen.get()).hudinfo$selected();AdvancementHolder rootId=root==null?null:root.getRootAdvancement();var values=AdvancementData.available();if(rootId==null&&!values.isEmpty())rootId=source.tree().get(values.getFirst().holder()).root().holder();String key=AdvancementData.revision()+"|"+rootId+"|"+o.number("cardWidth")+"|"+o.number("cardHeight")+"|"+o.number("cardScale");if(key.equals(treeKey))return treePlan;var list=new ArrayList<Projection>();var lookup=new HashMap<AdvancementHolder,Projection>();int minX=0,minY=0,maxX=26,maxY=26;for(var v:values){var n=source.tree().get(v.holder());if(n==null||!n.root().holder().equals(rootId))continue;int x=(int)Math.floor(n.x()*(o.number("cardWidth")*o.number("cardScale")+8)),y=(int)Math.floor(n.y()*(o.number("cardHeight")*o.number("cardScale")+8));var p=new Projection(v,n,x,y);list.add(p);lookup.put(v.holder(),p);minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x+(int)(o.number("cardWidth")*o.number("cardScale"))+3);maxY=Math.max(maxY,y+(int)(o.number("cardHeight")*o.number("cardScale")));}treeKey=key;return treePlan=new TreePlan(List.copyOf(list),Map.copyOf(lookup),minX,minY,maxX-minX,maxY-minY);}
 private static void treeSample(HudPainter p,MenuOptions o,boolean demo){var g=p.graphics();g.fill(0,0,252,140,argb(o,"background"));int n=(int)o.number("borderWidth");for(int i=0;i<n;i++)g.outline(i,i,252-2*i,140-2*i,argb(o,"border"));g.text(Minecraft.getInstance().font,AdvancementData.text("title"),8,4,argb(o,"text"),o.flag("textShadow"));if(demo){g.fill(35,65,210,66,argb(o,"lineColor"));for(int i=0;i<3;i++)drawCard(g,AdvancementData.demo(),18+i*78,52,o,i==1);g.text(Minecraft.getInstance().font,AdvancementData.text("demo_hidden"),8,115,argb(o,"text"),false);return;}var plan=projected(o);if(plan==null||plan.nodes().isEmpty()){p.text(AdvancementData.text("unavailable"),8,25,false);return;}float fit=(float)Math.min(1,Math.min(234./Math.max(1,plan.width()),105./Math.max(1,plan.height())));g.pose().pushMatrix();try{g.pose().translate(9,24).scale(fit).translate(-plan.minX(),-plan.minY());for(var a:plan.nodes()){var parent=a.node().parent();var b=parent==null?null:plan.lookup().get(parent.holder());if(b!=null){g.horizontalLine(b.x()+13,a.x()+13,b.y()+13,argb(o,"lineColor"));g.verticalLine(a.x()+13,b.y()+13,a.y()+13,argb(o,"lineColor"));}}for(var a:plan.nodes())drawCard(g,a.view(),a.x(),a.y(),o,false);}finally{g.pose().popMatrix();}}
 private AdvancementPresentation(){}
}
