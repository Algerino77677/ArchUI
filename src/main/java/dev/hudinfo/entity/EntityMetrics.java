package dev.hudinfo.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Unknown values stay null rather than becoming a plausible zero. No Minecraft state. */
public record EntityMetrics(Double health, Double maximumHealth, Double armor, Double toughness,
        Double absorption, double distance) {
    public EntityMetrics {
        health = available(health);
        maximumHealth = available(maximumHealth);
        if (maximumHealth != null && maximumHealth == 0) maximumHealth = null;
        armor = available(armor);
        toughness = available(toughness);
        absorption = available(absorption);
        distance = Double.isFinite(distance) && distance >= 0 ? Math.round(distance * 10) / 10.0 : 0;
    }
    public static Double available(Double value) { return value != null && Double.isFinite(value) && value >= 0 ? value : null; }
    public boolean hasHealthRatio() { return health != null && maximumHealth != null; }
    public double fraction() { return hasHealthRatio() ? Math.clamp(health / maximumHealth, 0, 1) : 0; }
    public int percentage() { return (int) Math.round(fraction() * 100); }
    public static String number(double value) { return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
}
