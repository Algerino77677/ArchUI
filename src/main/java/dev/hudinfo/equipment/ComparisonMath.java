package dev.hudinfo.equipment;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ComparisonMath {
    private ComparisonMath() {}
    public static String number(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite comparison");
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
    public static double delta(double candidate, double equipped) {
        if (!Double.isFinite(candidate) || !Double.isFinite(equipped)) return Double.NaN;
        return candidate - equipped;
    }
    public static String signed(double value) {
        String number = number(value);
        if (value != 0 && number.equals("0")) return (value > 0 ? "+" : "-") + "<0.01";
        return value > 0 && !number.equals("0") ? "+" + number : number;
    }
}
