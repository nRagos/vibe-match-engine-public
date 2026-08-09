package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.service.support.EmotionScoreNormalizer;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalArc;
import com.vibematch.model.EmotionalArcSegment;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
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
        appendToExistingArc(existingProfile, newContentProfile.getShift());
        existingProfile.setUpdatedAt(now);
        if (existingProfile.getCreatedAt() == null) {
            existingProfile.setCreatedAt(now);
        }

        return existingProfile;
    }

    /**
     * Appends this analysis's segments onto the creator's existing arc instead of replacing
     * it wholesale.
     * <p>
     * {@code EmotionalArc.segments} is mapped {@code orphanRemoval = true}, so swapping the
     * whole arc out (the old behaviour) deleted every previously analysed segment from the
     * database - after two analyses the timeline only ever had the latest one to draw.
     * </p>
     *
     * @param existingProfile the creator's current profile, mutated in place
     * @param newArc          the throwaway arc {@code buildCreatorEmotionalProfile} built for
     *                        just this analysis - its segments are stolen and re-pointed at the
     *                        real arc; the arc itself is discarded and never persisted
     */
    private void appendToExistingArc(EmotionalProfile existingProfile, EmotionalArc newArc) {
        List<EmotionalArcSegment> newSegments = newArc == null ? List.of() : newArc.getSegments();
        if (newSegments.isEmpty()) {
            return;
        }

        EmotionalArc existingArc = existingProfile.getShift();
        if (existingArc == null) {
            // nothing to append to yet - take the new arc as-is, same as a first-ever analysis
            existingProfile.setShift(newArc);
            return;
        }

        newSegments.forEach(segment -> segment.setArc(existingArc));
        existingArc.getSegments().addAll(newSegments);

        List<EmotionalArcSegment> allSegments = existingArc.getSegments();
        renormalisePositions(allSegments);

        existingArc.setArcShape(builder.classifyArcShape(allSegments));
        existingArc.setPeakEmotion(builder.calculatePeakEmotion(allSegments));
        existingArc.setPeakIntensity(builder.calculatePeakIntensity(allSegments));
        existingArc.setAverageIntensity(builder.calculateAverageIntensity(allSegments));
        existingArc.setVolatilityScore(builder.calculateVolatilityScore(allSegments));
    }

    // same index/count maths buildArcSegments() uses for one batch, re-run across the whole
    // history so positions still span a clean 0..1 after every append, not just the newest batch
    private void renormalisePositions(List<EmotionalArcSegment> segments) {
        int total = segments.size();
        for (int index = 0; index < total; index++) {
            EmotionalArcSegment segment = segments.get(index);
            segment.setStartPosition((double) index / total);
            segment.setEndPosition(index == total - 1 ? 1.0 : (double) (index + 1) / total);
        }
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
