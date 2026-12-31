package dev.hudinfo.hud;

import java.util.Locale;

public enum Anchor {
    TOP_LEFT(0, 0), TOP(0.5, 0), TOP_RIGHT(1, 0),
    LEFT(0, 0.5), CENTER(0.5, 0.5), RIGHT(1, 0.5),
    BOTTOM_LEFT(0, 1), BOTTOM(0.5, 1), BOTTOM_RIGHT(1, 1);
    public final double x;
    public final double y;
    Anchor(double x, double y) { this.x = x; this.y = y; }
    public Anchor next() { return values()[(ordinal() + 1) % values().length]; }
    public String translationKey() { return "hudinfo.anchor." + name().toLowerCase(Locale.ROOT); }
}
