package com.vibematch.service.mapper;

import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.support.EmotionProfiles;
import java.util.*;

/**
 * Maps supported Imentiv labels into the canonical eight-emotion vocabulary.
 * <p>
 * This versioned engineering crosswalk preserves independent intensities. Aliases
 * mapping to the same axis use the maximum contribution instead of being summed,
 * and unsupported or missing labels supply no measurement. The audio vocabulary
 * is deliberately narrower than the text vocabulary.
 * </p>
 *
 * @author Gabriel Chetty
 */
public final class ImentivPlutchikMapping {
    public static final String VERSION = "imentiv-plutchik-max-v1";
    private static final Map<String, Map<ProfileEmotions, Double>> TEXT = table();
    private static final Set<String> AUDIO = Set.of("happy", "joy", "sad", "sadness", "angry", "anger", "fear", "surprise", "disgust");
    private ImentivPlutchikMapping() {}

    private static Map<String, Map<ProfileEmotions, Double>> table() {
        Map<String, Map<ProfileEmotions, Double>> rows = new LinkedHashMap<>();
        for (var e : ProfileEmotions.values()) rows.put(e.name().toLowerCase(Locale.ROOT), Map.of(e, 1.0));
        add(rows, ProfileEmotions.JOY, "happy", "amusement", "relief");
        add(rows, ProfileEmotions.TRUST, "admiration", "approval", "caring", "gratitude");
        add(rows, ProfileEmotions.FEAR, "nervousness");
        add(rows, ProfileEmotions.SADNESS, "sad", "grief", "disappointment");
        add(rows, ProfileEmotions.ANGER, "angry", "annoyance");
        add(rows, ProfileEmotions.ANTICIPATION, "desire");
        rows.put("love", Map.of(ProfileEmotions.JOY, .5, ProfileEmotions.TRUST, .5));
        rows.put("optimism", Map.of(ProfileEmotions.JOY, .5, ProfileEmotions.ANTICIPATION, .5));
        rows.put("excitement", Map.of(ProfileEmotions.JOY, .5, ProfileEmotions.ANTICIPATION, .5));
        rows.put("remorse", Map.of(ProfileEmotions.SADNESS, .5, ProfileEmotions.DISGUST, .5));
        return Collections.unmodifiableMap(rows);
    }
    private static void add(Map<String, Map<ProfileEmotions, Double>> rows, ProfileEmotions target, String... names) {
        for (String name : names) rows.put(name, Map.of(target, 1.0));
    }
    public static Map<ProfileEmotions, Double> text(Map<String, Double> raw) { return map(raw, false); }
    public static Map<ProfileEmotions, Double> audio(Map<String, Double> raw) { return map(raw, true); }
    private static Map<ProfileEmotions, Double> map(Map<String, Double> raw, boolean audio) {
        var result = new EnumMap<ProfileEmotions, Double>(ProfileEmotions.class);
        raw.forEach((label, value) -> {
            if (value == null) return;
            if (!EmotionProfiles.isUnit(value)) throw new IllegalArgumentException("Invalid Imentiv score");
            String key = label.toLowerCase(Locale.ROOT);
            if (audio && !AUDIO.contains(key)) return;
            TEXT.getOrDefault(key, Map.of()).forEach((emotion, weight) -> result.merge(emotion, value * weight, Math::max));
        });
        return result;
    }
    /** Nullable native fields remain unmeasured; expanded label sets stay private. */
    public static Map<String, Double> nativeScores(com.vibematch.dto.imentiv.NativeEmotionScores scores) {
        Map<String, Double> result = new LinkedHashMap<>();
        if (scores != null) scores.values().forEach((key, value) -> { if (value != null) result.put(key, value); });
        return result;
    }
}
