package dev.hudinfo.external;
import dev.hudinfo.*;import dev.hudinfo.config.*;import dev.hudinfo.hud.*;import dev.hudinfo.menu.*;import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.network.chat.Component;import net.minecraft.world.phys.*;import net.minecraft.world.level.block.state.BlockState;import java.lang.ref.WeakReference;import java.util.*;
/** Optional public callbacks. Only an after-render receipt for this exact frame may suppress an ArchUI target. */
public final class ContextProviders {
 public static final String ID="external_providers";public static final Set<String> CONTEXT=Set.of("block_info","crop_info","entity_info","interaction_info");
 public record Key(String dimension,long pos,int entity,UUID uuid,BlockState block){}
 public interface Availability{boolean enabled();}
 private static final class State{boolean registered;Availability availability;WeakReference<GuiGraphicsExtractor> frame=new WeakReference<>(null);WeakReference<net.minecraft.world.level.Level> world=new WeakReference<>(null);Key key;HudGeometry.Bounds bounds;long draws,cancels;}
 private static final State[] states={new State(),new State()};private static WeakReference<GuiGraphicsExtractor> claimFrame=new WeakReference<>(null);private static WeakReference<ClientLevel> claimWorld=new WeakReference<>(null);private static Key claimKey;private static Set<String> claims=Set.of();private static boolean discovered;private static final boolean[] loaded=new boolean[2];
 public static void discover(){if(discovered)return;discovered=true;var l=net.fabricmc.loader.api.FabricLoader.getInstance();loaded[0]=l.isModLoaded("jade");loaded[1]=l.isModLoaded("wthit");}
 public static void register(int provider,Availability availability){states[provider].registered=true;states[provider].availability=availability;}
 public static boolean deferred(){return (states[0].registered||states[1].registered)&&enabled();}
 public static MenuOptions options(){var a=HudInfoClient.instance();return a.themes().menu(a.hudPreview().effective(a.configs()).config(),ID);}
 public static boolean enabled(){var a=HudInfoClient.instance();return a!=null&&a.configs().current().enabled&&a.hudPreview().effective(a.configs()).config().module(ID).enabled&&!options().text("contextMode").equals("DISABLED");}
 public static Key key(net.minecraft.world.level.Level world,HitResult hit){if(world==null||hit==null)return null;String dim=world.dimension().identifier().toString();if(hit instanceof EntityHitResult h){var e=h.getEntity();return !e.isRemoved()&&e.level()==world?new Key(dim,0,e.getId(),e.getUUID(),null):null;}if(hit instanceof BlockHitResult h&&h.getType()==HitResult.Type.BLOCK&&world.hasChunkAt(h.getBlockPos())){var b=world.getBlockState(h.getBlockPos());return b.isAir()?null:new Key(dim,h.getBlockPos().asLong(),-1,null,b);}return null;}
 public static Key current(){var mc=Minecraft.getInstance();return key(mc.level,mc.hitResult);}
 private static boolean policy(String id){return options().flag(id.equals("entity_info")?"contextEntities":id.equals("crop_info")?"contextCrops":"contextBlocks");}
 public static void claim(GuiGraphicsExtractor g,Set<String> visible){var mc=Minecraft.getInstance();claimFrame=new WeakReference<>(g);claimWorld=new WeakReference<>(mc.level);claimKey=current();var active=new HashSet<String>();for(var id:visible)if(CONTEXT.contains(id)&&policy(id))active.add(id);claims=Set.copyOf(active);}
private static boolean managed(Key key) {
    if(key==null)return false;
    return policy(key.block()==null?"entity_info":
        key.block().getBlock() instanceof net.minecraft.world.level.block.CropBlock?"crop_info":"block_info");
}
private static boolean drawnHere(State state,GuiGraphicsExtractor frame){
    return frame!=null&&state.frame.get()==frame&&state.world.get()==Minecraft.getInstance().level&&state.key!=null;
}
public static boolean cancel(int provider,GuiGraphicsExtractor g,net.minecraft.world.level.Level world,HitResult hit){
    if(!enabled()||world!=Minecraft.getInstance().level)return false;
    var key=key(world,hit);
    if(key==null)return false;
    boolean current=key.equals(current());
    boolean own=current&&claimFrame.get()==g&&claimWorld.get()==world&&key.equals(claimKey)&&!claims.isEmpty();
    boolean covered=own&&(options().text("contextMode").equals("ARCHUI")||!preferred(provider));
    // The providers may update on different ticks during a turn. A second card
    // must not overpaint a managed peer already drawn on this exact frame.
    // Never use a previous target as authority to suppress the current ArchUI card.
    var peer=states[1-provider];
    boolean occupied=drawnHere(peer,g)&&(own||managed(key))&&(own&&key.equals(peer.key)||managed(peer.key));
    if(!covered&&!occupied)return false;
    states[provider].cancels++;
    return true;
}
 public static void shown(int provider,GuiGraphicsExtractor g,net.minecraft.world.level.Level world,HitResult hit,double x,double y,double width,double height){var s=states[provider];var k=key(world,hit);if(k==null||width<=0||height<=0||!Double.isFinite(x+y+width+height))return;s.frame=new WeakReference<>(g);s.world=new WeakReference<>(world);s.key=k;s.bounds=new HudGeometry.Bounds(x,y,width,height,1);s.draws++;}
private static boolean active(State state,GuiGraphicsExtractor frame){
    return drawnHere(state,frame)&&state.key.equals(current());
}
 private static boolean preferred(int i){String p=options().text("contextProvider");return p.equals("AUTO")||p.equals(i==0?"JADE":"WTHIT");}
 public static boolean suppress(String id,GuiGraphicsExtractor g){if(!enabled()||!CONTEXT.contains(id)||!policy(id))return false;String mode=options().text("contextMode");if(!mode.equals("AUTO")&&!mode.equals("EXTERNAL"))return false;for(int i=0;i<2;i++)if(preferred(i)&&active(states[i],g))return true;return false;}
 public static List<HudGeometry.Bounds> reservations(GuiGraphicsExtractor g){if(!enabled())return List.of();var out=new ArrayList<HudGeometry.Bounds>(2);for(var s:states)if(drawnHere(s,g))out.add(s.bounds);return out;}
 public static HudGeometry.Bounds place(HudGeometry.Bounds b,GuiGraphicsExtractor g){if(!enabled()||!options().text("contextMode").equals("BOTH"))return b;var rects=reservations(g);if(rects.isEmpty())return b;var r=rects.getFirst();String side=options().text("contextPlacement");double x=b.x(),y=b.y();switch(side){case "LEFT"->x=r.x()-b.width()-6;case "RIGHT"->x=r.x()+r.width()+6;case "BELOW"->{x=r.x();y=r.y()+r.height()+6;}}return new HudGeometry.Bounds(Math.clamp(x,0,Math.max(0,g.guiWidth()-b.width())),Math.clamp(y,0,Math.max(0,g.guiHeight()-b.height())),b.width(),b.height(),b.scale());}
public static HudGeometry.Bounds lastBounds(int i){
    var s=states[i];
    return active(s,claimFrame.get())?s.bounds:null;
}
 public static long draws(int i){return states[i].draws;}public static long cancels(int i){return states[i].cancels;}
 public static String status(int i){discover();if(!loaded[i])return "absent";var s=states[i];if(!s.registered)return "unsupported";try{if(!s.availability.enabled())return "disabled";}catch(RuntimeException|LinkageError e){return "unsupported";}return "ready";}
 public static Component text(String key,Object...args){return Component.translatable("hudinfo.external."+key,args);}
 public static void clear(){for(var s:states){s.frame.clear();s.world.clear();s.key=null;s.bounds=null;}claimFrame.clear();claimWorld.clear();claimKey=null;claims=Set.of();}
 /** One glyph plan for measured bounds and rendering, with font-aware wrapping and border padding. */
 public record SampleLine(net.minecraft.util.FormattedCharSequence text,int y,boolean card){}
 public record SamplePlan(java.util.List<SampleLine> lines,dev.hudinfo.hud.HudGeometry.Size size,int step,int pad){}
 public static SamplePlan samplePlan(net.minecraft.client.gui.Font font,dev.hudinfo.theme.ThemeStyle style,MenuOptions o,boolean demo){
  double scale=style.textScale;int pad=Math.max(6,style.padding),width=260;
  int available=Math.max(20,(int)((width-pad*2-10)/scale));int step=(int)Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(font)+3)*scale),y=pad;
  var captions=new ArrayList<Component>();String scenario=o.text("contextDemo");
  captions.add(text(demo?"demo":"actual"));captions.add(text("provider_status","Jade",text(status(0))));captions.add(text("provider_status","WTHIT",text(status(1))));
  captions.add(text(demo?"scenario_"+scenario.toLowerCase(Locale.ROOT):"mode_"+o.text("contextMode").toLowerCase(Locale.ROOT)));
  if(demo){String[] labels=switch(scenario){case "JADE"->new String[]{"Jade"};case "WTHIT"->new String[]{"WTHIT"};case "BOTH"->new String[]{"Jade / WTHIT","ArchUI"};case "MIXED"->new String[]{"Jade: Block","ArchUI: Entity"};default->new String[]{"ArchUI"};};for(String label:labels)captions.add(Component.literal(label));}else captions.add(text("not_observed"));
  var lines=new ArrayList<SampleLine>();for(int i=0;i<captions.size();i++){boolean card=demo&&i>=4;if(card)y+=6;for(var line:font.split(captions.get(i),available)){lines.add(new SampleLine(line,y,card));y+=step;}if(card)y+=6;}
  return new SamplePlan(List.copyOf(lines),new dev.hudinfo.hud.HudGeometry.Size(width,y+pad),step,pad);
 }
 public static void sample(dev.hudinfo.theme.HudPainter p,MenuOptions o,boolean demo){sample(p,samplePlan(p.font(),p.style(),o,demo));}
 public static void sample(dev.hudinfo.theme.HudPainter p,SamplePlan plan){for(var line:plan.lines()){if(line.card()){p.graphics().fill(plan.pad(),line.y()-3,260-plan.pad(),line.y()+plan.step()+3,0xCC151A26);p.graphics().outline(plan.pad(),line.y()-3,260-plan.pad()*2,plan.step()+6,0xFF9A78D4);}p.text(line.text(),plan.pad()+5,line.y(),false);}}
 private ContextProviders(){}
}
