package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.vanilla.VanillaPart;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

/** Compatibility route to the canonical native indicator inspector; no independent write callbacks. */
public final class StatusScreen extends ConfigScreen {
    private final VanillaPart part;
    private final Consumer<HudConfig> accept;
    private int page;
    public StatusScreen(HudInfoClient app,Screen parent,HudConfig initial,VanillaPart part,Consumer<HudConfig> accept) {
        super("hudinfo.status.title",app,parent,initial,accept);this.part=part;this.accept=accept;
    }
    @Override protected void init() {
        String control=switch(page){case 1->"hudinfo.indicator.segments";case 2->"hudinfo.indicator.showText";
            case 3->"hudinfo.indicator.color";case 4->"hudinfo.status.warning";case 5->"hudinfo.indicator.group";
            case 6->"hudinfo.scale";default->"hudinfo.status.custom";};
        minecraft.gui.setScreen(new StudioScreen(app,parent,draft,accept).openNativeProperty(part,control));
    }
}
