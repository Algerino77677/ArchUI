package dev.hudinfo.entity;

/**
 * Explicit snapshot boundary for future reliable effect sources. An empty client map is NOT
 * evidence of no effects. In 26.3 ordinary observers receive no complete target effect list;
 * passenger packets are recipient-specific and do not establish general availability.
 * No effect polling, inference, retained MobEffectInstance or server-side lookup is performed.
 */
public enum TargetEffectAvailability { UNAVAILABLE }
