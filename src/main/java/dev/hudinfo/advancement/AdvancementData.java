package dev.hudinfo.advancement;
import dev.hudinfo.HudInfoClient;import dev.hudinfo.menu.MenuOptions;import java.util.*;import java.lang.ref.WeakReference;import net.minecraft.client.Minecraft;import net.minecraft.client.multiplayer.*;import net.minecraft.advancements.*;import net.minecraft.resources.Identifier;import net.minecraft.network.chat.Component;import net.minecraft.world.item.*;
/** Read-only projection of the original received tree and progress. No grant, reward, toast or network dispatch. */
public final class AdvancementData{
 public record View(Identifier id,AdvancementHolder holder,DisplayInfo display,boolean known,boolean done,Float percent,Component progress,List<String> completed,List<String> remaining){public View{completed=List.copyOf(completed);remaining=List.copyOf(remaining);}}
 private static WeakReference<ClientPacketListener> connection=new WeakReference<>(null);private static WeakReference<ClientLevel> world=new WeakReference<>(null);private static Identifier pin;private static final Map<Identifier,View> views=new HashMap<>();private static long cached=-1;private static List<View> available=List.of();private static long availableRevision=-1;private static long revision;private static boolean progressOnly;private static View demo;
 public static long revision(){return revision;}public static boolean progressOnly(){return progressOnly;}
 public static void incoming(boolean onlyProgress){align();progressOnly=onlyProgress;}
 private static void invalidateViews(){
     views.clear();
     available=List.of();
     availableRevision=-1;
     revision++;
 }
 public static void received(){
     if(!progressOnly)AdvancementPresentation.clear();
     invalidateViews();
     progressOnly=false;
 }
 public static boolean align(){var c=Minecraft.getInstance();if(c.getConnection()!=connection.get()||c.level!=world.get()){pin=null;AdvancementPresentation.clear();invalidateViews();connection=new WeakReference<>(c.getConnection());world=new WeakReference<>(c.level);progressOnly=false;}return c.level!=null&&c.player!=null&&c.getConnection()!=null;}
 public static ClientAdvancements source(){return align()?Minecraft.getInstance().getConnection().getAdvancements():null;}
 public static View view(AdvancementHolder h){var source=source();if(cached!=revision){views.clear();cached=revision;}if(source==null||h==null||source.get(h.id())!=h)return null;var saved=views.get(h.id());if(saved!=null&&saved.holder()==h)return saved;var display=h.value().display().orElse(null);var p=source.progress().get(h);if(display==null||display.hidden()&&(p==null||!p.isDone()))return null;boolean known=p!=null&&h.value().requirements().size()>0;var result=new View(h.id(),h,display,known,p!=null&&p.isDone(),known?p.getPercent():null,known?p.getProgressText():null,known?list(p.getCompletedCriteria()):List.of(),known?list(p.getRemainingCriteria()):List.of());views.put(h.id(),result);return result;}
 private static List<String> list(Iterable<String> input){var result=new ArrayList<String>();for(String s:input){if(result.size()>=128)break;result.add(s.substring(0,Math.min(160,s.length())));}return result;}
 public static List<View> available(){var s=source();if(s==null)return List.of();if(availableRevision==revision)return available;var out=new ArrayList<View>();for(var n:s.tree().nodes()){var v=view(n.holder());if(v!=null)out.add(v);}availableRevision=revision;return available=List.copyOf(out);}
 public static Identifier pinnedId(){align();return pin;}public static View pinned(){if(pin==null)return null;var s=source();return pin==null||s==null?null:view(s.get(pin));}
 public static void toggle(AdvancementHolder h){if(view(h)==null)return;pin=Objects.equals(pin,h.id())?null:h.id();revision++;}
 public static void unpin(){pin=null;revision++;}
 public static void tick(){if(!align()||pin==null||!HudInfoClient.instance().configs().current().enabled)return;var p=pinned();if(p!=null&&p.done()&&HudInfoClient.instance().themes().menu(HudInfoClient.instance().configs().current(),"pinned_advancement").flag("autoHideComplete"))unpin();}
 public static Component text(String key,Object...args){return Component.translatable("hudinfo.adv."+key,args);}
 public static View demo(){if(demo!=null)return demo;var d=new DisplayInfo(ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.IRON_PICKAXE)),text("demo_title"),text("demo_description"),Optional.empty(),AdvancementType.TASK,true,false,false);return demo=new View(Identifier.fromNamespaceAndPath("hudinfo","demo_only"),null,d,true,false,.5f,Component.literal("1 / 2"),List.of("example_completed"),List.of("example_remaining"));}
 private AdvancementData(){}
}
