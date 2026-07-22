package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.service.support.EmotionScoreNormalizer;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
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

        int previousAnalysedContentCount = Math.max(0, creator.getAnalysedContentCount());
        EmotionalProfile existingProfile = creator.getEmotionalProfile();
        EmotionalProfile newContentProfile = builder.buildCreatorEmotionalProfile(emotionOutputs);
        EmotionalProfile emotionalProfile = newContentProfile;

        if (existingProfile != null && existingProfile.getEmotions() != null && previousAnalysedContentCount > 0) {
            int effectivePreviousContentCount = Math.max(1, previousAnalysedContentCount);
            emotionalProfile = updateExistingProfile(
                    existingProfile,
                    newContentProfile,
                    effectivePreviousContentCount
            );
            previousAnalysedContentCount = effectivePreviousContentCount;
        }

        creator.setEmotionalProfile(emotionalProfile);
        creator.setAnalysedContentCount(previousAnalysedContentCount + 1);
        creator.setUpdatedAt(Instant.now());
        return emotionalProfile;
    }

    public double calculateNewContentBlendWeight(int previousAnalysedContentCount) {
        if (previousAnalysedContentCount < 0) {
            throw new IllegalArgumentException("previousAnalysedContentCount must not be negative");
        }

        if (previousAnalysedContentCount == 0) {
            return 1.0;
        }

        return NEW_CONTENT_RECENCY_WEIGHT;
    }

    public double calculateNewContentInfluence(int previousAnalysedContentCount) {
        if (previousAnalysedContentCount < 0) {
            throw new IllegalArgumentException("previousAnalysedContentCount must not be negative");
        }

        if (previousAnalysedContentCount == 0) {
            return 1.0;
        }

        double newContentWeight = calculateNewContentBlendWeight(previousAnalysedContentCount);
        double previousContentWeight = previousAnalysedContentCount * PREVIOUS_CONTENT_UNIT_WEIGHT;
        return newContentWeight / (previousContentWeight + newContentWeight);
    }

    private EmotionalProfile updateExistingProfile(
            EmotionalProfile existingProfile,
            EmotionalProfile newContentProfile,
            int previousAnalysedContentCount
    ) {
        EmotionVector updatedVector = blendWithNewContent(
                existingProfile.getEmotions(),
                newContentProfile.getEmotions(),
                previousAnalysedContentCount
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
            int previousAnalysedContentCount
    ) {
        double newContentInfluence = calculateNewContentInfluence(previousAnalysedContentCount);
        double currentProfileInfluence = 1.0 - newContentInfluence;

        EnumMap<ProfileEmotions, Double> blendedScores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double blendedScore = (currentVector.getWeight(emotion) * currentProfileInfluence)
                    + (newContentVector.getWeight(emotion) * newContentInfluence);
            blendedScores.put(emotion, blendedScore);
        }

        return EmotionScoreNormalizer.toNormalisedEmotionVector(blendedScores);
    }
}
