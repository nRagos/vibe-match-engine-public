package com.vibematch.model;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Represents the shared (plutchik) emotional profile used by both campaigns and creators in the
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
@Entity
@Table(name = "emotional_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionalProfile {

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "evidence_coverage")
    private com.vibematch.dto.EvidenceCoverage evidenceCoverage;

    /**
     * The unique identifier for this emotional profile.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The emotional model or framework used to define the profile.
     * <p>
     * This allows the system to track which emotional framework version was used,
     * especially if the VibeMatch team changes or refines the emotion categories later.
     * </p>
     */
    @Column(nullable = false)
    private String emotionalModel;

    /**
     * The weighted set of emotions that make up the profile.
     * <p>
     * Each emotion is stored with a numerical weight, allowing the profile to represent
     * the relative importance or dominance of emotions such as joy, trust, anticipation,
     * sadness, or anger.
     * </p>
     */
    @OneToOne(cascade = CascadeType.ALL, optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "emotion_vector_id", nullable = false)
    private EmotionVector emotions;

    /**
     * The emotional arc representing how the profile's emotions shift over time.
     * <p>
     * For creator profiles, this may be derived from video segments. For campaign profiles,
     * this may represent the desired emotional journey that a Brand Manager wants the
     * campaign to follow.
     * </p>
     */
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "emotional_arc_id")
    private EmotionalArc shift;

    /**
     * When this emotional profile was created.
     */
    private Instant createdAt;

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
    public void updateEmotionWeights(EmotionVector emo) {
        this.emotions = emo;
        this.updatedAt = Instant.now();
    }

   
}
