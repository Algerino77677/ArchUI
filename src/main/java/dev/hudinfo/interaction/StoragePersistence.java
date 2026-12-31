package dev.hudinfo.interaction;
import dev.hudinfo.config.RootConfigInput;
import com.google.gson.*;import com.mojang.serialization.JsonOps;import net.minecraft.resources.RegistryOps;import net.minecraft.resources.Identifier;import net.minecraft.world.item.*;import net.minecraft.client.Minecraft;import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.world.level.storage.LevelResource;import net.minecraft.network.chat.Component;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;import java.util.*;import dev.hudinfo.HudInfoClient;import dev.hudinfo.inventory.preview.*;import dev.hudinfo.config.ContainerPreviewOptions;
/** Disk representation of the existing bounded received-menu registry. Not configuration or live data. */
final class StoragePersistence {
 private static final int MAX_BYTES=4*1024*1024;private static final class Reader {static final PreviewReader INSTANCE=new PreviewReader();}private static String namespace="session";private static String failure="";
 static String namespace(){return namespace;}
 static String status(){return failure;}
 /** Optional,backwards-compatible provenance;never infer a translation key from a literal name. */
 static String standardTitleKey(Component title,String protocol){if(!(title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key)||key.getArgs().length!=0||!title.getSiblings().isEmpty())return null;return validTitleKey(key.getKey(),protocol)?key.getKey():null;}
 private static boolean validTitleKey(String key,String protocol){return switch(protocol){case "storage_54"->key.equals("container.chestDouble");case "shulker"->key.equals("container.shulkerBox");case "storage_27"->key.equals("container.chest")||key.equals("container.barrel");default->false;};}
 static Component receiptTitle(JsonObject receipt){String literal=receipt.get("title").getAsString();if(receipt.get("titleKey") instanceof JsonPrimitive key&&key.isString()&&validTitleKey(key.getAsString(),receipt.get("protocol").getAsString()))return Component.translatable(key.getAsString());return Component.literal(literal);}
 private static Path file(){return HudInfoClient.instance().configs().path().resolveSibling("hudinfo-storage-snapshots.json");}
 private static String resolve(){try{var c=Minecraft.getInstance();String raw;if(c.getSingleplayerServer()!=null){var p=c.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();raw="local:"+p+":"+Files.readAttributes(p,java.nio.file.attribute.BasicFileAttributes.class).creationTime().toMillis();}else if(c.getCurrentServer()!=null)raw="server:"+c.getCurrentServer().ip.toLowerCase(Locale.ROOT);else return "session";return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){return "session";}}
 // A digest belongs to the namespace we loaded, not to the entire file. Two worlds
 // may legitimately update different groups while both clients are running.
 private static String loadedGroup;
 private static boolean loaded, skipped;
 private static byte[] source(Path path)throws Exception{
  if(Files.notExists(path,LinkOption.NOFOLLOW_LINKS))return null;
  if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))throw new java.io.IOException("Expected a regular history file");
  return RootConfigInput.boundedBytes(path,MAX_BYTES);
 }
 private static long number(JsonObject o,String key){
  if(!(o.get(key) instanceof JsonPrimitive p)||!p.isNumber())throw new IllegalStateException("Expected integer "+key);
  return Long.parseLong(p.getAsString());
 }
 private static String text(JsonObject o,String key,int limit){
  if(!(o.get(key) instanceof JsonPrimitive p)||!p.isString()||p.getAsString().length()>limit)throw new IllegalStateException("Invalid "+key);
  return p.getAsString();
 }
 private static JsonObject document(byte[] bytes)throws Exception{
  if(bytes==null){
   var doc=new JsonObject();
   doc.addProperty("version",1);
   doc.add("worlds",new JsonObject());
   return doc;
  }
  RootConfigInput.validateStrict(bytes);
  var doc=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
  if(number(doc,"version")!=1)throw new IllegalStateException("Unknown history version");
  var worlds=doc.getAsJsonObject("worlds");
  if(worlds==null||worlds.size()>8)throw new IllegalStateException("Invalid history index");
  for(var entry:worlds.entrySet()){
   var group=entry.getValue().getAsJsonObject();
   if(number(group,"updated")<0||group.getAsJsonArray("snapshots").size()>32)throw new IllegalStateException("Invalid history group");
  }
  return doc;
 }
 private static String stamp(JsonObject group)throws Exception{
  return group==null?null:HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(group.toString().getBytes(StandardCharsets.UTF_8)));
 }
 static List<ContainerKnowledge.Snapshot> read(ClientLevel level,long epoch){
  namespace=resolve();loadedGroup=null;loaded=false;skipped=false;failure="";
  if(namespace.equals("session"))return List.of();
  try{
   var doc=document(source(file()));
   var group=doc.getAsJsonObject("worlds").getAsJsonObject(namespace);
   loadedGroup=stamp(group);
   if(group==null){loaded=true;return List.of();}
   var out=new ArrayList<ContainerKnowledge.Snapshot>();
   var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
   var ids=new HashSet<ContainerKnowledge.Identity>();
   for(var element:group.getAsJsonArray("snapshots")){
    try{
     var j=element.getAsJsonObject();
     String protocol=text(j,"protocol",32),block=text(j,"block",160),topology=text(j,"topology",100);
     int capacity=Math.toIntExact(number(j,"capacity"));
     if(!Set.of("storage_27","storage_54","shulker").contains(protocol)||capacity!=(protocol.equals("storage_54")?54:27))
      throw new IllegalStateException("Storage type");
     var id=new ContainerKnowledge.Identity(epoch,Identifier.parse(text(j,"dimension",256)),number(j,"position"),block,namespace,topology);
     var entries=new ArrayList<ContainerKnowledge.Entry>();
     Set<Integer> slots=new HashSet<>();
     if(j.getAsJsonArray("items").size()>capacity)throw new IllegalStateException("Storage item count");
     for(var item:j.getAsJsonArray("items")){
      var e=item.getAsJsonObject();
      int slot=Math.toIntExact(number(e,"slot"));
      if(slot<0||slot>=capacity||!slots.add(slot))throw new IllegalStateException("Slot");
      var stack=ItemStackTemplate.CODEC.parse(ops,e.get("stack")).getOrThrow();
      if(stack.count()<1||stack.count()>9999)throw new IllegalStateException("Count");
      entries.add(new ContainerKnowledge.Entry(slot,stack));
     }
     long at=number(j,"receivedAt");
     if(at<0||at>System.currentTimeMillis()+60000)throw new IllegalStateException("Timestamp");
     text(j,"title",256);
     var name=receiptTitle(j);
     var preview=Reader.INSTANCE.readMenu(name,capacity,entries.stream().map(e->new ContainerPreviewAdapter.SlotData(e.slot(),new ItemStack(e.stack().item(),e.stack().count(),e.stack().components()))).toList(),ContainerPreviewOptions.read(null));
     long age=Math.min(3650L*86400000,Math.max(0,System.currentTimeMillis()-at));
     if(!ids.add(id))throw new IllegalStateException("Duplicate storage identity");
     out.add(new ContainerKnowledge.Snapshot(-out.size()-1,-1,protocol,name,capacity,entries,entries.size(),entries.stream().mapToLong(e->e.stack().count()).sum(),at,System.nanoTime()-age*1000000,id,List.of(),false,preview,j.has("clientObserved")&&j.get("clientObserved").getAsBoolean()));
    }catch(RuntimeException incompatible){
     // Keep readable records visible. An automatic flush may not discard
     // unrecognised components when the player opens a different mod pack.
     skipped=true;failure="IncompatibleRecord";
    }
   }
   loaded=true;
   return List.copyOf(out);
  }catch(Exception e){failure=e.getClass().getSimpleName();return List.of();}
 }
 static boolean write(Collection<ContainerKnowledge.Snapshot> snapshots,ClientLevel level,boolean forgetting){
  if(namespace.equals("session"))return true;
  if(!loaded||skipped&&!forgetting)return false;
  try{
   var path=file();
   byte[] original=source(path);
   var doc=document(original);
   var worlds=doc.getAsJsonObject("worlds");
   var current=worlds.getAsJsonObject(namespace);
   if(!Objects.equals(stamp(current),loadedGroup))throw new IllegalStateException("History changed in another session");
   var group=current==null?new JsonObject():current.deepCopy();
   var rows=new JsonArray();
   var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
   for(var s:snapshots){
    if(!ContainerKnowledge.persistent(s)||!s.identity().namespace().equals(namespace))continue;
    var j=new JsonObject();
    var id=s.identity();
    j.addProperty("dimension",id.dimension().toString());
    j.addProperty("position",id.position());
    j.addProperty("block",id.block());
    j.addProperty("topology",id.topology());
    j.addProperty("protocol",s.protocol());
    j.addProperty("capacity",s.capacity());
    j.addProperty("title",s.title().getString());
    text(j,"title",256);text(j,"dimension",256);text(j,"block",160);text(j,"topology",100);
    var standard=standardTitleKey(s.title(),s.protocol());
    if(standard!=null)j.addProperty("titleKey",standard);
    j.addProperty("receivedAt",s.receivedAt());
    j.addProperty("clientObserved",s.clientObserved());
    var items=new JsonArray();
    for(var e:s.items()){
     var item=new JsonObject();
     item.addProperty("slot",e.slot());
     item.add("stack",ItemStackTemplate.CODEC.encodeStart(ops,e.stack()).getOrThrow());
     items.add(item);
    }
    j.add("items",items);rows.add(j);
   }
   if(rows.size()>32)throw new IllegalStateException("Too many observations");
   if((current==null&&rows.isEmpty())||(current!=null&&rows.toString().equals(current.get("snapshots").toString()))){failure="";skipped=false;return true;}
   group.addProperty("updated",System.currentTimeMillis());
   group.add("snapshots",rows);
   String next=stamp(group);
   worlds.add(namespace,group);
   if(worlds.size()>8){
    var oldest=worlds.entrySet().stream().filter(e->!e.getKey().equals(namespace))
     .min(Comparator.comparingLong(e->number(e.getValue().getAsJsonObject(),"updated"))).orElseThrow().getKey();
    worlds.remove(oldest);
   }
   byte[] bytes=doc.toString().getBytes(StandardCharsets.UTF_8);
   if(bytes.length>MAX_BYTES)throw new IllegalStateException("History exceeds byte limit");
   RootConfigInput.validateStrict(bytes);
   Path temp=Files.createTempFile(path.toAbsolutePath().getParent(),"hudinfo-storage-",".tmp");
   try{
    try(var out=java.nio.channels.FileChannel.open(temp,StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING,LinkOption.NOFOLLOW_LINKS)){
     var data=java.nio.ByteBuffer.wrap(bytes);
     while(data.hasRemaining())if(out.write(data)<=0)throw new java.io.IOException("History write made no progress");
     out.force(true);
    }
    if(!Arrays.equals(original,source(path)))throw new IllegalStateException("History changed during save");
    Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   }finally{
    Files.deleteIfExists(temp);
   }
   loadedGroup=next;skipped=false;failure="";return true;
  }catch(Exception e){failure=e.getClass().getSimpleName();return false;}
 }
 private StoragePersistence(){}
}
