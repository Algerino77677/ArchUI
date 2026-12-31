package dev.hudinfo.theme;

import dev.hudinfo.config.HudConfig;

public final class ThemeStyle {
    public String background = "161C28";
    public String text = "F1F5F9";
    public String accent = "67E8C1";
    public String border = "526176";
    public double backgroundOpacity = 0.8;
    public double textOpacity = 1;
    public double indicatorOpacity = 1;
    public int padding = 6;
    public double textScale = 1;
    public int borderWidth = 1;
    public boolean textShadow = false;

    public static ThemeStyle modern() { return new ThemeStyle(); }
    public static ThemeStyle vanilla() {
        ThemeStyle style = new ThemeStyle();
        style.background = "000000";
        style.text = "FFFFFF";
        style.accent = "80FF20";
        style.backgroundOpacity = 0.45;
        style.padding = 4;
        style.borderWidth = 0;
        style.textShadow = true;
        return style;
    }

    public void validate() {
        background = validColor(background, "161C28");
        text = validColor(text, "F1F5F9");
        accent = validColor(accent, "67E8C1");
        border = validColor(border, "526176");
        backgroundOpacity = HudConfig.clamp(backgroundOpacity, 0, 1, 0.8);
        textOpacity = HudConfig.clamp(textOpacity, 0, 1, 1);
        indicatorOpacity = HudConfig.clamp(indicatorOpacity, 0, 1, 1);
        padding = Math.clamp(padding, 2, 16);
        textScale = HudConfig.clamp(textScale, 0.5, 2, 1);
        borderWidth = Math.clamp(borderWidth, 0, 3);
    }

    public String deltaColor(int direction) {
        return direction > 0 ? accent : direction < 0 ? "FF6868" : text;
    }

    public static String validColor(String value, String fallback) {
        return value != null && value.matches("[0-9a-fA-F]{6}") ? value : fallback;
    }
    public static int argb(String rgb, double opacity) {
        return ((int) Math.round(Math.clamp(opacity, 0, 1) * 255) << 24) | Integer.parseInt(rgb, 16);
    }
}
