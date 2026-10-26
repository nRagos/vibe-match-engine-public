package com.vibematch.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Persisted scoring result for one creator evaluated against one campaign.
 * <p>
 * A VibeMatchScore stores the emotional alignment score used by the matching engine,
 * the final score (currently identical to the emotional alignment score, since vibe
 * matching is emotional-only), and whether that score clears the campaign's configured
 * threshold. The unique constraint ensures each creator/campaign pair has at most one
 * current score row, allowing recalculation to update the existing result instead of
 * producing duplicates.
 * </p>
 *
 * <p>
 * The explanation snapshot belongs to this score and preserves its original
 * campaign strengths, creator strengths, and evidence. It must not be reconstructed
 * from a creator profile that may have changed since matching.
 * </p>
 *
 * @author Kendall Sables
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-18
 */
@Entity
@Table(name = "vibe_match_scores", uniqueConstraints = @UniqueConstraint(name = "uq_score_creator_campaign", columnNames = {
        "creator_id", "campaign_id" }))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VibeMatchScore {

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "explanation_snapshot")
    private com.vibematch.dto.MatchExplanation explanationSnapshot;

    /**
     * The unique identifier for this score.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The creator being evaluated.
     */
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "creator_id", nullable = false)
    private Creator creator;

    /**
     * The campaign whose requirements and target emotional profile are applied.
     */
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_id", nullable = false)
    private Campaign campaign;

    /**
     * Overall weighted score from 0.0 to 1.0.
     */
    @Column(name = "overall_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal overallScore;

    /**
     * Component score: per-emotion RMSD-derived similarity between creator and campaign
     * emotional profiles. Vibe matching is emotional-only, so this always equals
     * {@link #overallScore}.
     */
    @Column(name = "emotional_alignment_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal emotionalAlignmentScore;

    /**
     * Whether {@link #overallScore} is greater than or equal to the campaign threshold.
     */
    @Column(name = "meets_threshold", nullable = false)
    private boolean meetsThreshold;

    /**
     * Timestamp when this score was last calculated.
     */
    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;
}
