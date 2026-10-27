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
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

/**
 * Applies newly analysed content to a creator's persisted emotional profile.
 * <p>
 * Incremental updates treat the existing profile as one unit of weight per previously
 * analysed content item and give the arriving item a two-unit recency boost. Rebuilds replay
 * complete content history from oldest to newest because that repeated weighting operation
 * is order-sensitive. Every Plutchik axis is blended independently so the stored values
 * retain their original intensity meaning instead of becoming a 100%-sum composition.
 * </p>
 * <p>
 * Missing profiles and emotion vectors are supported for creators created before analysis;
 * existing entity instances are updated in place where possible so JPA identity and
 * relationships remain stable.
 * </p>
 *
 * <p>
 * Video rebuilds receive coverage from the exact contributing history. Generic
 * content updates clear video provenance because their input cannot establish
 * which videos or sources contributed to the resulting profile.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class CreatorEmotionalProfileUpdater {

    /** Historical contribution assigned to each previously analysed content item. */
    private static final double PREVIOUS_CONTENT_UNIT_WEIGHT = 1.0;

    /** Contribution assigned to newly arriving content to retain a controlled recency bias. */
    private static final double NEW_CONTENT_RECENCY_WEIGHT = 2.0;

    private final CreatorEmotionalProfileBuilder builder;

    /**
     * Creates an updater backed by the canonical content-profile builder.
     *
     * @param builder builder that aggregates the signals belonging to one content item
     * @throws NullPointerException if {@code builder} is {@code null}
     */
    public CreatorEmotionalProfileUpdater(CreatorEmotionalProfileBuilder builder) {
        this.builder = Objects.requireNonNull(builder, "builder must not be null");
    }

    /**
     * Incorporates the signals from one newly analysed content item into a creator profile.
     * <p>
     * A missing profile, missing emotion vector, or non-positive historical count is treated
     * as an initial profile. Otherwise the stored aggregate is blended using the previous
     * content count and the new-content recency weight. The creator's analysed-content count
     * advances exactly once because the collection contains signals for one content item,
     * not an arbitrary content history.
     * </p>
     *
     * @param creator aggregate to update
     * @param emotionOutputs analysis signals belonging to the newly completed content item
     * @return the profile now assigned to the creator
     * @throws NullPointerException if {@code creator} is {@code null}
     */
    @Transactional
    public EmotionalProfile updateCreatorEmotionalProfile(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs
    ) {
        Objects.requireNonNull(creator, "creator must not be null");

        int previousAnalysedContentCount = Math.max(0, creator.getAnalysedContentCount());
        EmotionalProfile existingProfile = creator.getEmotionalProfile();
        if (!com.vibematch.service.support.EmotionProfiles.isCurrent(existingProfile)) previousAnalysedContentCount = 0;
        EmotionalProfile newContentProfile = builder.buildCreatorEmotionalProfile(emotionOutputs);
        EmotionalProfile emotionalProfile = newContentProfile;

        if (com.vibematch.service.support.EmotionProfiles.isCurrent(existingProfile) && previousAnalysedContentCount > 0) {
            int effectivePreviousContentCount = Math.max(1, previousAnalysedContentCount);
            emotionalProfile = updateExistingProfile(
                    existingProfile,
                    newContentProfile,
                    effectivePreviousContentCount
            );
            previousAnalysedContentCount = effectivePreviousContentCount;
        }

        creator.setEmotionalProfile(emotionalProfile);
        // Generic content outputs do not prove which videos or providers contributed.
        emotionalProfile.setEvidenceCoverage(null);
        creator.setAnalysedContentCount(previousAnalysedContentCount + 1);
        creator.setUpdatedAt(Instant.now());
        return emotionalProfile;
    }

    /**
     * Rebuilds a creator profile from complete content history in chronological order.
     * <p>
     * Each entry represents one content item, not multiple signals for one item. Oldest-first
     * order is part of the contract because every later item receives the recency boost. When
     * a profile already exists, its entity and emotion-vector identities are retained while
     * their values are replaced, preserving persistence relationships and legacy timestamps.
     * </p>
     *
     * @param creator aggregate whose profile is rebuilt
     * @param chronologicalContentOutputs one output per content item, oldest to newest
     * @return the rebuilt profile assigned to the creator
     * @throws NullPointerException if {@code creator} is {@code null}
     * @throws IllegalArgumentException if the history is {@code null} or empty
     */
    @Transactional
    public EmotionalProfile rebuildCreatorEmotionalProfile(
            Creator creator,
            List<ContentEmotionOutput> chronologicalContentOutputs) {
        Objects.requireNonNull(creator, "creator must not be null");
        if (chronologicalContentOutputs == null || chronologicalContentOutputs.isEmpty()) {
            throw new IllegalArgumentException("chronologicalContentOutputs must not be empty");
        }

        // Each emotion is blended only across the items that measured it, with the same
        // recency weighting per item. A partial reading (e.g. audio without trust or
        // anticipation) moves the emotions it measured and leaves the rest to earlier items.
        EnumMap<ProfileEmotions, Double> blendedScores = new EnumMap<>(ProfileEmotions.class);
        EnumMap<ProfileEmotions, Integer> measuredCounts = new EnumMap<>(ProfileEmotions.class);
        EmotionalProfile latestContentProfile = null;

        for (ContentEmotionOutput output : chronologicalContentOutputs) {
            latestContentProfile = builder.buildCreatorEmotionalProfile(List.of(output));
            for (ProfileEmotions emotion : ProfileEmotions.values()) {
                Double value = output.emotionScores().get(emotion);
                if (value == null) continue;
                int previous = measuredCounts.getOrDefault(emotion, 0);
                double influence = calculateNewContentInfluence(previous);
                blendedScores.put(emotion, previous == 0 ? value
                        : blendedScores.get(emotion) * (1.0 - influence) + value * influence);
                measuredCounts.put(emotion, previous + 1);
            }
        }
        // An emotion no item has measured has no evidence yet and reads as zero.
        for (ProfileEmotions emotion : ProfileEmotions.values()) blendedScores.putIfAbsent(emotion, 0.0);
        EmotionVector rebuiltVector = EmotionScoreNormalizer.toIntensityEmotionVector(blendedScores);

        // the vector above is deliberately built one item at a time so each arriving item gets
        // its recency weighting - but the arc needs a segment per analysed item, not just the
        // last one, so it's built in a single pass over the whole chronological set instead
        List<EmotionalArcSegment> rebuiltSegments = builder
                .buildCreatorEmotionalProfile(chronologicalContentOutputs)
                .getShift()
                .getSegments();

        EmotionalProfile profile = creator.getEmotionalProfile();
        Instant now = Instant.now();
        if (profile == null) {
            profile = latestContentProfile;
            profile.setEmotions(rebuiltVector);
            replaceArcSegments(profile, rebuiltSegments);
            creator.setEmotionalProfile(profile);
        } else {
            profile.setEmotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION);
            copyEmotionWeights(profile, rebuiltVector);
            replaceArcSegments(profile, rebuiltSegments);
            profile.setUpdatedAt(now);
            if (profile.getCreatedAt() == null) {
                profile.setCreatedAt(now);
            }
        }

        profile.setEvidenceCoverage(null);
        creator.setAnalysedContentCount(chronologicalContentOutputs.size());
        creator.setUpdatedAt(now);
        return profile;
    }

    /**
     * Replaces a profile's arc segments in place with a freshly rebuilt set.
     * <p>
     * Reuses the existing arc's row identity when one already exists instead of swapping in a
     * new {@link EmotionalArc}, so {@code emotional_profiles.emotional_arc_id} never churns.
     * {@code EmotionalArcSegment.arc} is mapped {@code orphanRemoval = true} on the arc side, so
     * clearing and re-adding correctly deletes the segments this rebuild is replacing instead of
     * accumulating duplicates alongside them.
     * </p>
     *
     * @param profile     the profile whose arc is being rebuilt, mutated in place
     * @param newSegments the freshly built segments, still pointing at a throwaway arc instance
     *                    from {@link CreatorEmotionalProfileBuilder#buildCreatorEmotionalProfile}
     *                    that is discarded and never persisted
     */
    private void replaceArcSegments(EmotionalProfile profile, List<EmotionalArcSegment> newSegments) {
        if (profile.getShift() == null) {
            profile.setShift(EmotionalArc.builder().segments(new ArrayList<>()).build());
        }
        EmotionalArc arc = profile.getShift();

        arc.getSegments().clear();
        newSegments.forEach(segment -> segment.setArc(arc));
        arc.getSegments().addAll(newSegments);

        arc.setArcShape(builder.classifyArcShape(newSegments));
        arc.setPeakEmotion(builder.calculatePeakEmotion(newSegments));
        arc.setPeakIntensity(builder.calculatePeakIntensity(newSegments));
        arc.setAverageIntensity(builder.calculateAverageIntensity(newSegments));
        arc.setVolatilityScore(builder.calculateVolatilityScore(newSegments));
    }

    /**
     * Returns the raw weight assigned to the newly analysed item.
     * <p>
     * The first item owns the whole profile and therefore uses unit weight. Every later item
     * receives the fixed two-unit recency weight before influence is calculated against the
     * accumulated historical weight.
     * </p>
     *
     * @param previousAnalysedContentCount number of items already represented by the profile
     * @return {@code 1.0} for the first item, otherwise {@code 2.0}
     * @throws IllegalArgumentException if the count is negative
     */
    public double calculateNewContentBlendWeight(int previousAnalysedContentCount) {
        if (previousAnalysedContentCount < 0) {
            throw new IllegalArgumentException("previousAnalysedContentCount must not be negative");
        }

        if (previousAnalysedContentCount == 0) {
            return 1.0;
        }

        return NEW_CONTENT_RECENCY_WEIGHT;
    }

    /**
     * Calculates the new item's final share of the next blended profile.
     * <p>
     * Historical influence grows by one unit per represented content item. The returned
     * fraction is therefore {@code newWeight / (previousCount + newWeight)}, or {@code 1.0}
     * when no history exists.
     * </p>
     *
     * @param previousAnalysedContentCount number of items already represented by the profile
     * @return new-content influence in the inclusive range {@code 0.0..1.0}
     * @throws IllegalArgumentException if the count is negative
     */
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

    /**
     * Mutates an existing profile with the new blend while preserving its persistence identity.
     */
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
     * Copies rebuilt weights into an existing vector when available, retaining its entity identity.
     */
    private void copyEmotionWeights(
            EmotionalProfile profile,
            EmotionVector rebuiltVector) {
        if (profile.getEmotions() == null) {
            profile.setEmotions(rebuiltVector);
            return;
        }
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            profile.getEmotions().setWeight(emotion, rebuiltVector.getWeight(emotion));
        }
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

    /**
     * Blends the historical aggregate and one new item on every independent emotion axis.
     * <p>
     * The historical vector represents {@code previousAnalysedContentCount} unit-weight
     * items; the new vector receives the fixed recency weight. This makes chronological
     * replay essential when rebuilding a profile.
     * </p>
     */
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

        return EmotionScoreNormalizer.toIntensityEmotionVector(blendedScores);
    }
}
