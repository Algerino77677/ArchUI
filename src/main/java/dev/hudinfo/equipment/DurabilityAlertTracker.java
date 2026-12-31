package dev.hudinfo.equipment;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded memory, exact thresholds and repair hysteresis. No clocks, game objects or render callbacks. */
public final class DurabilityAlertTracker<K> {
    private record State(int announced, int low, int critical) {}
    private final Map<K, State> states = new LinkedHashMap<>(64, .75f, true);
    public int observe(K key, Durability durability, int low, int critical, boolean enabled) {
        if (durability == null) return 0;
        int severity = durability.severity(low, critical);
        State previous = states.get(key);
        boolean changedThreshold = previous != null && (previous.low != low || previous.critical != critical);
        int announced = previous == null ? 0 : previous.announced;
        // Only an actual repair above the low band rearms. Equipping/swapping does not.
        if (!durability.low(Math.min(100, low + 2))) announced = 0;
        int event = enabled && !changedThreshold && severity > announced ? severity : 0;
        if (!enabled || changedThreshold) announced = severity;
        else announced = Math.max(announced, severity);
        states.put(key, new State(announced, low, critical));
        while (states.size() > 64) states.remove(states.keySet().iterator().next());
        return event;
    }
    public int observeAbsolute(K key,Durability durability,int low,int critical,boolean enabled){if(durability==null)return 0;critical=Math.min(low,critical);int severity=durability.remaining()<=critical?2:durability.remaining()<=low?1:0;State previous=states.get(key);int lowTag=-low-1,criticalTag=-critical-1;boolean changed=previous!=null&&(previous.low!=lowTag||previous.critical!=criticalTag);int announced=previous==null?0:previous.announced;if(durability.remaining()>low+2)announced=0;int event=enabled&&!changed&&severity>announced?severity:0;announced=!enabled||changed?severity:Math.max(announced,severity);states.put(key,new State(announced,lowTag,criticalTag));while(states.size()>64)states.remove(states.keySet().iterator().next());return event;}
    public void clear() { states.clear(); }
    public int size() { return states.size(); }
}
