package dev.hudinfo.interaction;
import java.lang.ref.WeakReference;import java.util.*;import dev.hudinfo.module.InformationField;import net.minecraft.client.Minecraft;import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.core.BlockPos;import net.minecraft.network.chat.Component;import net.minecraft.world.level.block.Blocks;import net.minecraft.world.level.block.state.BlockState;import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;import net.minecraft.world.inventory.AbstractFurnaceMenu;
/** Read-only target-bound local-server counter observation. No packets, closed inventory reads, persisted world references, or chunk loads. */
public final class FurnaceTiming {
 public record Snapshot(InformationField fuel,InformationField cycle,int cook,int total,float tickRate,boolean running,boolean frozen,long receivedClientTick){}
 private static WeakReference<net.minecraft.client.player.LocalPlayer> viewer=new WeakReference<>(null);
 private static WeakReference<ClientLevel> world=new WeakReference<>(null);private static long position,epoch,revision,lastPoll=Long.MIN_VALUE;private static volatile long request;private static boolean pending;private static Snapshot snapshot;
 private FurnaceTiming(){}
 public static boolean supports(BlockState state){return state.is(Blocks.FURNACE)||state.is(Blocks.BLAST_FURNACE)||state.is(Blocks.SMOKER);}
 public static void clear(){if(snapshot!=null||world.get()!=null||pending){revision++;request++;}snapshot=null;world.clear();viewer.clear();pending=false;lastPoll=Long.MIN_VALUE;}
 public static Snapshot current(Minecraft client){return snapshot!=null&&viewer.get()==client.player&&client.level==world.get()&&client.player!=null&&client.player.tickCount-snapshot.receivedClientTick>=0&&client.player.tickCount-snapshot.receivedClientTick<=15?snapshot:null;}
 public static long revision(Minecraft client){return revision*2+(current(client)!=null?1:0);}
 public static void observe(Minecraft client,BlockPos pos,BlockState state,long worldEpoch){
  if(!supports(state)||client.getSingleplayerServer()==null||client.player==null||client.level==null){clear();return;}
  if(world.get()!=client.level||viewer.get()!=client.player||client.player.tickCount<lastPoll||position!=pos.asLong()||epoch!=worldEpoch){clear();world=new WeakReference<>(client.level);viewer=new WeakReference<>(client.player);position=pos.asLong();epoch=worldEpoch;}
  long tick=client.player.tickCount;if(pending||lastPoll!=Long.MIN_VALUE&&tick-lastPoll<5)return;lastPoll=tick;pending=true;long serial=++request;var levelKey=client.level.dimension();var playerId=client.player.getUUID();var server=client.getSingleplayerServer();var target=pos.immutable();var previous=snapshot;var hit=client.hitResult==null?null:client.hitResult.getLocation();
  server.execute(()->{if(serial!=request)return;Integer fuel=null,cook=null,total=null;float rate=20;boolean frozen=false;try{var level=server.getLevel(levelKey);var player=server.getPlayerList().getPlayer(playerId);if(level!=null&&player!=null&&player.level()==level&&hit!=null&&player.getEyePosition().distanceTo(hit)<=player.blockInteractionRange()+.1&&level.hasChunkAt(target)&&supports(level.getBlockState(target))&&level.getBlockEntity(target) instanceof AbstractFurnaceBlockEntity entity){var data=((dev.hudinfo.mixin.FurnaceBlockDataAccess)entity).hudinfo$furnaceCounters();fuel=data.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME);cook=data.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS);total=data.get(AbstractFurnaceBlockEntity.DATA_COOKING_TOTAL_TIME);rate=level.tickRateManager().tickrate();frozen=level.tickRateManager().isFrozen();}}catch(RuntimeException ignored){}
   final Integer receivedFuel=fuel,receivedCook=cook,receivedTotal=total;final float receivedRate=rate;final boolean receivedFrozen=frozen;
   client.execute(()->{
    if(serial!=request)return;
    pending=false;
    if(client.level!=world.get()||client.player==null||viewer.get()!=client.player||position!=target.asLong()||epoch!=worldEpoch){clear();return;}
    if(receivedFuel==null||receivedCook==null||receivedTotal==null){if(snapshot!=null){snapshot=null;revision++;}return;}
    boolean running=!receivedFrozen&&receivedFuel>0&&receivedTotal>receivedCook&&previous!=null&&receivedCook>previous.cook;
    var subject=new InformationField.Subject(levelKey.identifier(),"block",Long.toString(position));var source=InformationField.Source.INTEGRATED_SERVER_READ_ONLY;
    var next=new Snapshot(new InformationField("furnace.fuel_remaining",subject,worldEpoch,-1,client.player.tickCount,"game_ticks",source,InformationField.Availability.AVAILABLE,Integer.toString(receivedFuel)),new InformationField("furnace.cycle_counter_remaining",subject,worldEpoch,-1,client.player.tickCount,"game_ticks",source,InformationField.Availability.AVAILABLE,Integer.toString(Math.max(0,receivedTotal-receivedCook))),receivedCook,receivedTotal,receivedRate,running,receivedFrozen,client.player.tickCount);
    if(snapshot==null||!snapshot.fuel.value().equals(next.fuel.value())||snapshot.cook!=next.cook||snapshot.total!=next.total||snapshot.running!=next.running||snapshot.frozen!=next.frozen||snapshot.tickRate!=next.tickRate)revision++;snapshot=next;
   });
  });
 }
 public static List<Component> rows(Minecraft client){var s=current(client);if(s==null)return List.of(StationInfo.line(client.getSingleplayerServer()==null?"timing_open_menu":"timing_wait"));var rows=new ArrayList<Component>();if(s.frozen)rows.add(StationInfo.line("cooking_frozen"));else if(s.running)rows.add(StationInfo.line("cooking_remaining",seconds(Integer.parseInt(s.cycle.value()),s.tickRate)));else rows.add(StationInfo.line("cooking_waiting"));int fuel=Integer.parseInt(s.fuel.value());rows.add(fuel>0?StationInfo.line("fuel_remaining",seconds(fuel,s.tickRate)):StationInfo.line("fuel_idle"));return List.copyOf(rows);}
 private static long seconds(int ticks,float rate){return (long)Math.ceil(Math.max(0,ticks)/(Double.isFinite(rate)&&rate>0?rate:20));}
}
