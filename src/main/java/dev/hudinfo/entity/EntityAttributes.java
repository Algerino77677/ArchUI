package dev.hudinfo.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Raw synchronized attribute values, not speed in blocks/s or predicted damage. */
public record EntityAttributes(Double movementSpeed, Double attackDamage, Double attackSpeed, Double knockbackResistance) {
    public static final EntityAttributes EMPTY = new EntityAttributes(null, null, null, null);
    public EntityAttributes {
        movementSpeed = finite(movementSpeed); attackDamage = finite(attackDamage);
        attackSpeed = finite(attackSpeed); knockbackResistance = finite(knockbackResistance);
    }
    public static Double finite(Double value) { return value != null && Double.isFinite(value) ? value : null; }
    public boolean hasValues() { return movementSpeed != null || attackDamage != null || attackSpeed != null || knockbackResistance != null; }
    public static String number(double value) {
        // Three decimals retain typical movement values such as 0.23 and effect modifiers.
        if (value != 0 && Math.abs(value) < .001) return BigDecimal.valueOf(value).stripTrailingZeros().toString();
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
