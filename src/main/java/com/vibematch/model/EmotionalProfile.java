package com.vibematch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Represents the shared emotional profile used by both campaigns and creators in the
 * VibeMatch system.
 * <p>
 * For campaigns, this profile defines the target emotional identity or "vibe" that the
 * Brand Manager wants the campaign to express. For creators, this profile represents the
 * emotional pattern derived from analysed creator content. Using the same model for both
 * sides allows the matching engine to compare a campaign's target vibe against a creator's
 * observed vibe in a consistent and repeatable way.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-08
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionalProfile {

    /**
     * The unique identifier for this emotional profile.
     */
    private String ProfileID;

    /**
     * Identifies whether this profile belongs to a campaign or a creator.
     * <p>
     * Expected values may include "CAMPAIGN" or "CREATOR".
     * </p>
     */
    private String OwnerType;

    /**
     * The identifier of the campaign or creator that owns this emotional profile.
     */
    private String OwnerID;

    /**
     * The emotional model or framework used to define the profile.
     * <p>
     * This allows the system to track which emotional framework version was used,
     * especially if the VibeMatch team changes or refines the emotion categories later.
     * </p>
     */
    private String EmotionalModel;

    /**
     * The weighted set of emotions that make up the profile.
     * <p>
     * Each emotion is stored with a numerical weight, allowing the profile to represent
     * the relative importance or dominance of emotions such as joy, trust, anticipation,
     * sadness, or anger.
     * </p>
     */
    private EmotionVector Emotions;

    /**
     * The emotional arc representing how the profile's emotions shift over time.
     * <p>
     * For creator profiles, this may be derived from video segments. For campaign profiles,
     * this may represent the desired emotional journey that a Brand Manager wants the
     * campaign to follow.
     * </p>
     */
    private EmotionalArc Shift;

    /**
     * The system's confidence in the accuracy of this emotional profile.
     * <p>
     * A higher score indicates that the profile is based on stronger or more complete
     * emotional evidence.
     * </p>
     */
    private float ConfidenceScore;

    /**
     * When this emotional profile was created.
     */
    private Instant CreatedAt;

    /**
     * When this emotional profile was last updated.
     */
    private Instant updatedAt;

    /**
     * Updates the emotion vector associated with this emotional profile.
     * <p>
     * This method should be used when the system recalculates emotion weights from new creator
     * content, or even possibly when a Brand Manager changes the campaign's target emotional weighting.
     * </p>
     *
     * @param emo the new emotion vector to assign to this profile
     */
    public void UpdateEmotionWeights(EmotionVector emo) {}

    /**
     * Applies internal heuristic rules to refine the emotional profile.
     * <p>
     * Heuristics may include recency weighting, outlier filtering, or other project-specific
     * rules used to make the profile more aligned with human judgement of "vibe".
     * </p>
     */
    public void ApplyHeuristics() {}
}
