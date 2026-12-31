package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ServerSelectionList.class)public abstract class FilteredSelectionMixin {
 @Inject(method="setSelected(Lnet/minecraft/client/gui/screens/multiplayer/ServerSelectionList$Entry;)V",at=@At("HEAD"),cancellable=true)private void hudinfo$selection(ServerSelectionList.Entry selected,CallbackInfo ci){var list=(ServerSelectionList)(Object)this;var r=((ListAccess)this).hudinfo$rows();if(r!=null&&r.active&&r.filtered()&&selected!=null&&!list.children().contains(selected)){r.parked(selected);ci.cancel();}}
}
