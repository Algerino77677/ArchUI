package dev.hudinfo.module;

import java.util.Objects;
import net.minecraft.resources.Identifier;

/** Immutable projection of a single observed information field. It cannot retain a world or item. */
public record InformationField(String id, Subject subject, long worldEpoch, int menuId, long observedTick,
                               String units, Source source, Availability availability, String value) {
    public record Subject(Identifier dimension, String kind, String key) {
        public Subject {
            Objects.requireNonNull(dimension);
            Objects.requireNonNull(kind);
            Objects.requireNonNull(key);
        }
    }

    public enum Source { CLIENT_OBSERVATION, INTEGRATED_SERVER_READ_ONLY, LOCAL_PREDICTION, CONDITIONAL_ESTIMATE, UNKNOWN }
    public enum Availability { AVAILABLE, STALE, UNAVAILABLE }

    public InformationField {
        Objects.requireNonNull(id);
        Objects.requireNonNull(subject);
        Objects.requireNonNull(units);
        Objects.requireNonNull(source);
        Objects.requireNonNull(availability);
        if ((availability == Availability.UNAVAILABLE) != (value == null)
                || (source == Source.UNKNOWN && value != null)) {
            throw new IllegalArgumentException("Inconsistent source or availability: " + id);
        }
    }
}
