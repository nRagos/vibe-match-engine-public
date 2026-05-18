package com.vibematch.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Persisted scoring result for one creator evaluated against one campaign.
 * <p>
 * A VibeMatchScore stores the component scores used by the matching engine,
 * the final weighted score, and whether that score clears the campaign's
 * configured threshold. The unique constraint ensures each creator/campaign
 * pair has at most one current score row, allowing recalculation to update the
 * existing result instead of producing duplicates.
 * </p>
 *
 * @author Karabo Motsileng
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
     * Component score: cosine similarity between creator and campaign emotion vectors.
     */
    @Column(name = "emotional_alignment_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal emotionalAlignmentScore;

    /**
     * Component score: Jaccard similarity between creator and campaign content categories.
     */
    @Column(name = "category_overlap_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal categoryOverlapScore;

    /**
     * Component score: fraction of campaign platform requirements this creator satisfies.
     */
    @Column(name = "platform_compatibility_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal platformCompatibilityScore;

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
