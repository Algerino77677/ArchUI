package dev.hudinfo.platform;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Coordinates belong to the current extractor. A nested view must restore its parent. */
public final class Frame {
    private Frame() {}

    public interface Pointer {
        long archui$exchange(long value);
    }

    @FunctionalInterface
    public interface Foreground {
        void draw(Screen screen, GuiGraphicsExtractor graphics, int x, int y, float partial);
    }

    public static void after(Screen screen, Foreground callback) {
        ScreenEvents.afterForeground(screen).register((current, g) ->
            callback.draw(current, g, g.mouseX(), g.mouseY(), g.partialTicks()));
    }

    public static void at(GuiGraphicsExtractor g, int x, int y, Runnable draw) {
        var pointer = (Pointer)(Object)g;
        long previous = pointer.archui$exchange(((long)x << 32) | (y & 0xffffffffL));
        try { draw.run(); }
        finally { pointer.archui$exchange(previous); }
    }

    public static void nested(GuiGraphicsExtractor g, int x, int y, Consumer<GuiGraphicsExtractor> draw) {
        at(g, x, y, () -> draw.accept(g));
    }

    public static void entity(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1,
                              int size, float offset, float x, float y, net.minecraft.world.entity.Entity target) {
        at(g, Math.round(x), Math.round(y), () ->
            net.minecraft.client.gui.screens.social.EntityPortraitWidget.extractEntityInInventoryFollowsMouse(
                g, x0, y0, x1, y1, size, offset, target));
    }
}
