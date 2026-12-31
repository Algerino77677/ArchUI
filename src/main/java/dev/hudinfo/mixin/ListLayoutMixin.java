package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.components.*;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.gen.Invoker;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(AbstractSelectionList.class)public abstract class ListLayoutMixin implements ListAccess {
 @Unique private ListScreens.Rows hudinfo$rows;public ListScreens.Rows hudinfo$rows(){return hudinfo$rows;}public void hudinfo$rows(ListScreens.Rows value){hudinfo$rows=value;}@Invoker("scrollBarX")public abstract int hudinfo$scrollBarX();@Invoker("repositionEntries")public abstract void hudinfo$reposition();
 @Inject(method="replaceEntries",at=@At("HEAD"))private void hudinfo$source(java.util.Collection<?> entries,CallbackInfo ci){ListScreens.nativeReplace((AbstractSelectionList)(Object)this,entries);}
 @Inject(method="replaceEntries",at=@At("TAIL"))private void hudinfo$filter(java.util.Collection<?> entries,CallbackInfo ci){ListScreens.afterReplace((AbstractSelectionList)(Object)this);}
}
