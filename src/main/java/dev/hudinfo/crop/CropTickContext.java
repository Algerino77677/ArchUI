package dev.hudinfo.crop;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.world.level.gamerules.GameRules;
/** Target-bound,read-only integrated-world rules. No packets,chunk loads,world writes or inventory access. */
public final class CropTickContext {
 public record Snapshot(int randomTicks,boolean ticking,boolean frozen,long receivedTick){}
 private static WeakReference<net.minecraft.client.player.LocalPlayer> viewer=new WeakReference<>(null);
 private static WeakReference<ClientLevel> world=new WeakReference<>(null);
 private static long position,lastPoll=Long.MIN_VALUE;private static volatile long request;private static boolean pending;private static Snapshot snapshot;
 private CropTickContext(){}
 public static void clear(){if(world.get()!=null||snapshot!=null||pending)request++;world.clear();viewer.clear();snapshot=null;pending=false;lastPoll=Long.MIN_VALUE;}
 public static Snapshot current(Minecraft client,BlockPos target){if(client.player==null||viewer.get()!=client.player||client.level!=world.get()||target.asLong()!=position||snapshot==null)return null;long age=client.player.tickCount-snapshot.receivedTick;return age>=0&&age<=20?snapshot:null;}
 public static void observe(Minecraft client,BlockPos target){
  if(client.level==null||client.player==null||client.getSingleplayerServer()==null){clear();return;}
  if(world.get()!=client.level||viewer.get()!=client.player||client.player.tickCount<lastPoll||position!=target.asLong()){clear();world=new WeakReference<>(client.level);viewer=new WeakReference<>(client.player);position=target.asLong();}
  long tick=client.player.tickCount;if(pending||lastPoll!=Long.MIN_VALUE&&tick-lastPoll<5)return;pending=true;lastPoll=tick;
  long serial=++request;var dimension=client.level.dimension();var playerId=client.player.getUUID();var pos=target.immutable();var server=client.getSingleplayerServer();
  server.execute(()->{if(serial!=request)return;Integer speed=null;boolean ticking=false,frozen=false;
   try{var level=server.getLevel(dimension);var player=server.getPlayerList().getPlayer(playerId);
    if(level!=null&&player!=null&&player.level()==level&&player.getEyePosition().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos))<=player.blockInteractionRange()+1){
     var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
     if(chunk!=null){speed=level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);ticking=chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING);frozen=level.tickRateManager().isFrozen();}
    }
   }catch(RuntimeException ignored){}
   final Integer value=speed;final boolean active=ticking,paused=frozen;
   client.execute(()->{
     if(serial!=request)return;
     pending=false;
     if(world.get()!=client.level||position!=pos.asLong()||client.player==null||viewer.get()!=client.player){clear();return;}
     snapshot=value==null?null:new Snapshot(value,active,paused,client.player.tickCount);});
  });
 }
}
