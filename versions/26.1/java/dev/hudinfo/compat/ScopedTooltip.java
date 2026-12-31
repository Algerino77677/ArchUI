package dev.hudinfo.compat;

/** Scope obstacles around the native tooltip submission in 26.1. */
public interface ScopedTooltip {
    void hudinfo$withObstacles(Runnable submit);
}
