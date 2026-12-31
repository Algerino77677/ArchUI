package dev.hudinfo.protection;
import dev.hudinfo.menu.MenuOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
/** A single cosmetic slot policy, shared by the native world and inventory player renderer. */
public final class ArmorVisibility {
 public static final ThreadLocal<MenuOptions> CANVAS=new ThreadLocal<>();
 private static final long[] hidden=new long[4],shown=new long[4];
 public static String key(EquipmentSlot slot){return switch(slot){case HEAD->"showHelmet";case CHEST->"showChestplate";case LEGS->"showLeggings";case FEET->"showBoots";default->null;};}
 public static EquipmentSlot slot(int address){return switch(address){case 39->EquipmentSlot.HEAD;case 38->EquipmentSlot.CHEST;case 37->EquipmentSlot.LEGS;case 36->EquipmentSlot.FEET;default->null;};}
 private static final EquipmentSlot[] ARMOR={EquipmentSlot.FEET,EquipmentSlot.LEGS,EquipmentSlot.CHEST,EquipmentSlot.HEAD};
 public interface State {int hudinfo$armorMask();void hudinfo$armorMask(int mask);}
 public static void extracted(net.minecraft.world.entity.Avatar entity,AvatarRenderState state){var mc=Minecraft.getInstance();var o=CANVAS.get();if(o==null&&(entity!=mc.player||!InventoryProtection.enabled())){((State)state).hudinfo$armorMask(0);return;}if(o==null)o=InventoryProtection.options();int mask=0;for(var slot:ARMOR)if(!o.flag(key(slot)))mask|=1<<(slot.ordinal()-EquipmentSlot.FEET.ordinal());((State)state).hudinfo$armorMask(mask);}
 public static boolean hide(HumanoidRenderState state,EquipmentSlot slot,ItemStack stack){if(!(state instanceof AvatarRenderState)||!(state instanceof State policy)||stack.isEmpty()||key(slot)==null)return false;int i=slot.ordinal()-EquipmentSlot.FEET.ordinal();boolean hide=(policy.hudinfo$armorMask()&(1<<i))!=0;if(i>=0&&i<4){if(hide)hidden[i]++;else shown[i]++;}return hide;}
 public static long hidden(EquipmentSlot slot){return hidden[slot.ordinal()-EquipmentSlot.FEET.ordinal()];}public static long shown(EquipmentSlot slot){return shown[slot.ordinal()-EquipmentSlot.FEET.ordinal()];}
 public static void toggle(EquipmentSlot slot){String key=key(slot);if(key!=null)InventoryProtection.commit(key,new com.google.gson.JsonPrimitive(!InventoryProtection.options().flag(key)));}
 private ArmorVisibility(){}
}
