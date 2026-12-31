package dev.hudinfo.food;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.fabricmc.loader.api.FabricLoader;

/** A forecast paints only the cells that the native hunger row is already drawing. */
public final class FoodMeter {
    private static final Identifier FULL = Identifier.withDefaultNamespace("hud/food_full");
    private static final Identifier HALF = Identifier.withDefaultNamespace("hud/food_half");
    private static final Identifier FULL_HUNGER = Identifier.withDefaultNamespace("hud/food_full_hunger");
    private static final Identifier HALF_HUNGER = Identifier.withDefaultNamespace("hud/food_half_hunger");
    public static final boolean APPLE_SKIN = FabricLoader.getInstance().isModLoaded("appleskin");
    public static final boolean VERIFIED_APPLE_SKIN = FabricLoader.getInstance().getModContainer("appleskin")
        .map(mod -> mod.getMetadata().getVersion().getFriendlyString().equals("3.0.10+mc26.3")).orElse(false);
    public static final String SETTING = "barForecast";
    private final HudInfoClient app;
    private int current;
    private int expected;
    private int drawnCells;
    private long nativePasses;
    public long nativePasses() { return nativePasses; }

    public FoodMeter(HudInfoClient app) { this.app = app; }

    public static boolean enabled(HudConfig config) {
        var food = config.modules.get("food_info");
        if (!config.enabled || food == null || !food.enabled) return false;
        var flag = food.settings.get(SETTING);
        return flag == null || !flag.isJsonPrimitive() || !flag.getAsJsonPrimitive().isBoolean() || flag.getAsBoolean();
    }

    public void prepare(Minecraft client, net.minecraft.world.entity.player.Player player) {
        nativePasses++;
        current = expected = drawnCells = 0;
        if (player != client.player) return;
        expected = forecast(client, app.hudPreview().effective(app.configs()).config());
        var hunger = app.foodInfo().hunger();
        current = hunger == null ? 0 : hunger;
    }

    public int forecast(Minecraft client, HudConfig view) {
        if (APPLE_SKIN || !app.configs().current().enabled || !enabled(view) || !app.registry().active(app.foodInfo())) return 0;
        var food = app.foodInfo();
        int hand = food.previewHand(client);
        if (hand < 0 || !food.permitted(food.value(hand))) return 0;
        var prediction = food.prediction(food.value(hand));
        return prediction.hunger() == null ? 0 : prediction.hunger();
    }

    public void cell(GuiGraphicsExtractor graphics, Identifier empty, int x, int y, int cell) {
        if (previewCell(graphics, empty.getPath().endsWith("_hunger"), x, y, cell, current, expected)) drawnCells++;
    }

    public int drawnCells() { return drawnCells; }
    public int predictedHunger() { return expected; }

    public static boolean previewCell(GuiGraphicsExtractor graphics, boolean hungerEffect, int x, int y,
                                      int cell, int current, int expected) {
        if (gain(cell, current, expected) == 0) return false;
        var sprite = expected >= cell * 2 + 2 ? (hungerEffect ? FULL_HUNGER : FULL) : (hungerEffect ? HALF_HUNGER : HALF);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 9, 9, 0.65f);
        return true;
    }

    public static int gain(int cell, int current, int expected) {
        int start = cell * 2;
        return Math.max(0, Math.clamp(expected - start, 0, 2) - Math.clamp(current - start, 0, 2));
    }
}
