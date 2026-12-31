package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

/** Compatibility entry point. Indicator properties have one editor and one binding family. */
public final class IndicatorScreen extends ConfigScreen {
    private final String id;
    private final Consumer<HudConfig> accept;
    private boolean global;
    private int page;
    public IndicatorScreen(HudInfoClient app,Screen parent,HudConfig initial,String id,Consumer<HudConfig> accept) {
        super("hudinfo.indicator.title",app,parent,initial,accept);this.id=id;this.accept=accept;
    }
    IndicatorScreen global(boolean value) { global=value;return this; }
    IndicatorScreen openPage(int value) { page=value;return this; }
    @Override protected void init() {
        String key=switch(page){case 1->"backgroundOpacity";case 2->"textAlign";case 3->"color";case 4->"rule";default->"mode";};
        minecraft.gui.setScreen(new StudioScreen(app,parent,draft,accept)
            .openIndicatorProperty(page==4?id:global?"global":id,"hudinfo.indicator."+key));
    }
}
