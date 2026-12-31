package dev.hudinfo.vanilla;

import dev.hudinfo.config.*;import dev.hudinfo.hud.*;import dev.hudinfo.mixin.*;import dev.hudinfo.theme.*;
import java.util.*;import net.minecraft.client.*;import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;import net.minecraft.network.chat.*;import net.minecraft.util.FormattedCharSequence;

/** Native message presentation inside VanillaHud. No text queue, countdown or server mutation. */
public final class NativeMessages {
 public record TextPlan(Component source,List<FormattedCharSequence> lines,int width,int height,double scale){}
 public record Plan(HudGeometry.Bounds bounds,int width,int height,TextPlan text){}
 private record Options(NativePanelOptions style,VanillaOptions placement){}
 private record Key(Object text,Options options,int width,int height,long resources){}
 private final ConfigStore configs;private final ThemeManager themes;private PreviewSession.Runtime preview;
 private long revision=-1,previewToken=-1,resources=-1,builds,draws;private HudConfig runtime,editor;private int editorTick=-1;
 private final EnumMap<VanillaPart,Options> options=new EnumMap<>(VanillaPart.class),editorOptions=new EnumMap<>(VanillaPart.class);
 private final Map<String,Key> keys=new HashMap<>();private final Map<String,Plan> plans=new HashMap<>();
 private static final List<VanillaPart> PARTS=List.of(VanillaPart.ACTION_BAR,VanillaPart.TITLES,VanillaPart.TITLE,VanillaPart.SUBTITLE);
 public NativeMessages(ConfigStore configs,ThemeManager themes){this.configs=configs;this.themes=themes;}
 public void previewRuntime(PreviewSession.Runtime p){preview=p;}public long builds(){return builds;}public long draws(){return draws;}
 public void clear(){keys.clear();plans.clear();options.clear();editorOptions.clear();runtime=null;editor=null;revision=-1;}
 private static HudMessageAccess nativeHud(){return (HudMessageAccess)Minecraft.getInstance().gui.hud;}
 public void tick(Minecraft mc){if(mc.level==null||!configs.current().enabled){clear();return;}if(!present(VanillaPart.ACTION_BAR))drop("action_bar");if(!present(VanillaPart.TITLES)){drop("titles");drop("title");drop("subtitle");}}
 private void drop(String id){keys.remove(id+":false");plans.remove(id+":false");}
 private HudConfig effective(){var e=preview==null?null:preview.effective(configs);long token=e==null?0:e.previewRevision();var c=token==0?configs.current():e.config();
  if(revision!=configs.nativeStatusRevision()||previewToken!=token||resources!=themes.resourceRevision()){revision=configs.nativeStatusRevision();previewToken=token;resources=themes.resourceRevision();options.clear();keys.clear();plans.clear();for(var p:PARTS)options.put(p,new Options(NativePanelOptions.read(c,p),VanillaOptions.read(c,p)));}runtime=c;return c;}
 private Options options(HudConfig c,VanillaPart p){if(c==runtime&&options.containsKey(p))return options.get(p);int tick=Minecraft.getInstance().gui.hud.getGuiTicks();if(editor!=c||editorTick!=tick){editor=c;editorTick=tick;editorOptions.clear();}return editorOptions.computeIfAbsent(p,k->new Options(NativePanelOptions.read(c,p),VanillaOptions.read(c,p)));}
 public boolean present(VanillaPart p){var mc=Minecraft.getInstance();if(mc.level==null)return false;var n=nativeHud();if(p==VanillaPart.ACTION_BAR)return n.hudinfo$actionWorld()==mc.level&&n.hudinfo$actionTime()>0&&n.hudinfo$actionText()!=null;
  return n.hudinfo$titleWorld()==mc.level&&n.hudinfo$titleTime()>0&&n.hudinfo$titleText()!=null&&(p!=VanillaPart.SUBTITLE||n.hudinfo$subtitleText()!=null);}
 private boolean requested(HudConfig c,VanillaPart p){var o=options(c,p);return o.placement.enabled()&&!o.style.text("panelStyle").equals("VANILLA");}
 public boolean configured(VanillaPart p){var c=effective();if(!c.enabled)return false;if(p==VanillaPart.ACTION_BAR)return requested(c,p);return requested(c,VanillaPart.TITLES)||options(c,VanillaPart.TITLE).placement.enabled()||options(c,VanillaPart.SUBTITLE).placement.enabled();}
 public static double slideOffset(double fade,double enter,boolean reduced,double available){return reduced?0:Math.min(Math.max(0,available),6*(1-Math.min(fade,enter)));}
 private static FormattedCharSequence recolor(FormattedCharSequence original,int color){return sink->original.accept((i,style,cp)->sink.accept(i,style.withColor(color),cp));}
 public static int alpha(boolean action,int left,int in,int stay,int out,float partial){float t=left-partial;int a=255;if(action)a=(int)(t*255/20f);else{if(left>out+stay)a=in==0?255:(int)((in+stay+out-t)*255/in);if(left<=out)a=out==0?0:(int)(t*255/out);}return Math.clamp(a,0,255);}
 private static final Component SHORT=Component.translatable("hudinfo.demo.action"),
      LONG=Component.translatable("hudinfo.demo.action_long",Component.translatable("item.minecraft.diamond_sword").withStyle(net.minecraft.ChatFormatting.AQUA)),
      TITLE=Component.translatable("hudinfo.demo.panel.boss","ArchUI"),
      SUB=Component.translatable("hudinfo.demo.panel.boss",Component.translatable("advancements.story.root.title")),
      LONG_SUB=Component.translatable("hudinfo.demo.subtitle").withStyle(net.minecraft.ChatFormatting.GOLD);
 private Component text(VanillaPart p,HudConfig c,boolean demo){if(!demo){var n=nativeHud();return p==VanillaPart.ACTION_BAR?n.hudinfo$actionText():p==VanillaPart.SUBTITLE?n.hudinfo$subtitleText():n.hudinfo$titleText();}if(p==VanillaPart.ACTION_BAR)return options(c,p).style.text("demoMessage").equals("LONG")?LONG:SHORT;if(p==VanillaPart.SUBTITLE){String mode=options(c,VanillaPart.TITLES).style.text("demoMessage");return mode.equals("TITLE_ONLY")?null:mode.equals("LONG_SUBTITLE")?LONG_SUB:SUB;}return TITLE;}
 private TextPlan textPlan(VanillaPart p,HudConfig c,int w,boolean demo){var o=options(c,p).style;var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);Component text=text(p,c,demo);if(text==null)text=Component.empty();double scale=o.number("textScale");double limit=o.number("maxWidth");if(p==VanillaPart.TITLE||p==VanillaPart.SUBTITLE)limit=Math.min(limit,options(c,VanillaPart.TITLES).style.number("maxWidth"));int max=Math.max(8,(int)(Math.min(w-12,limit)/scale)-o.integer("padding")*2);
  var lines=font.split(text,max);if(lines.isEmpty())lines=List.of(FormattedCharSequence.EMPTY);int tw=lines.stream().mapToInt(font::width).max().orElse(1);return new TextPlan(text,List.copyOf(lines),(int)Math.ceil(tw*scale)+o.integer("padding")*2,(int)Math.ceil(lines.size()*dev.hudinfo.theme.NativeTypography.lineHeight(font)*scale)+o.integer("padding")*2,scale);}
 public Plan plan(VanillaPart p,HudConfig c,int w,int h,boolean demo){var o=options(c,p);Component data=p==VanillaPart.TITLES?text(VanillaPart.TITLE,c,demo):text(p,c,demo);Object dependency=p==VanillaPart.TITLES?List.of(data==null?"":data,Optional.ofNullable(text(VanillaPart.SUBTITLE,c,demo)),options(c,VanillaPart.TITLE),options(c,VanillaPart.SUBTITLE)):data==null?"":data;
  if(p==VanillaPart.TITLE||p==VanillaPart.SUBTITLE)dependency=List.of(Optional.ofNullable(data),options(c,VanillaPart.TITLES),options(c,VanillaPart.TITLE),Optional.ofNullable(text(VanillaPart.TITLE,c,demo)),Optional.ofNullable(text(VanillaPart.SUBTITLE,c,demo)),options(c,VanillaPart.SUBTITLE));
  // A transient action bar can change the automatic title position without changing its text.
  boolean avoidBar=false;
  if(p!=VanillaPart.ACTION_BAR){
   var action=options(c,VanillaPart.ACTION_BAR);
   avoidBar=(demo||present(VanillaPart.ACTION_BAR))&&!action.placement.positioned()
           &&(!action.placement.enabled()||action.placement.visible())
           &&!options(c,VanillaPart.TITLES).placement.positioned();
   if(avoidBar)dependency=List.of(dependency,action,Optional.ofNullable(text(VanillaPart.ACTION_BAR,c,demo)));
  }
  var key=new Key(dependency,o,w,h,themes.resourceRevision());String id=p.id+":"+demo;if(key.equals(keys.get(id)))return plans.get(id);
  if(p==VanillaPart.TITLES){var title=textPlan(VanillaPart.TITLE,c,w,demo);var subtitle=text(VanillaPart.SUBTITLE,c,demo)==null?null:textPlan(VanillaPart.SUBTITLE,c,w,demo);int titleWidth=(int)Math.ceil(title.width*options(c,VanillaPart.TITLE).placement.scale()),titleHeight=(int)Math.ceil(title.height*options(c,VanillaPart.TITLE).placement.scale());int width=Math.max(titleWidth,subtitle==null?0:(int)Math.ceil(subtitle.width*options(c,VanillaPart.SUBTITLE).placement.scale())),height=titleHeight+(subtitle==null?0:o.style.integer("gap")+(int)Math.ceil(subtitle.height*options(c,VanillaPart.SUBTITLE).placement.scale()));title=new TextPlan(title.source,title.lines,titleWidth,titleHeight,title.scale);double scale=Math.min(o.placement.scale()*o.style.number("textScale"),Math.min((w-8.)/Math.max(1,width),(h*.65)/Math.max(1,height)));double y=h/2.-40;
   if(avoidBar){
    double boundary=requested(c,VanillaPart.ACTION_BAR)
       ?plan(VanillaPart.ACTION_BAR,c,w,h,demo).bounds.y()
       :h-72;
    double bottom=boundary-8;
    scale=Math.min(scale,Math.max(1,bottom-4)/Math.max(1,height));
    y=Math.min(y,bottom-height*scale);
   }
   var b=place(o.placement,width,height,w,h,(w-width*scale)/2,y,scale);var result=new Plan(b,width,height,title);keys.put(id,key);plans.put(id,result);builds++;return result;}
  var tp=textPlan(p,c,w,demo);HudGeometry.Bounds b;
  if(p==VanillaPart.ACTION_BAR){double scale=Math.min(o.placement.scale(),Math.min((w-8.)/Math.max(1,tp.width),(h*.35)/Math.max(1,tp.height)));b=o.style.text("panelStyle").equals("VANILLA")?VanillaGeometry.resolve(o.placement,nativeBox(p,w,h),w,h):place(o.placement,tp.width,tp.height,w,h,(w-tp.width*scale)/2,h-80-tp.height*scale,scale);}
  else{var parent=plan(VanillaPart.TITLES,c,w,h,demo);double x=parent.bounds.x()+(parent.width-tp.width*o.placement.scale())*parent.bounds.scale()/2+o.style.number("offsetX"),y=parent.bounds.y()+(p==VanillaPart.SUBTITLE?parent.text.height+options(c,VanillaPart.TITLES).style.integer("gap"):0)*parent.bounds.scale()+o.style.number("offsetY");b=place(o.placement,tp.width,tp.height,w,h,x,y,o.placement.positioned()?o.placement.scale():parent.bounds.scale()*o.placement.scale());}
  var result=new Plan(b,tp.width,tp.height,tp);keys.put(id,key);plans.put(id,result);builds++;return result;
 }
    private static HudGeometry.Bounds place(VanillaOptions v,int width,int height,int w,int h,double x,double y,double scale){
        scale=Math.max(.05,Math.min(scale,Math.min((w-8.)/Math.max(1,width),(h-8.)/Math.max(1,height))));
        if(v.positioned()){
            // Position and text scale are independent. Use the fitted size for
            // the anchor, just as the auto-positioned composition does.
            var manual=v.layout();
            manual.scale=scale;
            var b=HudGeometry.resolve(manual,new HudGeometry.Size(Math.max(1,width),Math.max(1,height)),w,h);
            x=b.x();
            y=b.y();
        }
        return new HudGeometry.Bounds(Math.clamp(x,4,Math.max(4,w-width*scale-4)),Math.clamp(y,4,Math.max(4,h-height*scale-4)),width*scale,height*scale,scale);
    }
 /** The same transient line the player can see, including custom Studio positioning. */
