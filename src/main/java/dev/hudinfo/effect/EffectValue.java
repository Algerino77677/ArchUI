package dev.hudinfo.effect;

/** Detached, screen-independent data. IDs use the standard registry/GUI atlas, never copied textures. */
public record EffectValue(String id, String name, Category category, Integer level, Integer ticks, boolean infinite, String sprite, double ticksPerSecond) {
    public enum Category { BENEFICIAL, HARMFUL, NEUTRAL }
    public EffectValue {
        java.util.Objects.requireNonNull(id); java.util.Objects.requireNonNull(name); java.util.Objects.requireNonNull(category);
        if (level != null && level <= 0) level = null;
        if (ticks != null && ticks < 0) ticks = null;
        if (infinite) ticks = null;
        if (!Double.isFinite(ticksPerSecond) || ticksPerSecond <= 0) ticksPerSecond = Double.NaN;
    }
    public EffectValue(String id,String name,Category category,Integer level,Integer ticks,boolean infinite,String sprite) {
        this(id,name,category,level,ticks,infinite,sprite,20);
    }
    public boolean sameDisplay(EffectValue other) {
        return other != null && id.equals(other.id) && name.equals(other.name) && category == other.category
            && java.util.Objects.equals(level, other.level) && java.util.Objects.equals(sprite, other.sprite)
            && infinite == other.infinite && java.util.Objects.equals(EffectTime.seconds(ticks,ticksPerSecond), EffectTime.seconds(other.ticks,other.ticksPerSecond));
    }
}
