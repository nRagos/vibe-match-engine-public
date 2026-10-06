package com.vibematch.dto;

import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.service.support.EmotionScoreNormalizer;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;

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

        // Content emotions are independent intensities, not shares of a fixed
        // composition. Preserve each axis so strong co-occurring emotions do not
        // suppress one another before the creator profile is built.
        //
        // A missing axis is preserved as missing, not defaulted to 0.0: some signal
        // types (e.g. audio prosody) cannot measure every dimension, and a real
        // measurement of "no signal" is not the same thing as "this signal has no
        // opinion on this dimension." Aggregation treats the two differently.
        emotionScores = Collections.unmodifiableMap(
                EmotionScoreNormalizer.clampPresentIntensities(emotionScores));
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

}
