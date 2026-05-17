package com.vibematch.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vibe_match_scores", uniqueConstraints = @UniqueConstraint(name = "uq_score_creator_campaign", columnNames = {
        "creator_id", "campaign_id" }))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VibeMatchScore {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "creator_id", nullable = false)
    private Creator creator;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_id", nullable = false)
    private Campaign campaign;

    // Overall weighted score (0.0 – 1.0)
    @Column(name = "overall_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal overallScore;

    // Component: cosine similarity between emotion vectors (0.0 – 1.0)
    @Column(name = "emotional_alignment_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal emotionalAlignmentScore;

    // Component: Jaccard similarity of content-category sets (0.0 – 1.0)
    @Column(name = "category_overlap_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal categoryOverlapScore;

    // Component: fraction of platform requirements the creator satisfies (0.0 –
    // 1.0)
    @Column(name = "platform_compatibility_score", precision = 5, scale = 4, nullable = false)
    private BigDecimal platformCompatibilityScore;

    // Whether overallScore >= campaign.vibeMatchThreshold
    @Column(name = "meets_threshold", nullable = false)
    private boolean meetsThreshold;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;
}