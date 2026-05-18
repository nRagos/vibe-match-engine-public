package com.vibematch.service.support;

import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Utility methods for cleaning and normalising emotion score maps.
 * <p>
 * The matching model expects all {@link ProfileEmotions} axes to be present and
 * represented as non-negative values. This helper centralises that boundary logic
 * before scores are stored in an {@link EmotionVector}.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
public class EmotionScoreNormalizer {

    private EmotionScoreNormalizer() {
    }

    /**
     * Returns a complete score map whose values sum to 1.0 when any input score exists.
     *
     * @param scores raw, possibly sparse emotion score map
     * @return complete normalised score map
     */
    public static EnumMap<ProfileEmotions, Double> normalise(Map<ProfileEmotions, Double> scores) {
        EnumMap<ProfileEmotions, Double> cleanedScores = zeroScores();
        double total = 0.0;

        if (scores != null) {
            for (ProfileEmotions emotion : ProfileEmotions.values()) {
                double score = Optional.ofNullable(scores.get(emotion)).orElse(0.0);
                validateEmotionScore(emotion, score);
                cleanedScores.put(emotion, score);
                total += score;
            }
        }

        if (total == 0.0) {
            return cleanedScores;
        }

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            cleanedScores.put(emotion, cleanedScores.get(emotion) / total);
        }

        return cleanedScores;
    }

    /**
     * Clamps a numeric score into the inclusive range 0.0 to 1.0.
     */
    public static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    /**
     * Converts a score map into an {@link EmotionVector} with normalised weights.
     */
    public static EmotionVector toNormalisedEmotionVector(Map<ProfileEmotions, Double> scores) {
        EmotionVector vector = EmotionVector.builder().build();
        EnumMap<ProfileEmotions, Double> normalisedScores = normalise(scores);

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            vector.setWeight(emotion, normalisedScores.get(emotion));
        }

        return vector;
    }

    /**
     * Creates a complete emotion score map with every axis initialised to zero.
     */
    public static EnumMap<ProfileEmotions, Double> zeroScores() {
        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            scores.put(emotion, 0.0);
        }
        return scores;
    }

    /**
     * Rejects invalid score values before they can enter the emotional profile model.
     */
    private static void validateEmotionScore(ProfileEmotions emotion, double score) {
        if (Double.isNaN(score) || Double.isInfinite(score) || score < 0.0) {
            throw new IllegalArgumentException("Invalid score for " + emotion + ": " + score);
        }
    }
}
