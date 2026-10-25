package com.vibematch.service.support;

import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.CreatorEmotionalProfileBuilder;
import java.util.*;

/** Canonical eight-axis boundaries. Missing measurements never become synthetic zeroes. */
public final class EmotionProfiles {
    private EmotionProfiles() {}
    public static boolean isCurrent(EmotionalProfile profile) {
        return isValid(profile) && CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION.equals(profile.getEmotionalModel());
    }
    public static boolean isValid(EmotionalProfile profile) {
        if (profile == null || profile.getEmotions() == null) return false;
        var values = profile.getEmotions().getEmotionWeights();
        return values.size() == 8 && values.values().stream().allMatch(EmotionProfiles::isUnit)
                && values.values().stream().anyMatch(v -> v > 0);
    }
    public static boolean isUnit(Double value) {
        return value != null && Double.isFinite(value) && value >= 0 && value <= 1;
    }
    public static Map<String, Double> named(Map<ProfileEmotions, Double> scores) {
        Map<String, Double> result = new LinkedHashMap<>();
        for (var emotion : ProfileEmotions.values()) result.put(emotion.name().toLowerCase(Locale.ROOT), scores.get(emotion));
        return result;
    }
    public static Map<ProfileEmotions, Double> typed(Map<String, Double> scores) {
        var result = new EnumMap<ProfileEmotions, Double>(ProfileEmotions.class);
        for (var emotion : ProfileEmotions.values()) {
            Double value = scores.get(emotion.name().toLowerCase(Locale.ROOT));
            if (value != null) {
                if (!isUnit(value)) throw new IllegalArgumentException("Invalid strength for " + emotion);
                result.put(emotion, value);
            }
        }
        return result;
    }
}
