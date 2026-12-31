package dev.hudinfo.equipment;

import net.minecraft.world.item.ItemStack;

/** Nonnegative values with overflow-safe subtraction; null means no meaningful durability. */
public record Durability(int remaining, int maximum) {
    /** Native durability values before display clamping. A null read means the stack has no durability. */
    public record Raw(int maximum, int damage) {
        public long remaining() { return subtractDamage(maximum, damage); }
    }

    public static Raw read(ItemStack stack) {
        if (!stack.isDamageableItem()) return null;
        return new Raw(stack.getMaxDamage(), stack.getDamageValue());
    }

    public static Durability of(ItemStack stack) {
        var raw = read(stack);
        return raw == null ? null : display(raw.maximum(), raw.remaining());
    }

    public static Durability of(boolean damageable, int maximum, int damage) {
        return damageable ? display(maximum, subtractDamage(maximum, damage)) : null;
    }

    private static long subtractDamage(int maximum, int damage) { return (long) maximum - damage; }

    private static Durability display(int maximum, long remaining) {
        if (maximum <= 0) return null;
        return new Durability((int) Math.clamp(remaining, 0L, maximum), maximum);
    }

    public double fraction() { return (double) remaining / maximum; }
    public int percent() { return (int) Math.round(fraction() * 100); }
    /** Preserve the distinction between a nearly worn out tool and zero durability. */
    public String displayPercent() { return displayPercent(fraction()); }
    public static String displayPercent(double fraction) {
        long shown = Math.round(fraction * 100);
        if (shown == 0 && fraction > 0) return "<1";
        if (shown == 100 && fraction < 1) return ">99";
        return Long.toString(shown);
    }
    public boolean low(int threshold) { return (long) remaining * 100 <= (long) maximum * threshold; }
    public String color(int threshold) { return low(threshold) ? "FF6868" : fraction() <= .5 ? "FFD166" : "7EE787"; }
    public String color(int low, int critical) { return low(critical) ? "FF4040" : color(low); }
    public int severity(int low, int critical) { return low(critical) ? 2 : low(low) ? 1 : 0; }
}
