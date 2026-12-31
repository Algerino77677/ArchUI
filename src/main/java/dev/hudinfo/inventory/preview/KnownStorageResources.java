package dev.hudinfo.inventory.preview;
import dev.hudinfo.interaction.ContainerKnowledge.*;
import net.minecraft.world.item.*;import java.util.*;
/** Derived read-only rows over canonical received observations. No second source cache or item actions. */
public final class KnownStorageResources {
 public enum Freshness{LIVE_OPEN,SAVED_SNAPSHOT,STALE,UNAVAILABLE}
 public record Contribution(Identity source,net.minecraft.network.chat.Component title,long quantity,List<Integer> slots,Freshness initial,long receivedNanos){
  public Contribution{slots=List.copyOf(slots);}
  public Contribution(Identity source,net.minecraft.network.chat.Component title,long quantity,List<Integer> slots,Freshness state){
   this(source,title,quantity,slots,state,0);
  }
  public Freshness freshness(){return age(initial,receivedNanos,System.nanoTime());}
 }
 public record Row(ItemStackTemplate key,ItemStack icon,long quantity,List<Contribution> sources){public Row{sources=List.copyOf(sources);}}
 // Restored observations already reconstruct monotonic time from the saved receipt.
 static Freshness age(Freshness state,long received,long now){
  return state==Freshness.SAVED_SNAPSHOT&&received!=0&&now-received>180_000_000_000L?Freshness.STALE:state;
 }
 public static Freshness freshness(View v){
  if(v==null||v.snapshot()==null||v.availability()==Availability.UNAVAILABLE)return Freshness.UNAVAILABLE;
  if(v.availability()==Availability.LIVE)return Freshness.LIVE_OPEN;
  var s=v.snapshot();
  if(s.receivedNanos()==0&&System.currentTimeMillis()-s.receivedAt()>180000)return Freshness.STALE;
  return age(Freshness.SAVED_SNAPSHOT,s.receivedNanos(),System.nanoTime());
 }
 static ItemStackTemplate key(ItemStackTemplate stack){
  return stack.count()==1?stack:ItemStackTemplate.fromNonEmptyStack(new ItemStack(stack.item(),1,stack.components()));
 }
 public static List<Row> aggregate(List<View> observations){
  var latest=new LinkedHashMap<Identity,View>();for(var v:observations){var s=v.snapshot();if(s==null||s.identity()==null)continue;var old=latest.get(s.identity());if(old==null||old.snapshot().receivedAt()<s.receivedAt()||old.snapshot().receivedAt()==s.receivedAt()&&old.snapshot().serial()<s.serial())latest.put(s.identity(),v);}
  var grouped=new LinkedHashMap<ItemStackTemplate,List<Contribution>>();
  for(var v:latest.values()){if(freshness(v)==Freshness.UNAVAILABLE)continue;var s=v.snapshot();var totals=new LinkedHashMap<ItemStackTemplate,Long>();var slots=new LinkedHashMap<ItemStackTemplate,List<Integer>>();for(var e:s.resourceItems()){if(e.stack().count()<=0)continue;var k=key(e.stack());totals.merge(k,(long)e.stack().count(),Math::addExact);slots.computeIfAbsent(k,a->new ArrayList<>()).add(e.slot());}for(var e:totals.entrySet())grouped.computeIfAbsent(e.getKey(),k->new ArrayList<>()).add(new Contribution(s.identity(),s.title().copy(),e.getValue(),slots.get(e.getKey()),freshness(v),s.receivedNanos()));}
  var out=new ArrayList<Row>();for(var e:grouped.entrySet()){long total=0;for(var source:e.getValue())total=Math.addExact(total,source.quantity());var k=e.getKey();out.add(new Row(k,new ItemStack(k.item(),1,k.components()),total,e.getValue()));}return List.copyOf(out);
 }
 private KnownStorageResources(){}
}
