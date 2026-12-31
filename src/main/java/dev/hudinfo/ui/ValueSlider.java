package dev.hudinfo.ui;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** Reusable property control; editor extensions don't need new input plumbing. */
public final class ValueSlider extends AbstractSliderButton {
    private final String key;
    private final double min;
    private double max;
    private final double step;
    private final DoubleConsumer setter;
    private StudioChrome chrome;
    private boolean compact;

    public ValueSlider(int x, int y, int width, String key, double min, double max, double step, double initial, DoubleConsumer setter) {
        super(x, y, width, 20, Component.empty(), max > min ? (initial - min) / (max - min) : 0);
        this.key = key;
        this.min = min;
        this.max = max;
        this.step = step;
        this.setter = setter;
        updateMessage();
    }
    public void setMaximum(double maximum, double current) {
        max = Math.max(min, maximum);
        value = max > min ? Math.clamp((current - min) / (max - min), 0, 1) : 0;
        active = max > min;
        updateMessage();
    }
    String propertyKey() { return key; }
    double minimum() { return min; }
    double maximum() { return max; }
    double step() { return step; }
    void setAmount(double amount) {
        value = max > min ? Math.clamp((amount - min) / (max - min), 0, 1) : 0;
        updateMessage();
        applyValue();
    }
    double amount() { return quantize(min + value * (max - min), min, max, step); }
    static double quantize(double value, double min, double max, double step) {
        return Math.clamp(Math.round(value / step) * step, min, max);
    }
    ValueSlider compact() { compact = true; return this; }
    boolean isCompact() { return compact; }
    @Override protected void updateMessage() {
        setMessage(Component.translatable(key, String.format(Locale.ROOT, step >= 1 ? "%.0f" : "%.2f", amount())));
    }
    ValueSlider studioChrome(StudioChrome style) {
        chrome = style;
        return this;
    }

    @Override public void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mx, int my, float delta) {
        if (chrome == null) super.extractWidgetRenderState(graphics, mx, my, delta);
        else chrome.slider(graphics, this, value);
    }

    @Override protected void applyValue() { setter.accept(amount()); }
}
