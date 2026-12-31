package dev.hudinfo.entity;

import java.util.Objects;

/** One detached value; the caller supplies monotonic time. Never retains entities or worlds. */
public final class TargetMemory<T> {
    private T snapshot;
    private long seenAt;
    private boolean stale;
    public T snapshot() { return snapshot; }
    public boolean stale() { return stale; }
    public boolean accept(T next, long now) {
        boolean changed = stale || !Objects.equals(snapshot, next);
        if (changed) snapshot = next;
        seenAt = now;
        stale = false;
        return changed;
    }
    public boolean miss(long now, long delayMillis) {
        if (snapshot == null) return false;
        if (delayMillis <= 0 || now - seenAt >= Math.min(3000, delayMillis)) return clear();
        boolean changed = !stale;
        stale = true;
        return changed;
    }
    public boolean clear() {
        boolean changed = snapshot != null || stale;
        snapshot = null; stale = false; seenAt = 0;
        return changed;
    }
}
