package dev.hudinfo.mixin;
import dev.hudinfo.protection.InventoryProtection;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MultiPlayerGameMode.class)
public class ProtectionGameModeMixin {
 @Inject(method="handleContainerInput",at=@At("HEAD"),cancellable=true)
 private void input(int menu,int slot,int button,ContainerInput action,Player player,CallbackInfo ci){if(player==net.minecraft.client.Minecraft.getInstance().player && InventoryProtection.veto(menu,slot,button,action))ci.cancel();}
 @Inject(method="handleContainerInput",at=@At("TAIL"))
 private void observed(int menu,int slot,int button,ContainerInput action,Player player,CallbackInfo ci){dev.hudinfo.interaction.ContainerKnowledge.observedNativeInput(menu);}
 @Inject(method="dropItem",at=@At("HEAD"),cancellable=true)
 private void drop(LocalPlayer player,boolean all,CallbackInfo ci){if(InventoryProtection.vetoDrop())ci.cancel();}
}
