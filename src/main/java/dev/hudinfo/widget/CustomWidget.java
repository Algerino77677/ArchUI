package dev.hudinfo.widget;

import dev.hudinfo.config.*;import dev.hudinfo.hud.HudGeometry.Size;import dev.hudinfo.module.*;import dev.hudinfo.theme.*;import dev.hudinfo.studio.ContextRule;
import dev.hudinfo.equipment.EquipmentHudElement.HandFields;
import java.util.*;import net.minecraft.client.Minecraft;import net.minecraft.network.chat.Component;import net.minecraft.resources.Identifier;

/** A declarative composition rendered only through HudManager/HudPainter and existing native primitives. */
public final class CustomWidget implements HudElement {
 private final String id,identity;private final WidgetRuntime runtime;private WidgetDefinition definition;private ThemeStyle style;
 private record Atom(WidgetDefinition.Node node,int x,int y,int width,int height,List<Component> lines){}
 private List<Atom> atoms=List.of();private Size size=new Size(1,1);private int cachedTick=Integer.MIN_VALUE,cachedStyle;private WidgetDefinition cachedDefinition;private boolean cachedDemo,tracksTarget;
private long measuredRevision=Long.MIN_VALUE;private boolean clipped,heightClipped,reflowed;
 public boolean reflowed(){return reflowed;}private int resourceEpoch;private record ValueKey(boolean hidden,String value){}
 private static final ValueKey HIDDEN=new ValueKey(true,"");
 private List<ValueKey> cachedValues=List.of();private ContextRule effectiveRule=ContextRule.DEFAULT;private com.google.gson.JsonObject ruleSource;private WidgetDefinition ruleDefinition;private HandFields owner=HandFields.NONE;
 public long layouts,draws;public CustomWidget(String id,String identity,WidgetRuntime runtime){this.id=id;this.identity=identity;this.runtime=runtime;}
 @Override public String id(){return id;}public String identity(){return identity;}
 @Override public boolean enabled(HudConfig c){var m=c.modules.get(id);return c.enabled&&m!=null&&m.enabled&&WidgetOptions.valid(id,m);}
 @Override public boolean showInEditor(HudConfig c){return c.modules.containsKey(id)&&WidgetOptions.valid(id,c.modules.get(id));}
 @Override public void configure(HudConfig c,boolean demo){definition=runtime.definition(c,identity);var m=c.modules.get(id);var context=m==null?null:m.context;
  if(ruleDefinition!=definition)tracksTarget=definition!=null&&WidgetBindings.tracksTarget(definition.components());
if(ruleDefinition!=definition||!Objects.equals(ruleSource,context)){ruleDefinition=definition;ruleSource=context==null?null:context.deepCopy();effectiveRule=WidgetOptions.rule(c,id);
  }
 }
 public ContextRule rule(){return effectiveRule;}
 public ContextRule.Facts facts(){var mc=Minecraft.getInstance();var p=mc.player;if(p==null)return new ContextRule.Facts(false,false,false,false,null,null,false);var health=runtime.bindings.read("player.health","",false);var tool=runtime.bindings.read("held.durability","",false);return new ContextRule.Facts(!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty(),runtime.bindings.read("target.entity.health","",false).available(),runtime.bindings.read("crop.stage","",false).available(),!p.getActiveEffects().isEmpty(),health.available()?health.number()/health.maximum()*100:null,tool.available()?tool.number()/tool.maximum()*100:null,mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>);}
 public boolean permits(ContextRule rule){return rule.rule()==ContextRule.Rule.ALWAYS||rule.allows(facts());}
 public void owner(HandFields next){
  if(!owner.equals(next)){owner=next;cachedTick=Integer.MIN_VALUE;}
 }
 private boolean equivalent(WidgetDefinition.Node n,boolean demo){
  if(demo||definition.explicitCoexistence()||!"held.durability".equals(n.binding()))return false;
  if(n.kind()==WidgetDefinition.Kind.BAR)return owner.bar();
  return switch(n.format()){
   case VALUE,CURRENT_MAX->owner.numbers();
   // Widget percentages have decimal precision. Do not discard a more precise value.
   case PERCENT->{var v=value(n,false);yield owner.percent()&&v.available()&&v.number()*100%v.maximum()==0;}
  };
 }
 private boolean eligible(Minecraft mc){
  return mc.level!=null&&mc.player!=null&&definition!=null&&permits(rule())&&hasContent(definition.components(),false);
 }
 @Override public boolean visible(Minecraft mc){return rule().rule()!=ContextRule.Rule.INVENTORY_OPEN&&eligible(mc);}
 @Override public boolean visibleInInventory(Minecraft mc){return rule().rule()==ContextRule.Rule.INVENTORY_OPEN&&eligible(mc);}
 @Override public boolean visibleInStudio(Minecraft mc){return visible(mc);}
 private boolean hasContent(List<WidgetDefinition.Node> nodes,boolean demo){for(var n:nodes){if(n.kind()==WidgetDefinition.Kind.GROUP){if(hasContent(n.children(),demo))return true;continue;}if(n.kind()==WidgetDefinition.Kind.SPACE||equivalent(n,demo))continue;if(n.kind()==WidgetDefinition.Kind.ICON||n.kind()==WidgetDefinition.Kind.SEPARATOR)return true;var v=value(n,demo);if(!n.binding().isEmpty()&&!v.available()&&n.hideMissing())continue;if(n.kind()==WidgetDefinition.Kind.ITEM||n.kind()==WidgetDefinition.Kind.BAR){if(v.available())return true;}else if(!formatted(n,v).isBlank())return true;}return false;}
 private void valueKeys(List<WidgetDefinition.Node> nodes,boolean demo,List<ValueKey> keys){for(var n:nodes){if(n.kind()==WidgetDefinition.Kind.GROUP){valueKeys(n.children(),demo,keys);continue;}var v=value(n,demo);if(!n.binding().isEmpty()&&!v.available()&&n.hideMissing()){keys.add(HIDDEN);continue;}if(equivalent(n,demo)){keys.add(HIDDEN);continue;}keys.add(new ValueKey(false,switch(n.kind()){case TEXT,NUMBER,ROW->formatted(n,v);case ITEM,BAR->v.available()?"available":"missing";default->"static";}));}}
 public boolean clipped(){return clipped;}
 @Override public Double durabilityPercent(){var v=runtime.bindings.read("held.durability","",false);return v.available()?v.number()*100/v.maximum():null;}
 @Override public void onWorldLeave(){cachedTick=Integer.MIN_VALUE;cachedValues=List.of();atoms=List.of();cachedDefinition=null;definition=null;style=null;owner=HandFields.NONE;ruleDefinition=null;ruleSource=null;runtime.bindings.clear();}
 @Override public void onDisable(Minecraft client){onWorldLeave();}
 @Override public void onResourcesReloaded(){cachedTick=Integer.MIN_VALUE;runtime.bindings.clear();resourceEpoch++;}
 @Override public Size measure(Minecraft mc,ThemeStyle style,boolean demo){
  this.style=style;int tick=mc.player==null?0:mc.player.tickCount;int key=Objects.hash(style.textScale,mc.font,mc.font.lineHeight,resourceEpoch);
  long revision=demo?0:runtime.bindings.revision(mc,tracksTarget);
if(cachedDefinition==definition&&cachedTick==tick&&cachedDemo==demo&&cachedStyle==key&&measuredRevision==revision)return size;
measuredRevision=revision;
  boolean same=cachedDefinition==definition&&cachedDemo==demo&&cachedStyle==key;
  cachedDefinition=definition;cachedTick=tick;cachedDemo=demo;cachedStyle=key;
  if(definition!=null){var next=new ArrayList<ValueKey>();valueKeys(definition.components(),demo,next);if(same&&cachedValues.equals(next))return size;cachedValues=List.copyOf(next);}
  layouts++;reflowed=clipped=heightClipped=false;
  if(definition==null){atoms=List.of();size=new Size(1,1);return size;}
  if(!hasContent(definition.components(),demo)){atoms=List.of();size=new Size(1,1);return size;}
  var built=new ArrayList<Atom>();int pad=definition.padding(),width=definition.width();int height=layout(definition.components(),definition.direction(),pad,pad,width-2*pad,definition.gap(),demo,built);
  if(heightClipped||reflowed)height+=lineHeight();heightClipped|=height>240-2*pad;clipped|=heightClipped;
  if(heightClipped){
   int bottom=Math.min(240,height+pad*2)-pad-lineHeight();
   built.removeIf(a->a.y()+a.height()>bottom);
  }
  atoms=List.copyOf(built);size=new Size(width,Math.max(16,Math.min(240,height+pad*2)));return size;
 }
 private int lineHeight(){return Math.max(10,(int)Math.ceil(Minecraft.getInstance().font.lineHeight*style.textScale));}
 private Component end(String text,int width){
  var font=Minecraft.getInstance().font;
  String suffix="…";
  
  if(font.width(suffix)>width)return Component.empty();
  return Component.literal(font.plainSubstrByWidth(text,width-font.width(suffix))+suffix);
 }
 // Minimum horizontal allocation after any nested rows have reflowed. A fixed
 // sprite or item always keeps its authored size. Measure only on a cache miss.
 private int minimum(WidgetDefinition.Node n){
  return switch(n.kind()){
   case GROUP->n.children().stream().mapToInt(this::minimum).max().orElse(1);
   case ITEM,ICON->n.size();
   case BAR->4;
   case SEPARATOR,SPACE->1;
   default->Math.max(12,(int)Math.ceil(Minecraft.getInstance().font.width("…")*style.textScale));
  };
 }
 private int layout(List<WidgetDefinition.Node> nodes,WidgetDefinition.Direction direction,int x,int y,int width,int gap,boolean demo,List<Atom> out){
  int pos=0,max=0;
  var visible=new ArrayList<WidgetDefinition.Node>();
  for(var n:nodes){
   if(n.kind()==WidgetDefinition.Kind.GROUP?hasContent(n.children(),demo)
      :!equivalent(n,demo)&&(n.binding().isEmpty()||!n.hideMissing()||value(n,demo).available()))visible.add(n);
  }
  if(visible.isEmpty())return 0;
  int[] widths=new int[visible.size()];
  if(direction==WidgetDefinition.Direction.HORIZONTAL){
   int room=width-gap*(visible.size()-1),sum=0,largest=0;
   for(int i=0;i<widths.length;i++){
    widths[i]=minimum(visible.get(i));sum+=widths[i];largest=Math.max(largest,widths[i]);
   }
   if(sum>room){direction=WidgetDefinition.Direction.VERTICAL;reflowed=true;}
   else if(largest<=room/widths.length)Arrays.fill(widths,room/widths.length);
   else for(int i=0;i<widths.length;i++)widths[i]+=(room-sum)/widths.length;
  }
  for(int child=0;child<visible.size();child++){
   var n=visible.get(child);
   int childWidth=direction==WidgetDefinition.Direction.HORIZONTAL?widths[child]:width;
   int nx=x+(direction==WidgetDefinition.Direction.HORIZONTAL?pos:0),ny=y+(direction==WidgetDefinition.Direction.VERTICAL?pos:0);int h;
   if(n.kind()==WidgetDefinition.Kind.GROUP)h=layout(n.children(),n.direction(),nx,ny,childWidth,gap,demo,out);
   else {var value=value(n,demo);
    var lines=List.<Component>of();h=switch(n.kind()){case ITEM,ICON->n.size();case SPACE->n.size();case SEPARATOR->1;case BAR->4;default->Math.max(10,(int)Math.ceil(Minecraft.getInstance().font.lineHeight*style.textScale));};
    if(Set.of(WidgetDefinition.Kind.TEXT,WidgetDefinition.Kind.NUMBER,WidgetDefinition.Kind.ROW).contains(n.kind())){String text=formatted(n,value);
     var font=Minecraft.getInstance().font;
     int room=Math.max(1,(int)Math.floor(childWidth/style.textScale));
     var split=font.split(Component.literal(text),room);
     var converted=new ArrayList<Component>();
     for(int i=0;i<Math.min(3,split.size());i++){
      var b=new StringBuilder();
      split.get(i).accept((index,s,cp)->{b.appendCodePoint(cp);return true;});
      boolean cut=i==2&&split.size()>3||font.width(b.toString())>room;
      Component line=cut?end(b.toString(),room):Component.literal(b.toString());
      if(cut&&line.getString().isEmpty())heightClipped=true;
      clipped|=cut;
      converted.add(line);
     }
     lines=List.copyOf(converted);h=Math.max(1,lines.size())*lineHeight();
    }
    out.add(new Atom(n,nx,ny,childWidth,h,lines));}
   if(direction==WidgetDefinition.Direction.VERTICAL)pos+=h+gap;else pos+=childWidth+gap;max=Math.max(max,h);
  }return direction==WidgetDefinition.Direction.VERTICAL?Math.max(0,pos-gap):max;
 }
 private WidgetBindings.Value value(WidgetDefinition.Node n,boolean demo){return n.binding().isEmpty()?WidgetBindings.Value.missing(WidgetBindings.Type.STRING):runtime.bindings.read(n.binding(),n.item(),demo);}
 public static String formatted(WidgetDefinition.Node n,WidgetBindings.Value v){String value=n.binding().isEmpty()?n.text():!v.available()?"—":switch(v.type()){
  case STRING->v.text();case ITEM->v.item().getHoverName().getString();case NUMBER->number(v.number());case RATIO->switch(n.format()){case VALUE->number(v.number());case CURRENT_MAX->number(v.number())+" / "+number(v.maximum());case PERCENT->number(v.number()/v.maximum()*100)+"%";};};
if(v.available()&&"player.saturation".equals(n.binding()))
    value=Component.translatable("hudinfo.widget.last_known",value).getString();
return n.label().isEmpty()?value:n.label()+": "+value;}
 private static String number(double n){return java.math.BigDecimal.valueOf(n).setScale(1,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
 @Override public void render(HudPainter p,boolean demo){if(definition==null||atoms.isEmpty())return;draws++;if(definition.card())p.card((int)size.width(),(int)size.height(),false);p.graphics().enableScissor(0,0,(int)size.width(),(int)size.height());try{
  for(var atom:atoms){var n=atom.node();var value=value(n,demo);String color=n.color().isEmpty()?p.style().accent:n.color();
   switch(n.kind()){
    case ICON->p.sprite(Identifier.withDefaultNamespace(WidgetBindings.ICONS.get(n.icon())),atom.x(),atom.y(),n.size(),n.size());
    case ITEM->{if(value.available()){p.graphics().pose().pushMatrix();try{p.graphics().pose().translate(atom.x(),atom.y()).scale(n.size()/16f);p.item(value.item(),0,0);}finally{p.graphics().pose().popMatrix();}}}
    case BAR->{if(value.available())p.progress(atom.x(),atom.y(),atom.width(),value.number()/value.maximum(),color);}
    case SEPARATOR->p.indicator(atom.x(),atom.y(),atom.width(),1,p.style().border);
    case SPACE,GROUP->{}
    default->{int y=atom.y();for(var line:atom.lines()){p.text(n.color().isEmpty()?line:line.copy().withStyle(net.minecraft.network.chat.Style.EMPTY.withColor(Integer.parseInt(n.color(),16))),atom.x(),y,false);y+=Math.max(10,(int)Math.ceil(p.font().lineHeight*p.style().textScale));}}
   }
  }
  if(heightClipped||reflowed){
   int pad=definition.padding();
   p.text(!heightClipped?Component.literal("↳"):end("",(int)((size.width()-2*pad)/style.textScale)),pad,(int)size.height()-pad-lineHeight(),true);
  }
 }finally{p.graphics().disableScissor();}}
}
