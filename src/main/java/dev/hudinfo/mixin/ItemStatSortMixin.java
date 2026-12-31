package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.components.AbstractSelectionList;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="net.minecraft.client.gui.screens.achievement.StatsScreen$ItemStatisticsList")public abstract class ItemStatSortMixin {
 @Inject(method="getItemRows",at=@At("RETURN"),cancellable=true)private void hudinfo$all(CallbackInfoReturnable<java.util.List<?>> ci){var r=((ListAccess)this).hudinfo$rows();if(r!=null&&r.active)ci.setReturnValue(new java.util.ArrayList<>(r.source().stream().filter(e->e instanceof ListScreens.EntryLabel).toList()));}
 @Inject(method="sortItems",at=@At("TAIL"))private void hudinfo$sort(java.util.Comparator<?> comparator,CallbackInfo ci){var l=(AbstractSelectionList)(Object)this;var r=ListScreens.rows(l);r.source(l.children());ListScreens.afterReplace(l);}
}
