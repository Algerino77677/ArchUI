package dev.hudinfo.platform;

import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import dev.hudinfo.inventory.recipe.RecipeBookAdapter;
import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;

/** Intercept at the screen boundary, before native child dispatch in 26.4.1. */
public final class SlotInput {
    private SlotInput() {}

    public static boolean allowScroll(Screen screen, double x, double y, double dx, double dy) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return true;
        var book = RecipeBookAdapter.get(screen);
        if (book != null) {
            book.beforeInput();
            if (book.scroll(x, y)) return false;
        }
        var nativeSlots = NativeSlotAdapter.get(screen);
        if (nativeSlots != null) {
            nativeSlots.prepare();
            if (!nativeSlots.canOperate() || nativeSlots.holding()) {
                nativeSlots.cancel();
                return false;
            }
        }
        if (screen instanceof LoomScreen || screen instanceof StonecutterScreen) {
            var container = ContainerScreenAdapter.get(screen);
            if (container != null) {
                container.prepareInput();
                if (container.widgets().active()) {
                    container.widgets().scroll(x, y, dx, dy, screen::mouseScrolled);
                    return false;
                }
            }
        }
        return true;
    }
}
