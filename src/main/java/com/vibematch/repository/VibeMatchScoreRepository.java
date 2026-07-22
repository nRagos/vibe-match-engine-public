package com.vibematch.repository;

import com.vibematch.model.VibeMatchScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for persisted creator/campaign match scores.
 * <p>
 * Query methods support both recalculation of a single score and campaign result
 * views ordered by strongest overall match.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
public interface VibeMatchScoreRepository extends JpaRepository<VibeMatchScore, UUID> {

    /**
     * Finds the current score for one creator/campaign pair.
     */
    Optional<VibeMatchScore> findByCreatorIdAndCampaignId(
            @Param("creatorId") UUID creatorId,
            @Param("campaignId") UUID campaignId);

    /**
     * Returns all scores for a campaign from strongest to weakest overall match.
     */
    List<VibeMatchScore> findByCampaignIdOrderByOverallScoreDesc(
            @Param("campaignId") UUID campaignId);

    /**
     * Returns all campaign scores calculated for a creator.
     */
    List<VibeMatchScore> findByCreatorId(
            @Param("creatorId") UUID creatorId);

    /**
     * Counts all creators scored for a campaign.
     */
    long countByCampaignId(@Param("campaignId") UUID campaignId);

    /**
     * Counts scored creators whose overall score cleared the campaign threshold.
     */
    long countByCampaignIdAndMeetsThresholdTrue(@Param("campaignId") UUID campaignId);

    /**
     * Removes the previous matching run before the current filtered candidate set
     * is scored. Without this, creators excluded by a later filter remain visible
     * in the campaign shortlist through their stale qualifying score.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM VibeMatchScore s WHERE s.campaign.id = :campaignId")
    void deleteByCampaignId(@Param("campaignId") UUID campaignId);

    /**
     * Returns only scores that beat the campaign threshold, strongest match first.
     */
    @Query("""
            SELECT s FROM VibeMatchScore s
            WHERE s.campaign.id = :campaignId
              AND s.meetsThreshold = true
            ORDER BY s.overallScore DESC
            """)
    List<VibeMatchScore> findQualifyingScoresByCampaignId(
            @Param("campaignId") UUID campaignId);

    /**
     * Averages the overall score (0.0-1.0) across every score that cleared its
     * campaign's threshold, system-wide. Feeds the dashboard's "avg match score"
     * tile — returns null when there are no qualifying scores yet.
     */
    @Query("SELECT AVG(s.overallScore) FROM VibeMatchScore s WHERE s.meetsThreshold = true")
    BigDecimal averageQualifiedScore();
}
