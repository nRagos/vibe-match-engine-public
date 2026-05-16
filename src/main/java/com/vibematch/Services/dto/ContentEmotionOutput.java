package com.vibematch.Services.dto;

import com.vibematch.Services.enums.ContentSignalType;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Input contract for one analysed emotional signal from one creator content item.
 */
public record ContentEmotionOutput(
        String contentId,
        ContentSignalType signalType,
        Instant postedAt,
        Map<ProfileEmotions, Double> emotionScores,
        double contentImportanceWeight
) {
    public ContentEmotionOutput {
        if (contentId == null || contentId.isBlank()) {
            throw new IllegalArgumentException("contentId must not be blank");
        }
        signalType = Objects.requireNonNull(signalType, "signalType must not be null");
        if (contentImportanceWeight < 0.0
                || Double.isNaN(contentImportanceWeight)
                || Double.isInfinite(contentImportanceWeight)) {
            throw new IllegalArgumentException("contentImportanceWeight must be a finite non-negative value");
        }

        emotionScores = Collections.unmodifiableMap(normaliseScores(emotionScores));
    }

    public static ContentEmotionOutput fromVector(
            String contentId,
            ContentSignalType signalType,
            Instant postedAt,
            EmotionVector emotionVector,
            double contentImportanceWeight
    ) {
        Objects.requireNonNull(emotionVector, "emotionVector must not be null");
        return new ContentEmotionOutput(
                contentId,
                signalType,
                postedAt,
                emotionVector.getEmotionWeights(),
                contentImportanceWeight
        );
    }

    public static ContentEmotionOutput defaultImportance(
            String contentId,
            ContentSignalType signalType,
            Instant postedAt,
            Map<ProfileEmotions, Double> emotionScores
    ) {
        return new ContentEmotionOutput(
                contentId,
                signalType,
                postedAt,
                emotionScores,
                1.0
        );
    }

    private static EnumMap<ProfileEmotions, Double> normaliseScores(Map<ProfileEmotions, Double> scores) {
        EnumMap<ProfileEmotions, Double> cleanedScores = zeroScoreMap();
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

    private static EnumMap<ProfileEmotions, Double> zeroScoreMap() {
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
