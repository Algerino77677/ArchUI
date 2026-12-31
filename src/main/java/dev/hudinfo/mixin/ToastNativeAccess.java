package dev.hudinfo.mixin;
import java.util.*;import net.minecraft.client.gui.components.toasts.*;import net.minecraft.util.FormattedCharSequence;import net.minecraft.world.item.ItemStack;import net.minecraft.advancements.AdvancementHolder;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
public final class ToastNativeAccess {
 @Mixin(ToastManager.class)public interface Manager {@Accessor("visibleToasts")List<?> hudinfo$visible();@Accessor("queued")Deque<Toast> hudinfo$queued();}
 @Mixin(targets="net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")public interface Instance {@Accessor("toast")Toast hudinfo$toast();@Accessor("firstSlotIndex")int hudinfo$slot();@Accessor("visiblePortion")float hudinfo$portion();@Accessor("hasFinishedRendering")boolean hudinfo$finished();}
 @Mixin(RecipeToast.class)public interface Recipe {@Accessor("recipeItems")List<?> hudinfo$entries();@Accessor("displayedRecipeIndex")int hudinfo$index();}
 @Mixin(targets="net.minecraft.client.gui.components.toasts.RecipeToast$Entry")public interface Entry {@Accessor("categoryItem")ItemStack hudinfo$category();@Accessor("unlockedItem")ItemStack hudinfo$item();}
 @Mixin(AdvancementToast.class)public interface Advancement {@Accessor("advancement")AdvancementHolder hudinfo$advancement();@Accessor("iconItem")ItemStack hudinfo$item();}
 @Mixin(TutorialToast.class)public interface Tutorial {@Accessor("lines")List<FormattedCharSequence> hudinfo$lines();@Accessor("icon")TutorialToast.Icons hudinfo$icon();}
 @Mixin(SystemToast.class)public interface SystemNotice {@Accessor("titleLines")List<FormattedCharSequence> hudinfo$titles();@Accessor("messageLines")List<FormattedCharSequence> hudinfo$messages();}
}