HudGeometry.Bounds actionRegion(HudConfig c,int w,int h,boolean demo){
    var part=VanillaPart.ACTION_BAR;
    if(!demo&&!present(part))return null;
    if(PresentationVisibility.hidden(c,part))return null;
    var o=options(c,part);
    if(requested(c,part)){
    var bounds=plan(part,c,w,h,demo).bounds;
    // Plan the whole movement, so other indicators do not follow the animation.
    if(demo||!slides(o.style))return bounds;
    double travel=slideOffset(0,0,false,h-bounds.y()-bounds.height());
    return travel<=0?bounds:new HudGeometry.Bounds(bounds.x(),bounds.y(),bounds.width(),bounds.height()+travel,bounds.scale());
}
    var shape=nativeBox(part,w,h);
    if(demo){
        int width=Math.max(1,Minecraft.getInstance().font.width(text(part,c,true)));
        shape=new VanillaGeometry.NativeBox((w-width)/2.,h-72,width,9);
    }
    return VanillaGeometry.resolve(o.placement.enabled()?o.placement:VanillaOptions.DEFAULT,shape,w,h);
}
private static boolean slides(NativePanelOptions o){
    return o.text("transition").equals("SLIDE")&&!o.flag("reducedMotion")&&Minecraft.getInstance().options.screenEffectScale().get()>0;
}
public HudGeometry.Bounds liveBounds(VanillaPart p,int w,int h){if(!present(p))return null;var c=effective();if(p==VanillaPart.ACTION_BAR)return actionRegion(c,w,h,false);if(p==VanillaPart.TITLE||p==VanillaPart.SUBTITLE)return null;if(!configured(p))return VanillaGeometry.resolve(VanillaOptions.read(c,p),nativeBox(p,w,h),w,h);return plan(p,c,w,h,false).bounds;}
 public VanillaGeometry.NativeBox nativeBox(VanillaPart p,int w,int h){var font=dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);var n=nativeHud();int width=1,height=9;double y=h-72;if(p==VanillaPart.ACTION_BAR)width=n.hudinfo$actionText()==null?1:Math.max(1,font.width(n.hudinfo$actionText()));else{width=n.hudinfo$titleText()==null?160:Math.max(1,font.width(n.hudinfo$titleText())*4);height=n.hudinfo$subtitleText()==null?36:68;if(n.hudinfo$subtitleText()!=null)width=Math.max(width,font.width(n.hudinfo$subtitleText())*2);y=h/2.-40;}return new VanillaGeometry.NativeBox((w-width)/2.,y,width,height);}
 public boolean render(VanillaPart p,GuiGraphicsExtractor target,DeltaTracker delta){if(!configured(p))return false;if(!present(p))return true;var c=effective();try{var state=new GuiRenderState();var g=new GuiGraphicsExtractor(Minecraft.getInstance(),state,0,0);g.pose().set(target.pose());var clip=target.scissorStack.peek();if(clip!=null)g.scissorStack.push(clip);draw(g,p,c,false,delta.getGameTimeDeltaPartialTick(false));((StatusRenderTransaction)target.guiRenderState).hudinfo$append(state);draws++;return true;}catch(RuntimeException|LinkageError ex){dev.hudinfo.HudInfoClient.LOG.error("Native message fallback {}",p,ex);return false;}}
 public void draw(GuiGraphicsExtractor g,VanillaPart p,HudConfig c,boolean demo,float partial){if(!demo&&!present(p))return;if(p==VanillaPart.TITLE||p==VanillaPart.SUBTITLE)return;var n=nativeHud();double fade=demo?1:alpha(p==VanillaPart.ACTION_BAR,p==VanillaPart.ACTION_BAR?n.hudinfo$actionTime():n.hudinfo$titleTime(),n.hudinfo$fadeIn(),n.hudinfo$stay(),n.hudinfo$fadeOut(),partial)/255.;if(fade<=0)return;if(p==VanillaPart.ACTION_BAR)drawChild(g,p,c,demo,fade,partial);else{var group=options(c,VanillaPart.TITLES);if(group.placement.enabled()&&!group.placement.visible())return;drawChild(g,VanillaPart.TITLE,c,demo,fade,partial);if(text(VanillaPart.SUBTITLE,c,demo)!=null)drawChild(g,VanillaPart.SUBTITLE,c,demo,fade,partial);}}
 private void drawChild(GuiGraphicsExtractor g,VanillaPart p,HudConfig c,boolean demo,double fade,float partial){var opt=options(c,p);var o=opt.style;if(opt.placement.enabled()&&!opt.placement.visible())return;var plan=plan(p,c,g.guiWidth(),g.guiHeight(),demo);var b=plan.bounds;int pad=o.integer("padding"),color=o.color("textColor");double opacity=fade*o.number("opacity");if(opacity<=0)return;
  double enter=p==VanillaPart.ACTION_BAR&&!demo?Math.clamp((60-nativeHud().hudinfo$actionTime()+partial)/5.,0,1):1;
  float slide=0;if(slides(o))slide=(float)slideOffset(fade,enter,false,g.guiHeight()-b.y()-b.height());if(o.text("transition").equals("FADE"))opacity*=fade*enter;else if(o.text("transition").equals("SLIDE"))opacity*=enter;
  g.pose().pushMatrix();try{g.pose().translate((float)b.x(),(float)b.y()+slide).scale((float)b.scale());boolean styled=o.text("panelStyle").equals("STYLED")||o.text("panelStyle").equals("CINEMATIC");if(o.flag("showBackground"))g.fill(0,0,plan.width,plan.height,ThemeStyle.argb(o.text("panelBackground"),opacity*o.number("backgroundOpacity")));if(o.flag("showBorder"))HudPainter.outline(g,0,0,plan.width,plan.height,ThemeStyle.argb(o.text("panelBorder"),opacity));
   int rgb=color&0xffffff;if(p==VanillaPart.ACTION_BAR&&!demo&&nativeHud().hudinfo$actionRainbow()&&o.flag("nativeTextColor"))rgb=net.minecraft.util.Mth.hsvToArgb((nativeHud().hudinfo$actionTime()-partial)/50f,.7f,.6f,255)&0xffffff;int argb=((int)Math.round(Math.clamp(opacity,0,1)*255)<<24)|rgb;
   int y=pad;for(var original:plan.text.lines){int lineWidth=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).width(original)*plan.text.scale);int x=pad+(o.text("textAlign").equals("CENTER")?(plan.width-pad*2-lineWidth)/2:o.text("textAlign").equals("END")?plan.width-pad*2-lineWidth:0);final int forced=rgb;FormattedCharSequence line=o.flag("nativeTextColor")?original:recolor(original,forced);g.pose().pushMatrix();try{g.pose().translate(x,y).scale((float)plan.text.scale);if(o.flag("outline")){int edge=(argb&0xff000000);for(int dx=-1;dx<=1;dx++)for(int dy=-1;dy<=1;dy++)if(dx!=0||dy!=0)g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),recolor(line,0),dx,dy,edge,false);}g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),line,0,0,argb,o.flag("shadow"));}finally{g.pose().popMatrix();}y+=(int)Math.ceil(dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font))*plan.text.scale);}
  }finally{g.pose().popMatrix();}
 }
 private static NativePanelOptions.Field number(String k,double v,double min,double max,double step){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.NUMBER,v,min,max,step,List.of(),"layout");}
 private static NativePanelOptions.Field flag(String k,boolean v,String scope){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.BOOLEAN,v,0,0,0,List.of(),scope);}
 private static NativePanelOptions.Field color(String k,String v){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.COLOR,v,0,0,0,List.of(),"theme");}
 private static NativePanelOptions.Field choice(String k,String v,String scope,String... values){return new NativePanelOptions.Field(k,NativePanelOptions.Kind.CHOICE,v,0,0,0,List.of(values),scope);}
 private static final Map<VanillaPart,List<NativePanelOptions.Field>> FIELDS=createFields();
 private static Map<VanillaPart,List<NativePanelOptions.Field>> createFields(){var map=new EnumMap<VanillaPart,List<NativePanelOptions.Field>>(VanillaPart.class);for(var p:PARTS){var f=new ArrayList<>(List.of(choice("panelStyle","VANILLA","theme",p==VanillaPart.ACTION_BAR?new String[]{"VANILLA","COMPACT","STANDARD","STYLED"}:new String[]{"VANILLA","MINIMAL","CINEMATIC","COMPACT"}),number("maxWidth",p==VanillaPart.ACTION_BAR?300:500,60,800,1),number("textScale",p==VanillaPart.TITLE?4:p==VanillaPart.SUBTITLE?2:1,.5,6,.05),number("padding",2,0,16,1),number("group",0,0,3,1),choice("textAlign","CENTER","layout","START","CENTER","END"),color("textColor","FFFFFF"),color("panelBackground","101522"),color("panelBorder","A879FF"),flag("showBackground",false,"theme"),flag("showBorder",false,"theme"),flag("shadow",true,"theme"),flag("outline",false,"theme"),flag("nativeTextColor",true,"theme"),new NativePanelOptions.Field("opacity",NativePanelOptions.Kind.NUMBER,1.,0,1,.05,List.of(),"theme"),new NativePanelOptions.Field("backgroundOpacity",NativePanelOptions.Kind.NUMBER,.65,0,1,.05,List.of(),"theme"),choice("transition","NATIVE","theme","NATIVE","FADE","SLIDE","NONE"),flag("reducedMotion",false,"behavior")));
   if(p==VanillaPart.TITLES)f.addAll(List.of(number("gap",14,0,60,1),choice("demoMessage","TITLE_SUBTITLE","behavior","TITLE_ONLY","TITLE_SUBTITLE","LONG_SUBTITLE")));else if(p==VanillaPart.ACTION_BAR)f.add(choice("demoMessage","SHORT","behavior","SHORT","LONG"));else f.addAll(List.of(number("offsetX",0,-200,200,1),number("offsetY",0,-200,200,1)));map.put(p,List.copyOf(f));}return Map.copyOf(map);}
 public static List<NativePanelOptions.Field> fields(VanillaPart p){return FIELDS.get(p);}public static boolean known(String scope,String key){return FIELDS.values().stream().flatMap(List::stream).anyMatch(f->f.scope().equals(scope)&&f.key().equals(key));}
}
