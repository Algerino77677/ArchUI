package dev.hudinfo.interaction;
import dev.hudinfo.config.*;import dev.hudinfo.inventory.container.*;import dev.hudinfo.inventory.preview.*;import dev.hudinfo.HudInfoClient;
import java.util.*;import java.lang.ref.WeakReference;import java.time.*;import java.time.format.DateTimeFormatter;
import net.minecraft.client.*;import net.minecraft.client.multiplayer.*;import net.minecraft.client.gui.screens.inventory.*;import net.minecraft.network.chat.Component;import net.minecraft.core.BlockPos;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.resources.Identifier;import net.minecraft.world.*;import net.minecraft.world.item.*;import net.minecraft.world.inventory.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.state.properties.ChestType;import net.minecraft.world.phys.BlockHitResult;
/** Bounded local observations from received native menus; never a remote inventory authority. */
public final class ContainerKnowledge {
 public enum Availability { LIVE,LAST_KNOWN,UNAVAILABLE }
 public record Identity(long epoch,Identifier dimension,long position,String block,String namespace,String topology){public Identity(long e,Identifier d,long p,String b){this(e,d,p,b,"session","single");}}
 public record Entry(int slot,ItemStackTemplate stack){}
 public record Snapshot(long serial,int menuId,String protocol,Component title,int capacity,List<Entry> items,int occupied,long total,long receivedAt,long receivedNanos,Identity identity,List<Component> process,boolean processKnown,PreviewSnapshot preview,boolean clientObserved){public Snapshot(long serial,int menuId,String protocol,Component title,int capacity,List<Entry> items,int occupied,long total,long receivedAt,long receivedNanos,Identity identity,List<Component> process,boolean processKnown,PreviewSnapshot preview){this(serial,menuId,protocol,title,capacity,items,occupied,total,receivedAt,receivedNanos,identity,process,processKnown,preview,false);}public Snapshot{items=List.copyOf(items);process=List.copyOf(process);}
   /** Preserve every received slot for the preview. A recipe result is not another stored stack. */
   public List<Entry> resourceItems() {
       var adapter = ContainerScreenAdapterRegistry.byId(protocol).orElse(null);
       if (!projectsResult(adapter)) return items;
       return items.stream().filter(e -> material(adapter, e.slot())).toList();
   }
 }
 private static boolean projectsResult(ContainerScreenAdapterRegistry.Adapter adapter) {
     return adapter != null && !adapter.storage() && !adapter.moveWork()
         && adapter.roles().containsValue(ContainerScreenAdapterRegistry.Role.OUTPUT);
 }
 private static boolean material(ContainerScreenAdapterRegistry.Adapter adapter, int slot) {
     // A furnace holds real completed items, unlike a workbench's output preview.
     return adapter.role(slot) != ContainerScreenAdapterRegistry.Role.OUTPUT || !projectsResult(adapter);
 }
 public record View(Availability availability,Snapshot snapshot){}
 public record Presentation(List<Component> rows,PreviewSnapshot preview){public Presentation{rows=List.copyOf(rows);}}
 private static final long TTL=180_000_000_000L,OPEN=5_000_000_000L;private static final int LIMIT=32;
 private static final LinkedHashMap<Identity,Snapshot> cache=new LinkedHashMap<>();private static final PreviewReader reader=new PreviewReader();private static WeakReference<ClientLevel> world=new WeakReference<>(null);private static WeakReference<ClientPacketListener> connection=new WeakReference<>(null);private static WeakReference<AbstractContainerMenu> menu=new WeakReference<>(null);private static long epoch,serial,revision,copies;private static Snapshot last;private static boolean dirty,contentDirty,using,processFrozen;private static Intent pending;
 private static boolean clientObserved;private static int persistenceTicks;private static boolean persistenceDirty,writeAttempted;
 public static boolean historyWarning(){return !StoragePersistence.status().isEmpty();}
 private static void changed(){persistenceDirty=true;writeAttempted=false;}
 private static List<Entry> receiptItems;private static long itemReceivedAt,itemReceivedNanos;
 private static final class Intent {Identity identity;long clicked;String protocol;long started;int sequence=-1,menuId=-1;boolean accepted,ack;Intent(Identity i,String p){identity=i;clicked=i.position;protocol=p;started=System.nanoTime();}}
 /** Enumerate only the original bounded store; expiry never refreshes a receipt. */
 public static List<View> known(){if(!align())return List.of();long now=System.nanoTime();boolean expired=cache.entrySet().removeIf(e->e.getValue()!=last||!live()?!persistent(e.getValue())&&now-e.getValue().receivedNanos>TTL:false);if(expired)revision++;if(last!=null&&!live()&&!persistent(last)&&now-last.receivedNanos>TTL){last=null;revision++;}var out=new ArrayList<View>();for(var value:cache.values())out.add(new View(live()&&value==last?Availability.LIVE:Availability.LAST_KNOWN,value));if(last!=null&&out.stream().noneMatch(v->v.snapshot==last))out.add(new View(live()?Availability.LIVE:Availability.LAST_KNOWN,last));return List.copyOf(out.subList(Math.max(0,out.size()-LIMIT),out.size()));}
 /** Forget local history only. The live menu receipt and its original timestamp remain intact. */
 public static void forgetHistory(){tryForgetHistory();}
 public static boolean tryForgetHistory(){
  if(!align())return false;
  var keep=live()?last:null;
  var retained=keep!=null&&keep.identity!=null&&cache.get(keep.identity)==keep?List.of(keep):List.<Snapshot>of();
  if(!StoragePersistence.write(retained,world.get(),true))return false;
  cache.entrySet().removeIf(e->e.getValue()!=keep);
  last=keep;
  persistenceDirty=false;persistenceTicks=0;revision++;
  return true;
 }
 public static long revision(){return revision;}public static long copies(){return copies;}public static int cached(){return cache.size();}public static Snapshot last(){return align()?last:null;}
 public static void flush(){
  var level=world.get();
  if(persistenceDirty&&level!=null){
   writeAttempted=true;
   persistenceDirty=!StoragePersistence.write(cache.values(),level,false);
  }
 }
 public static boolean persistent(Snapshot s){return s!=null&&s.identity!=null&&(s.protocol.equals("storage_27")||s.protocol.equals("storage_54")||s.protocol.equals("shulker"));}
 public static void clear(){flush();persistenceDirty=false;persistenceTicks=0;if(cache.isEmpty()&&last==null&&pending==null&&world.get()==null&&menu.get()==null)return;cache.clear();last=null;receiptItems=null;pending=null;menu.clear();world.clear();connection.clear();dirty=false;contentDirty=false;using=false;revision++;}
 // Network notifications can arrive between ticks, including after a global disable.
    // Never reactivate history from those callbacks. clear() still flushes pending changes.
    public static boolean observing(){
        var app=HudInfoClient.instance();
        return app!=null&&app.configs()!=null&&app.configs().current().enabled;
    }
    private static boolean align(){if(!observing())return false;var c=Minecraft.getInstance();if(c.level==null||c.player==null||c.getConnection()==null){if(world.get()!=null||last!=null)clear();return false;}if(world.get()!=c.level||connection.get()!=c.getConnection()){clear();world=new WeakReference<>(c.level);connection=new WeakReference<>(c.getConnection());epoch++;for(var snap:StoragePersistence.read(c.level,epoch))cache.put(snap.identity,snap);}return true;}
 private static String blockId(BlockPos pos){return BuiltInRegistries.BLOCK.getKey(Minecraft.getInstance().level.getBlockState(pos).getBlock()).toString();}
 private static String protocol(BlockPos pos){var state=Minecraft.getInstance().level.getBlockState(pos);var b=state.getBlock();if(b instanceof ChestBlock)return state.getValue(ChestBlock.TYPE)==ChestType.SINGLE?"storage_27":"storage_54";if(b==Blocks.BARREL)return "storage_27";if(b instanceof ShulkerBoxBlock)return "shulker";if(b==Blocks.HOPPER)return "hopper";if(b==Blocks.DISPENSER||b==Blocks.DROPPER)return "dispenser";if(b==Blocks.FURNACE)return "furnace";if(b==Blocks.BLAST_FURNACE)return "blast_furnace";if(b==Blocks.SMOKER)return "smoker";if(b==Blocks.BREWING_STAND)return "brewing";if(b==Blocks.CRAFTING_TABLE)return "crafting";if(b instanceof AnvilBlock)return "anvil";if(b==Blocks.SMITHING_TABLE)return "smithing";if(b==Blocks.STONECUTTER)return "stonecutter";if(b==Blocks.GRINDSTONE)return "grindstone";if(b==Blocks.LOOM)return "loom";if(b==Blocks.CARTOGRAPHY_TABLE)return "cartography";if(b==Blocks.ENCHANTING_TABLE)return "enchanting";return null;}
 // ClientLevel.hasChunk returns true even when the client has no data.
 public static boolean chunkReceived(BlockPos pos) {
  var level=Minecraft.getInstance().level;
  return level!=null && pos!=null && !level.isOutsideBuildHeight(pos)
    && level.getChunkSource().getChunk(pos.getX()>>4,pos.getZ()>>4,
       net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)!=null;
 }
 public static boolean supportsBlock(BlockPos pos){return align()&&chunkReceived(pos)&&(protocol(pos)!=null||Minecraft.getInstance().level.getBlockState(pos).getBlock() instanceof ChestBlock||Minecraft.getInstance().level.getBlockState(pos).is(Blocks.ENDER_CHEST));}
 public static void begin(BlockHitResult hit){using=false;pending=null;var c=Minecraft.getInstance();if(!align()||c.gui.screen()!=null||c.player.containerMenu!=c.player.inventoryMenu||hit==null||!chunkReceived(hit.getBlockPos()))return;String p=protocol(hit.getBlockPos());if(p==null)return;using=true;var identity=identity(hit.getBlockPos());if(identity==null){using=false;return;}pending=new Intent(identity,p);pending.clicked=hit.getBlockPos().asLong();}
 public static void sent(net.minecraft.network.protocol.game.ServerboundUseItemOnPacket p){if(using&&pending!=null&&p.hitResult().getBlockPos().asLong()==pending.clicked)pending.sequence=p.sequence();}
 public static void returned(InteractionResult result){using=false;if(pending!=null){pending.accepted=result!=null&&result.consumesAction();if(!pending.accepted||pending.sequence<0)pending=null;}}
 public static void ack(int seq){if(pending!=null&&pending.sequence==seq){pending.ack=true;dirty=true;}}
 public static void opened(int id){if(!align())return;serial++;last=null;receiptItems=null;clientObserved=false;menu=new WeakReference<>(Minecraft.getInstance().player.containerMenu);contentDirty=true;dirty=true;
  // Only the first menu may claim a use. A second open before settlement
  // is ambiguous even with the same protocol. Keep earlier verified history.
  if(pending!=null&&pending.menuId==-1&&System.nanoTime()-pending.started<OPEN)pending.menuId=id;
  else pending=null;
  revision++;
 }
 public static void received(int id,boolean contents){if(!observing())return;var c=Minecraft.getInstance();if(c.player!=null&&c.player.containerMenu.containerId==id){dirty=true;contentDirty|=contents;}}
 /** An initial real packet is required. Later native client observations are explicitly marked, never server-final. */
 public static void receivedContents(int id,List<ItemStack> stacks){if(!observing())return;var c=Minecraft.getInstance();if(!(c.gui.screen() instanceof AbstractContainerScreen<?> screen)||c.player==null||c.player.containerMenu!=screen.getMenu()||screen.getMenu().containerId!=id)return;var a=ContainerScreenAdapterRegistry.find(screen).orElse(null);if(a==null||!exact(screen)||stacks.size()!=screen.getMenu().slots.size())return;var entries=new ArrayList<Entry>();for(int n=0;n<a.workSlots();n++){var item=stacks.get(n);if(!item.isEmpty()){entries.add(new Entry(n,ItemStackTemplate.fromNonEmptyStack(item)));copies++;}}receiptItems=List.copyOf(entries);clientObserved=false;itemReceivedAt=System.currentTimeMillis();itemReceivedNanos=System.nanoTime();dirty=contentDirty=true;}
 public static void receivedSlot(int id,int position,ItemStack stack){if(!observing())return;var c=Minecraft.getInstance();if(receiptItems==null||c.player==null||c.player.containerMenu.containerId!=id||!(c.gui.screen() instanceof AbstractContainerScreen<?> screen))return;var a=ContainerScreenAdapterRegistry.find(screen).orElse(null);if(a==null||!exact(screen)||position<0||position>=a.workSlots())return;var entries=new ArrayList<>(receiptItems);entries.removeIf(e->e.slot==position);if(!stack.isEmpty()){entries.add(new Entry(position,ItemStackTemplate.fromNonEmptyStack(stack)));copies++;}entries.sort(Comparator.comparingInt(Entry::slot));receiptItems=List.copyOf(entries);itemReceivedAt=System.currentTimeMillis();itemReceivedNanos=System.nanoTime();dirty=contentDirty=true;}
 public static Identity identity(BlockPos pos){var c=Minecraft.getInstance();if(!chunkReceived(pos))return null;var state=c.level.getBlockState(pos);long position=pos.asLong();String topology="single";if(state.getBlock() instanceof ChestBlock&&state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE){var other=pos.relative(ChestBlock.getConnectedDirection(state));if(!chunkReceived(other))return null;var sibling=c.level.getBlockState(other);if(sibling.getBlock()!=state.getBlock()||sibling.getValue(ChestBlock.TYPE)==ChestType.SINGLE||sibling.getValue(ChestBlock.TYPE)==state.getValue(ChestBlock.TYPE)||sibling.getValue(ChestBlock.FACING)!=state.getValue(ChestBlock.FACING)||!other.relative(ChestBlock.getConnectedDirection(sibling)).equals(pos))return null;position=Math.min(position,other.asLong());topology="double:"+Math.max(pos.asLong(),other.asLong())+":"+state.getValue(ChestBlock.FACING).getName();}return new Identity(epoch,c.level.dimension().identifier(),position,blockId(pos),StoragePersistence.namespace(),topology);}
 private static boolean touches(Identity k,BlockPos pos){return k.dimension.equals(Minecraft.getInstance().level.dimension().identifier())&&(k.position==pos.asLong()||k.topology.startsWith("double:"+pos.asLong()+":"));}
 /** Snapshot the actual native Menu after its own prediction; do not infer a server acknowledgement. */
 public static void observedNativeInput(int id){if(!observing())return;var c=Minecraft.getInstance();if(receiptItems==null||last==null||last.identity==null||c.player==null||c.player.containerMenu.containerId!=id||!(c.gui.screen() instanceof AbstractContainerScreen<?> screen)||!exact(screen))return;var adapter=ContainerScreenAdapterRegistry.find(screen).orElse(null);if(adapter==null||!adapter.storage()||screen.getMenu()!=c.player.containerMenu)return;var entries=new ArrayList<Entry>();for(int n=0;n<adapter.workSlots();n++){var item=screen.getMenu().getSlot(n).getItem();if(!item.isEmpty())entries.add(new Entry(n,ItemStackTemplate.fromNonEmptyStack(item)));}if(entries.equals(receiptItems))return;receiptItems=List.copyOf(entries);clientObserved=true;itemReceivedAt=System.currentTimeMillis();itemReceivedNanos=System.nanoTime();dirty=contentDirty=true;copies+=entries.size();tick();}
 public static void blockChanged(BlockPos pos){if(!align())return;boolean removed=cache.keySet().removeIf(k->touches(k,pos)&&!Objects.equals(k,identity(pos)));if(removed){revision++;changed();if(last!=null&&last.identity!=null&&touches(last.identity,pos))last=null;}}
 public static void invalidate(BlockPos pos){if(!align())return;boolean removed=cache.keySet().removeIf(k->touches(k,pos));if(removed){revision++;changed();}if(last!=null&&last.identity!=null&&touches(last.identity,pos)){last=null;dirty=contentDirty=true;}if(pending!=null&&touches(pending.identity,pos))pending=null;}
 /** Unload is not evidence of replacement. Retain the bounded last-observed record. */
 public static void forgetChunk(int x,int z){}
 private static boolean exact(AbstractContainerScreen<?> s){return ContainerPresentationDescriptor.all().stream().anyMatch(d->d.matches(s));}
 public static boolean live(){var c=Minecraft.getInstance();return last!=null&&c.level==world.get()&&c.player!=null&&c.gui.screen() instanceof AbstractContainerScreen<?> s&&exact(s)&&s.getMenu()==menu.get()&&c.player.containerMenu==s.getMenu()&&last.menuId==s.getMenu().containerId;}
 public static View current(){if(!align()||last==null||!live()&&System.nanoTime()-last.receivedNanos>TTL)return new View(Availability.UNAVAILABLE,null);return new View(live()?Availability.LIVE:Availability.LAST_KNOWN,last);}
 public static View at(BlockPos pos){var id=align()?identity(pos):null;if(id==null)return new View(Availability.UNAVAILABLE,null);var snap=cache.get(id);if(snap==null||!Objects.equals(protocol(pos),snap.protocol)||!persistent(snap)&&System.nanoTime()-snap.receivedNanos>TTL)return new View(Availability.UNAVAILABLE,null);return new View(live()&&last==snap?Availability.LIVE:Availability.LAST_KNOWN,snap);}
 public static int properties(String id){return switch(id){case "furnace","blast_furnace","smoker","brewing"->4;case "anvil","stonecutter","loom"->1;case "enchanting"->10;default->0;};}
 public static void tick(){if(!align())return;if(persistenceDirty&&!writeAttempted&&++persistenceTicks>=20){flush();persistenceTicks=0;}var c=Minecraft.getInstance();
  if(pending!=null&&(System.nanoTime()-pending.started>OPEN||
     pending.menuId!=-1&&(menu.get()!=c.player.containerMenu||pending.menuId!=c.player.containerMenu.containerId)))pending=null;
  if(!(c.gui.screen() instanceof AbstractContainerScreen<?> s))return;var a=ContainerScreenAdapterRegistry.find(s).orElse(null);if(a==null||!exact(s)||c.player.containerMenu!=s.getMenu()||!MenuInteraction.propertiesReady(c,s,0))return;
  if(menu.get()!=s.getMenu()){menu=new WeakReference<>(s.getMenu());last=null;receiptItems=null;serial++;dirty=true;contentDirty=true;}
  // A freeze changes the open station's description without changing a DataSlot.
  if (!a.storage()) {
      boolean frozen = c.level.tickRateManager().isFrozen();
      if (processFrozen != frozen) { processFrozen = frozen; dirty = true; }
  }
  if(!dirty||receiptItems==null)return;dirty=false;
  Identity origin=last==null?null:last.identity;if(pending!=null&&pending.ack&&pending.accepted&&pending.menuId==s.getMenu().containerId&&pending.protocol.equals(a.id())&&pending.identity.epoch==epoch&&Objects.equals(identity(BlockPos.of(pending.identity.position)),pending.identity)){origin=pending.identity;pending=null;}
  var entries=receiptItems;int occupied=entries.size();long total=0;for(var e:entries)if(material(a,e.slot))total+=e.stack.count();
  boolean known=MenuInteraction.propertiesReady(c,s,properties(a.id()));var process=known&&!a.storage()?StationInfo.rows(s.getMenu()):List.<Component>of();var visual=last!=null&&!contentDirty?last.preview:reader.readMenu(s.getTitle(),a.workSlots(),entries.stream().map(e->new ContainerPreviewAdapter.SlotData(e.slot,new ItemStack(e.stack.item(),e.stack.count(),e.stack.components()))).toList(),ContainerPreviewOptions.read(null));contentDirty=false;
  var snap=new Snapshot(serial,s.getMenu().containerId,a.id(),s.getTitle().copy(),a.workSlots(),entries,occupied,total,itemReceivedAt,itemReceivedNanos,origin,process,known,visual,clientObserved);last=snap;if(origin!=null){cache.remove(origin);cache.put(origin,snap);if(persistent(snap))changed();while(cache.size()>LIMIT)cache.remove(cache.keySet().iterator().next());}revision++;
 }
 public static Component text(String key,Object...args){return Component.translatable("hudinfo.knowledge."+key,args);}
 public static Presentation present(View v,ContainerInfoOptions o){var s=v.snapshot;boolean available=s!=null&&v.availability!=Availability.UNAVAILABLE;boolean storage=s!=null&&ContainerScreenAdapterRegistry.byId(s.protocol).map(a->a.storage()).orElse(false);if(available&&(storage?!o.containers():!o.stations())||v.availability==Availability.LIVE&&!o.live()||v.availability==Availability.LAST_KNOWN&&!o.history())return new Presentation(List.of(),null);
  if(!available)return new Presentation(o.unavailable()?List.of(text("unavailable")):List.of(),null);var rows=new ArrayList<Component>();if(s.clientObserved)rows.add(text("local_observation"));if(s.identity!=null) {
      var hint = HudInfoClient.instance().inventoryInfo().preview().browser().knownHint();
      if (storage || !(hint.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key)
              || !key.getKey().equals("hudinfo.storage.bind_hint")) rows.add(hint);
  }rows.add(text(v.availability.name().toLowerCase(Locale.ROOT)));if(o.source()){rows.add(text(s.identity==null?"menu_source":"block_source",s.menuId));if(s.identity!=null)rows.add(text("location",s.identity.epoch,s.identity.dimension.toString(),BlockPos.of(s.identity.position).getX(),BlockPos.of(s.identity.position).getY(),BlockPos.of(s.identity.position).getZ()));rows.add(text("received",DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(s.receivedAt)),Math.max(0,(System.nanoTime()-s.receivedNanos)/1_000_000_000L)));}
  for(String section:o.order().split("_")){if(section.equals("SUMMARY")){rows.add(text("capacity",s.capacity));if(o.counts()&&!o.mode().equals("COMPACT"))rows.add(text(projectsResult(ContainerScreenAdapterRegistry.byId(s.protocol).orElse(null)) ? "recipe_counts" : "counts",s.occupied,s.capacity-s.occupied,s.total));}if(section.equals("PROCESS")&&!storage&&o.process()){if(v.availability==Availability.LIVE&&s.processKnown)rows.addAll(s.process.stream().filter(row->!o.contents()||o.mode().equals("COMPACT")||!(row.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t)||!t.getKey().equals("hudinfo.interaction.result")).toList());else if(o.unavailable())rows.add(text("process_unavailable"));}if(section.equals("CONTENTS")&&o.contents()&&!o.mode().equals("COMPACT")){for(var e:s.items.stream().limit(4).toList()){var a=ContainerScreenAdapterRegistry.byId(s.protocol).orElseThrow();rows.add(text("item",Component.translatable("hudinfo.knowledge.role."+a.role(e.slot).name().toLowerCase(Locale.ROOT)),e.stack.count(),new ItemStack(e.stack.item(),e.stack.count(),e.stack.components()).getHoverName()));}if(s.items.size()>4)rows.add(text("more",s.items.size()-4));}}
  return new Presentation(rows,o.icons()&&o.contents()&&!o.mode().equals("COMPACT")?s.preview:null);
 }
 public static View demo(String choice){if(choice.equals("UNKNOWN")||choice.equals("NO_DATA"))return new View(Availability.UNAVAILABLE,null);var item=new ItemStack(choice.equals("FURNACE")?Items.IRON_ORE:Items.APPLE,12);var entry=new Entry(0,ItemStackTemplate.fromNonEmptyStack(item));boolean furnace=choice.equals("FURNACE");var preview=reader.readMenu(Component.literal("Demo"),furnace?3:27,List.of(new ContainerPreviewAdapter.SlotData(0,item)),ContainerPreviewOptions.read(null));var snap=new Snapshot(-1,-1,furnace?"furnace":"storage_27",Component.translatable(furnace?"container.furnace":"container.chest"),furnace?3:27,List.of(entry),1,12,System.currentTimeMillis(),System.nanoTime(),null,furnace?List.of(StationInfo.line("cooking_remaining",6),StationInfo.line("fuel_remaining",32)):List.of(),true,preview);return new View(choice.equals("LAST_KNOWN")?Availability.LAST_KNOWN:Availability.LIVE,snap);}
 private ContainerKnowledge(){}
}
