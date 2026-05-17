package com.vibematch.service.support;

import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public class EmotionScoreNormalizer {

    private EmotionScoreNormalizer() {
    }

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

    public static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    public static EmotionVector toNormalisedEmotionVector(Map<ProfileEmotions, Double> scores) {
        EmotionVector vector = EmotionVector.builder().build();
        EnumMap<ProfileEmotions, Double> normalisedScores = normalise(scores);

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            vector.setWeight(emotion, normalisedScores.get(emotion));
        }

        return vector;
    }

    public static EnumMap<ProfileEmotions, Double> zeroScores() {
        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            scores.put(emotion, 0.0);
        }
        return scores;
    }

    private static void validateEmotionScore(ProfileEmotions emotion, double score) {
        if (Double.isNaN(score) || Double.isInfinite(score) || score < 0.0) {
            throw new IllegalArgumentException("Invalid score for " + emotion + ": " + score);
        }
    }
}
