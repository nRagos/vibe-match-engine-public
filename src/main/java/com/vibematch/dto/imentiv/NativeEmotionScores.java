package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.*;

/** Bounded native vocabulary; public VibeMatch results only expose mapped canonical scores. */
public abstract class NativeEmotionScores {
    private final Map<String, Double> values;
    protected NativeEmotionScores(Map<String, Double> values) {
        if (values == null || values.size() > 128) throw new IllegalArgumentException("Invalid native score object");
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }
    @JsonValue public Map<String, Double> values() { return values; }
    @Override public boolean equals(Object other) {
        return other != null && other.getClass() == getClass() && values.equals(((NativeEmotionScores) other).values);
    }
    @Override public int hashCode() { return values.hashCode(); }
}
