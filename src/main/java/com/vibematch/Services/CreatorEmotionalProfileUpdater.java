package com.vibematch.Services;

import com.vibematch.Services.dto.ContentEmotionOutput;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Applies generated emotional profiles to creator aggregates.
 */
@Service
public class CreatorEmotionalProfileUpdater {

    private static final double PREVIOUS_CONTENT_UNIT_WEIGHT = 1.0;
    private static final double NEW_CONTENT_RECENCY_WEIGHT = 2.0;

    private final CreatorEmotionalProfileBuilder builder;

    public CreatorEmotionalProfileUpdater(CreatorEmotionalProfileBuilder builder) {
        this.builder = Objects.requireNonNull(builder, "builder must not be null");
    }

    @Transactional
    public EmotionalProfile updateCreatorEmotionalProfile(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs
    ) {
        Objects.requireNonNull(creator, "creator must not be null");

        int previousUploadedContentCount = Math.max(0, creator.getUploadedContentCount());
        EmotionalProfile existingProfile = creator.getEmotionalProfile();
        EmotionalProfile newContentProfile = builder.buildCreatorEmotionalProfile(emotionOutputs);
        EmotionalProfile emotionalProfile = newContentProfile;

        if (existingProfile != null && existingProfile.getEmotions() != null && previousUploadedContentCount > 0) {
            int effectivePreviousContentCount = Math.max(1, previousUploadedContentCount);
            emotionalProfile = updateExistingProfile(
                    existingProfile,
                    newContentProfile,
                    effectivePreviousContentCount
            );
            previousUploadedContentCount = effectivePreviousContentCount;
        }

        creator.setEmotionalProfile(emotionalProfile);
        creator.setUploadedContentCount(previousUploadedContentCount + 1);
        creator.setUpdatedAt(Instant.now());
        return emotionalProfile;
    }

    public double calculateNewContentBlendWeight(int previousUploadedContentCount) {
        if (previousUploadedContentCount < 0) {
            throw new IllegalArgumentException("previousUploadedContentCount must not be negative");
        }

        if (previousUploadedContentCount == 0) {
            return 1.0;
        }

        return NEW_CONTENT_RECENCY_WEIGHT;
    }

    public double calculateNewContentInfluence(int previousUploadedContentCount) {
        if (previousUploadedContentCount < 0) {
            throw new IllegalArgumentException("previousUploadedContentCount must not be negative");
        }

        if (previousUploadedContentCount == 0) {
            return 1.0;
        }

        double newContentWeight = calculateNewContentBlendWeight(previousUploadedContentCount);
        double previousContentWeight = previousUploadedContentCount * PREVIOUS_CONTENT_UNIT_WEIGHT;
        return newContentWeight / (previousContentWeight + newContentWeight);
    }

    private EmotionalProfile updateExistingProfile(
            EmotionalProfile existingProfile,
            EmotionalProfile newContentProfile,
            int previousUploadedContentCount
    ) {
        EmotionVector updatedVector = blendWithNewContent(
                existingProfile.getEmotions(),
                newContentProfile.getEmotions(),
                previousUploadedContentCount
        );
        Instant now = Instant.now();

        existingProfile.setEmotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION);
        existingProfile.setEmotions(updatedVector);
        existingProfile.setShift(newContentProfile.getShift());
        existingProfile.setUpdatedAt(now);
        if (existingProfile.getCreatedAt() == null) {
            existingProfile.setCreatedAt(now);
        }

        return existingProfile;
    }

    private EmotionVector blendWithNewContent(
            EmotionVector currentVector,
            EmotionVector newContentVector,
            int previousUploadedContentCount
    ) {
        double newContentInfluence = calculateNewContentInfluence(previousUploadedContentCount);
        double currentProfileInfluence = 1.0 - newContentInfluence;

        EnumMap<ProfileEmotions, Double> blendedScores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double blendedScore = (currentVector.getWeight(emotion) * currentProfileInfluence)
                    + (newContentVector.getWeight(emotion) * newContentInfluence);
            blendedScores.put(emotion, blendedScore);
        }

        return toNormalisedEmotionVector(blendedScores);
    }

    private static EmotionVector toNormalisedEmotionVector(Map<ProfileEmotions, Double> scores) {
        double total = scores.values()
                .stream()
                .mapToDouble(Double::doubleValue)
                .sum();
        EmotionVector vector = new EmotionVector();

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double score = scores.getOrDefault(emotion, 0.0);
            vector.setWeight(emotion, total == 0.0 ? 0.0 : score / total);
        }

        return vector;
    }
}
