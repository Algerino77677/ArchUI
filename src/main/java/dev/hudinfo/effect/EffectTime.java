package dev.hudinfo.effect;

/** Uses only observed Minecraft ticks. No wall clock, interpolation or independent countdown. */
public final class EffectTime {
    private EffectTime() {}
    public static Long seconds(Integer ticks) { return seconds(ticks,20); }
    public static Long seconds(Integer ticks,double tickRate) {
        if(ticks==null || ticks<0 || !Double.isFinite(tickRate) || tickRate<=0) return null;
        double seconds=Math.ceil(ticks/tickRate);
        return seconds>=Long.MAX_VALUE ? null : (long)seconds;
    }
    public static String format(Integer ticks, boolean infinite, String secondsSuffix, String unknown) {
        return format(ticks,infinite,20,secondsSuffix,unknown);
    }
    public static String format(Integer ticks, boolean infinite, double tickRate, String secondsSuffix, String unknown) {
        if (infinite) return "∞";
        Long total = seconds(ticks,tickRate);
        if (total == null) return unknown;
        if (total < 60) return total + secondsSuffix;
        long seconds = total % 60, minutes = total / 60 % 60, hours = total / 3600;
        return hours > 0 ? hours + ":" + two(minutes) + ":" + two(seconds) : total / 60 + ":" + two(seconds);
    }
    private static String two(long value) { return value < 10 ? "0" + value : Long.toString(value); }
}
