package dev.hudinfo.effect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Threshold crossings, aggregated cooldown and state only for currently active registry IDs. */
public final class EffectWarnings {
    private record Seen(Integer ticks, boolean warned) {}
    private final Map<String, Seen> seen = new HashMap<>();
    private final Set<String> pending = new LinkedHashSet<>();
    private boolean initialized, enabled;
    private int threshold, cooldown;
    public List<String> update(List<EffectState.Entry> entries, boolean enabled, int seconds, boolean canNotify) {
        return update(entries,enabled,seconds,canNotify,20);
    }
    public List<String> update(List<EffectState.Entry> entries, boolean enabled, int seconds, boolean canNotify, double tickRate) {
        if(!Double.isFinite(tickRate) || tickRate<=0) { clear();return List.of(); }
        int limit = (int)Math.ceil(seconds * tickRate);
        boolean baseline = !initialized || this.enabled != enabled || threshold != limit;
        this.enabled = enabled; threshold = limit; initialized = true;
        if (cooldown > 0) cooldown--;
        if (baseline || !enabled) pending.clear();
        var active = new java.util.HashSet<String>();
        for (var entry : entries) {
            var value = entry.value(); String id = value.id(); active.add(id);
            Seen old = seen.get(id); Integer ticks = value.ticks();
            boolean low = ticks != null && ticks > 0 && ticks <= limit;
            boolean warned = !baseline && old != null && old.warned;
            if (ticks == null || ticks > limit + tickRate) { warned = false; pending.remove(id); }
            if (enabled && !baseline && low && !warned && (old == null || old.ticks == null || old.ticks > limit)) {
                pending.add(id); warned = true;
            }
            if (baseline && low) warned = true; // Enabling or changing the threshold never creates an artificial crossing.
            if (!low) pending.remove(id);
            seen.put(id, new Seen(ticks, warned));
        }
        seen.keySet().retainAll(active); pending.retainAll(active);
        if (!enabled || !canNotify || cooldown != 0 || pending.isEmpty()) return List.of();
        var result = new ArrayList<>(pending); pending.clear(); cooldown = (int)Math.ceil(Math.max(20,tickRate)*4);
        return List.copyOf(result);
    }
    public int trackedCount() { return seen.size(); }
    public void clear() { seen.clear(); pending.clear(); initialized = false; cooldown = 0; }
}
