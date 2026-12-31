package dev.hudinfo.ui;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
/** Compatibility entry point to the canonical food inspector. */
public final class FoodScreen extends ConfigScreen {
    private int page;
    private final Consumer<HudConfig> saved;
    public FoodScreen(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> saved){super("hudinfo.food.settings",app,parent,initial,saved);this.saved=saved;}
    @Override protected void init(){minecraft.gui.setScreen(new StudioScreen(app,parent,draft,saved).openIndicatorProperty("food_info","hudinfo.food.mode"));}
}
