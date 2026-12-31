package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.ConfigDocument;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.theme.ThemeId;
import dev.hudinfo.theme.ThemeStyle;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ThemeScreen extends ConfigScreen {
    private int offset;
    private final java.util.Map<String, EditBox> colors = new java.util.LinkedHashMap<>();
    private static final java.util.List<String> FIELDS = java.util.List.of(
        "hudinfo.color.background", "hudinfo.color.text", "hudinfo.color.accent", "hudinfo.color.border",
        "hudinfo.background_opacity", "hudinfo.text_opacity", "hudinfo.padding", "hudinfo.text_scale",
        "hudinfo.border_width", "hudinfo.indicator_opacity", "hudinfo.shadow", "hudinfo.reset_style");

    public ThemeScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> onSave) {
        super("hudinfo.customize", app, parent, initial, onSave);
    }

    void focusProperty(String key) {
        int index = FIELDS.indexOf(key);
        if (index >= 0) {
            offset = index / 2;
            rebuildWidgets();
        }
        if (colors.containsKey(key)) setInitialFocus(colors.get(key));
        else focusSetting(key);
    }

    private int rows() { return Math.max(1, Math.min(6, (height - 155) / 24)); }

    private void scroll(int steps) {
        int next = Math.clamp(offset + steps, 0, 6 - rows());
        if (next != offset) {
            offset = next;
            rebuildWidgets();
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y >= 96 && y < height - 49 && vertical != 0 && rows() < 6) {
            scroll(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override protected void init() {
        colors.clear();
        offset = Math.clamp(offset, 0, 6 - rows());
        ThemeStyle s = draft.customStyle;
        int x = width / 2 - 140;
        button(x, 25, 280, Component.translatable("hudinfo.theme.select", Component.translatable(draft.theme.translationKey())),
            () -> { draft.theme = draft.theme.next(); rebuildWidgets(); });
        for (int row = offset; row < offset + rows(); row++) {
            int y = 96 + (row - offset) * 24;
            int right = x + 142;
            switch (row) {
                case 0 -> {
                    color(x, y, FIELDS.get(0), s.background, value -> s.background = value);
                    color(right, y, FIELDS.get(1), s.text, value -> s.text = value);
                }
                case 1 -> {
                    color(x, y, FIELDS.get(2), s.accent, value -> s.accent = value);
                    color(right, y, FIELDS.get(3), s.border, value -> s.border = value);
                }
                case 2 -> {
                    slider(x, y, FIELDS.get(4), 0, 1, .05, () -> s.backgroundOpacity, value -> s.backgroundOpacity = value);
                    slider(right, y, FIELDS.get(5), 0, 1, .05, () -> s.textOpacity, value -> s.textOpacity = value);
                }
                case 3 -> {
                    slider(x, y, FIELDS.get(6), 2, 16, 1, () -> s.padding, value -> s.padding = (int) value);
                    slider(right, y, FIELDS.get(7), .5, 2, .05, () -> s.textScale, value -> s.textScale = value);
                }
                case 4 -> {
                    slider(x, y, FIELDS.get(8), 0, 3, 1, () -> s.borderWidth, value -> s.borderWidth = (int) value);
                    slider(right, y, FIELDS.get(9), 0, 1, .05, () -> s.indicatorOpacity, value -> s.indicatorOpacity = value);
                }
                case 5 -> {
                    button(x, y, 138, Component.translatable(FIELDS.get(10), Component.translatable(s.textShadow ? "options.on" : "options.off")),
                        () -> { s.textShadow = !s.textShadow; draft.theme = ThemeId.CUSTOM; rebuildWidgets(); });
                    button(right, y, 138, Component.translatable(FIELDS.get(11)), () -> { resetStyle(); rebuildWidgets(); });
                }
            }
        }
        if (rows() < 6) {
            button(x, height - 61, 138, Component.literal("↑"), () -> scroll(-1)).active = offset > 0;
            button(x + 142, height - 61, 138, Component.literal("↓"), () -> scroll(1)).active = offset + rows() < 6;
        }
        footer();
    }
    private void slider(int x, int y, String key, double min, double max, double step, DoubleSupplier current, DoubleConsumer setter) {
        addRenderableWidget(valueSlider(x, y, 138, key, min, max, step, current.getAsDouble(), value -> {
            double before = current.getAsDouble();
            setter.accept(value);
            if (Double.compare(before, current.getAsDouble()) != 0) draft.theme = ThemeId.CUSTOM;
        }));
    }
    private void color(int x, int y, String key, String value, Consumer<String> setter) {
        EditBox box = new EditBox(font, x + 70, y, 68, 20, Component.translatable(key));
        box.setMaxLength(6);
        box.setValue(value);
        box.setTooltip(Tooltip.create(Component.translatable(key).append(Component.translatable("hudinfo.color.help"))));
        String[] accepted = {value};
        editText(box, text -> {
            boolean valid = text.matches("[0-9a-fA-F]{6}");
            box.setTextColor(valid ? 0xFFFFFFFF : 0xFFFF7777);
            if (valid && !accepted[0].equalsIgnoreCase(text)) {
                accepted[0] = text.toUpperCase(java.util.Locale.ROOT);
                setter.accept(accepted[0]);
                draft.theme = ThemeId.CUSTOM;
            }
        });
        colors.put(key, addRenderableWidget(box));
    }
    private void resetStyle() {
        var before = ConfigDocument.write(draft).get("customStyle");
        draft.customStyle = ThemeStyle.modern();
        if (!before.equals(ConfigDocument.write(draft).get("customStyle"))) draft.theme = ThemeId.CUSTOM;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xF0101723);
        app.hud().sample(g, draft, width / 2 - 128, 47, 256, 44);
        super.extractRenderState(g, mx, my, delta);
        for (var entry : colors.entrySet()) {
            var box = entry.getValue();
            var text = box.getValue();
            int color = text.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(text, 16) | 0xFF000000 : 0xFFFF7777;
            g.fill(box.getX() - 68, box.getY() + 5, box.getX() - 57, box.getY() + 16, color);
            var label = font.plainSubstrByWidth(Component.translatable(entry.getKey()).getString(), 53);
            g.text(font, Component.literal(label), box.getX() - 54, box.getY() + 6, 0xFFFFFFFF, false);
        }
        heading(g);
        g.text(font, Component.translatable("hudinfo.studio.scope.global"), width / 2 - 140, 9, 0xFFB8C8DF, false);
    }
}