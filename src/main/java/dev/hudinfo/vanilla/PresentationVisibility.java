package dev.hudinfo.vanilla;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.studio.ContextRule;
import net.minecraft.client.Minecraft;
/** One presentation gate, shared by original and custom renderers. Never changes gameplay. */
public final class PresentationVisibility {
 private PresentationVisibility(){}
 private static boolean recovery;
 public static boolean recovery(){return recovery;}
 public static void recover(){recovery=true;}
 public static void resume(){recovery=false;}
 public static boolean hidden(HudConfig c,VanillaPart p){
  if(c==null||!c.enabled)return false;
  var client=dev.hudinfo.HudInfoClient.instance();
  if(client!=null&&client.vanillaHud()!=null){
   var hidden=client.vanillaHud().cachedVisibility(c,p);
   if(hidden!=null)return hidden;
  }
  var o=VanillaOptions.read(c,p);
  return o.enabled()&&(!o.visible()||hidden(o,rule(c,p)));
 }
 static ContextRule rule(HudConfig config,VanillaPart p){
  var b=StatusOptions.child(StatusOptions.section(config,p),"behavior");
  return b==null||!b.has("rule")?ContextRule.DEFAULT:ContextRule.read(b,"native."+p.id);
 }
 /** Rules and placement are stable across frames. Player facts must remain live. */
 static boolean hidden(VanillaOptions o,ContextRule rule){
  if(!o.enabled())return false;
  if(!o.visible())return true;
  if(rule.rule()==ContextRule.Rule.ALWAYS)return false;
  var mc=Minecraft.getInstance();var player=mc.player;if(player==null)return false;
  var stack=player.getMainHandItem();Double hp=player.getMaxHealth()>0?100.0*player.getHealth()/player.getMaxHealth():null;
  Double durability=stack.isDamageableItem()&&stack.getMaxDamage()>0?100.0*(stack.getMaxDamage()-stack.getDamageValue())/stack.getMaxDamage():null;
  return !rule.allows(new ContextRule.Facts(!stack.isEmpty(),mc.crosshairPickEntity!=null,false,!player.getActiveEffects().isEmpty(),hp,durability,mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>));
 }
 public static void set(HudConfig c,VanillaPart p,boolean visible){var o=VanillaOptions.read(c,p);new VanillaOptions(true,visible,o.positioned(),o.anchor(),o.x(),o.y(),o.scale()).write(c,p);}
}
