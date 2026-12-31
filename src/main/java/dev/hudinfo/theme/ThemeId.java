package dev.hudinfo.theme;

import java.util.Locale;

public enum ThemeId {
    VANILLA, MODERN, CUSTOM;
    public String translationKey() { return "hudinfo.theme." + name().toLowerCase(Locale.ROOT); }
    public ThemeId next() { return values()[(ordinal() + 1) % values().length]; }
}
