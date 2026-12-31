package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.components.AbstractSelectionList;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AbstractSelectionList.Entry.class)public abstract class ListContentBoundsMixin {
 @Inject(method={"getContentX","getContentY"},at=@At("RETURN"),cancellable=true)private void hudinfo$inset(CallbackInfoReturnable<Integer> ci){var o=ListScreens.rowOptions((AbstractSelectionList.Entry)(Object)this);if(o!=null)ci.setReturnValue(ci.getReturnValueI()+(int)o.number("entryPadding"));}
 @Inject(method={"getContentWidth","getContentHeight"},at=@At("RETURN"),cancellable=true)private void hudinfo$size(CallbackInfoReturnable<Integer> ci){var o=ListScreens.rowOptions((AbstractSelectionList.Entry)(Object)this);if(o!=null)ci.setReturnValue(Math.max(1,ci.getReturnValueI()-2*(int)o.number("entryPadding")));}
}
