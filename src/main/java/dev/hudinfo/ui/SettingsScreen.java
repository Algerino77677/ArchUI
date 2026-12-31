package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import net.minecraft.client.gui.screens.Screen;

/** The configured Studio key (F7 by default) opens the same Studio and owns its root draft. */
public final class SettingsScreen extends StudioScreen {
    public SettingsScreen(HudInfoClient app, Screen parent) {
        super(app, parent, null, null);
    }
}