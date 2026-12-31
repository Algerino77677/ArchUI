package dev.hudinfo.effect;

import dev.hudinfo.config.EffectOptions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One bounded-by-active-effects snapshot; no game objects. Suitable for other future views. */
public final class EffectState {
    public record Entry(EffectValue value, int observedMaximum) {
        public double fraction() { return value.ticks() == null || observedMaximum <= 0 ? 0 : Math.clamp(value.ticks() / (double) observedMaximum, 0, 1); }
    }
    private Map<String, Entry> entries = Map.of();
    private List<Entry> ordered = List.of();
    private long displayRevision;
    private long sorts;
    public List<Entry> ordered() { return ordered; }
    public Entry get(String id) { return entries.get(id); }
    public long displayRevision() { return displayRevision; }
    public long sorts() { return sorts; }
    public void update(List<EffectValue> values, EffectOptions options) {
        var next = new LinkedHashMap<String, Entry>();
        for (var value : values) {
            Entry old = entries.get(value.id());
            int ticks = value.ticks() == null ? 0 : value.ticks();
            boolean renewed = old == null || !java.util.Objects.equals(old.value.level(), value.level()) || old.value.ticks() == null
                || ticks > old.value.ticks();
            int maximum = renewed ? ticks : old.observedMaximum;
            next.put(value.id(), old != null && old.value.equals(value) && old.observedMaximum == maximum ? old : new Entry(value, maximum));
        }
        var candidates = new ArrayList<Entry>(next.size());
        // Retain the previous order before checking for a real inversion. Ordinary countdown needs no sort.
        for (var old : ordered) if (next.containsKey(old.value.id())) candidates.add(next.get(old.value.id()));
        for (var entry : next.values()) if (!entries.containsKey(entry.value.id())) candidates.add(entry);
        Comparator<Entry> comparator = comparator(options);
        for (int i=1; i<candidates.size(); i++) if (comparator.compare(candidates.get(i-1), candidates.get(i)) > 0) {
            candidates.sort(comparator); sorts++; break;
        }
        boolean changed = ordered.size() != candidates.size();
        if (!changed) for (int i=0; i<ordered.size(); i++) if (!ordered.get(i).value.sameDisplay(candidates.get(i).value)) { changed = true; break; }
        if (changed) displayRevision++;
        entries = next.isEmpty() ? Map.of() : next;
        if (!ordered.equals(candidates)) ordered = List.copyOf(candidates);
    }
    private static Comparator<Entry> comparator(EffectOptions options) {
        Comparator<Entry> byId = Comparator.comparing(e -> e.value.id());
        Comparator<Entry> byName = Comparator.comparing(e -> e.value.name(), String.CASE_INSENSITIVE_ORDER);
        Comparator<Entry> selected = switch (options.sorting()) {
            case REGISTRY -> byId;
            case NAME -> byName.thenComparing(byId);
            case CATEGORY -> Comparator.comparing((Entry e) -> e.value.category()).thenComparing(byName).thenComparing(byId);
            case DURATION -> Comparator.comparingLong((Entry e) -> e.value.infinite() ? Long.MAX_VALUE - 1
                : e.value.ticks() == null ? Long.MAX_VALUE : e.value.ticks().longValue()).thenComparing(byId);
        };
        return options.groupByCategory() ? Comparator.comparing((Entry e) -> e.value.category()).thenComparing(selected) : selected;
    }
    public void clear() { if (!ordered.isEmpty()) displayRevision++; entries = Map.of(); ordered = List.of(); }
}
