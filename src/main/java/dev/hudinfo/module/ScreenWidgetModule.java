package dev.hudinfo.module;

import dev.hudinfo.theme.ThemeStyle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public interface ScreenWidgetModule extends InfoModule {
    boolean supports(Screen screen);
    default void attach(Screen screen) {}
    default void detach(Screen screen) {}
    void renderWidget(Screen screen, GuiGraphicsExtractor graphics, ThemeStyle style, int mouseX, int mouseY);
}
