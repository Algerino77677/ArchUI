package dev.hudinfo.entity;
import java.lang.ref.WeakReference;import java.util.*;import net.minecraft.client.Minecraft;import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.core.Holder;import net.minecraft.world.entity.LivingEntity;import net.minecraft.world.entity.ai.attributes.Attribute;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
/** Native packet receipt, not a provider of hidden/default server attributes. Bounded, detached identities only. */
public final class ReceivedEntityAttributes {
 private static WeakReference<ClientLevel> world=new WeakReference<>(null);private record Receipt(UUID uuid,Set<String> keys){}private static final Map<Integer,Receipt> received=new LinkedHashMap<>();
 public static void clear(){received.clear();world.clear();}
 public static void received(ClientboundUpdateAttributesPacket packet){var mc=Minecraft.getInstance();if(mc.level==null)return;if(world.get()!=mc.level){clear();world=new WeakReference<>(mc.level);}var e=mc.level.getEntity(packet.getEntityId());if(!(e instanceof LivingEntity))return;var receipt=received.get(e.getId());if(receipt==null||!receipt.uuid().equals(e.getUUID())){receipt=new Receipt(e.getUUID(),new HashSet<>());received.put(e.getId(),receipt);}var keys=receipt.keys();for(var v:packet.getValues())keys.add(BuiltInRegistries.ATTRIBUTE.getKey(v.attribute().value()).toString());while(received.size()>256)received.remove(received.keySet().iterator().next());}
 public static Double read(LivingEntity e,Holder<Attribute> a){var receipt=received.get(e.getId());if(world.get()!=e.level()||receipt==null||!receipt.uuid().equals(e.getUUID())||!receipt.keys().contains(BuiltInRegistries.ATTRIBUTE.getKey(a.value()).toString()))return null;return EntityTargetReader.attribute(e,a);}
 private ReceivedEntityAttributes(){}
}
