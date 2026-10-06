package com.vibematch.service.support;

import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Utility methods for cleaning emotion score maps and converting them into vectors.
 * <p>
 * The matching model expects all {@link ProfileEmotions} axes to be present and
 * represented as values from {@code 0.0} to {@code 1.0}. This helper centralises
 * that boundary logic before scores are stored in an {@link EmotionVector} and
 * keeps the distinction between relative compositions and independent intensities
 * explicit at each call site.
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
     * Returns a complete map of independent emotion intensities.
     * <p>
     * Unlike {@link #normalise(Map)}, this method does not divide one emotion by
     * the combined score of the others. Every axis retains its own {@code 0.0} to
     * {@code 1.0} meaning, allowing several emotions to be strong simultaneously.
     * </p>
     *
     * @param scores raw, possibly sparse emotion intensity map
     * @return complete map with every intensity clamped independently
     */
    public static EnumMap<ProfileEmotions, Double> clampIntensities(
            Map<ProfileEmotions, Double> scores) {
        EnumMap<ProfileEmotions, Double> clampedScores = zeroScores();

        if (scores == null) {
            return clampedScores;
        }

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double score = Optional.ofNullable(scores.get(emotion)).orElse(0.0);
            validateEmotionScore(emotion, score);
            clampedScores.put(emotion, clamp01(score));
        }

        return clampedScores;
    }

    /**
     * Clamps only the emotions actually present in the input, leaving every other
     * {@link ProfileEmotions} axis absent from the returned map rather than defaulting
     * it to {@code 0.0}.
     * <p>
     * Unlike {@link #clampIntensities(Map)}, an absent key here means "this signal made
     * no measurement for this dimension" rather than "this signal measured zero for this
     * dimension" - the two are not interchangeable. A signal that can only measure some
     * axes (e.g. audio prosody cannot measure Trust or Anticipation) should omit the axes
     * it cannot measure so aggregation does not treat that omission as a real zero
     * reading and dilute other signals that do measure those axes.
     * </p>
     *
     * @param scores raw, possibly sparse emotion intensity map
     * @return map containing only the supplied axes, each clamped independently
     */
    public static Map<ProfileEmotions, Double> clampPresentIntensities(
            Map<ProfileEmotions, Double> scores) {
        if (scores == null || scores.isEmpty()) {
            return Map.of();
        }

        EnumMap<ProfileEmotions, Double> clampedScores = new EnumMap<>(ProfileEmotions.class);
        for (Map.Entry<ProfileEmotions, Double> entry : scores.entrySet()) {
            double score = Optional.ofNullable(entry.getValue()).orElse(0.0);
            validateEmotionScore(entry.getKey(), score);
            clampedScores.put(entry.getKey(), clamp01(score));
        }

        return clampedScores;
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
     * Converts independent emotion intensities into an {@link EmotionVector}
     * without forcing the axes to sum to {@code 1.0}.
     */
    public static EmotionVector toIntensityEmotionVector(Map<ProfileEmotions, Double> scores) {
        EmotionVector vector = EmotionVector.builder().build();
        EnumMap<ProfileEmotions, Double> clampedScores = clampIntensities(scores);

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            vector.setWeight(emotion, clampedScores.get(emotion));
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
