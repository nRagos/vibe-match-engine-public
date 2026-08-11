package com.vibematch.repository;

import com.vibematch.model.VibeMatchScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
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
     * Counts qualifying creators for many campaigns in one query.
     * <p>
     * The per-campaign {@link #countByCampaignIdAndMeetsThresholdTrue(UUID)} is fine for
     * one campaign but becomes a round trip per row when mapping a page of them.
     * </p>
     *
     * @param campaignIds the campaigns to count for
     * @return one row per campaign that has at least one qualifying score:
     *         element 0 is the campaign id, element 1 is the count
     */
    @Query("""
            SELECT s.campaign.id, COUNT(s)
            FROM VibeMatchScore s
            WHERE s.meetsThreshold = true
              AND s.campaign.id IN :campaignIds
            GROUP BY s.campaign.id
            """)
    List<Object[]> countQualifyingByCampaignIds(@Param("campaignIds") Collection<UUID> campaignIds);

    /**
     * Removes the previous matching run before the current filtered candidate set
     * is scored. Without this, creators excluded by a later filter remain visible
     * in the campaign shortlist through their stale qualifying score.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM VibeMatchScore s WHERE s.campaign.id = :campaignId")
    void deleteByCampaignId(@Param("campaignId") UUID campaignId);

    /**
     * Removes every score belonging to a creator before that creator is deleted.
     * <p>
     * {@code vibe_match_scores} has a NOT NULL FK to {@code creators} with no cascade,
     * and {@code Creator} has no mapped collection of its scores, so Hibernate won't
     * clean these up on its own — same situation as {@link #deleteByCampaignId}.
     * </p>
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM VibeMatchScore s WHERE s.creator.id = :creatorId")
    void deleteByCreatorId(@Param("creatorId") UUID creatorId);

    /**
     * Returns only scores that beat the campaign threshold, strongest match first.
     * <p>
     * Joins {@code creator}, {@code creator.emotionalProfile}, and
     * {@code emotionalProfile.emotions} up front - all three are to-one, so joining
     * them doesn't multiply rows. Without this, mapping each score to a
     * {@code CreatorProfileDTO} lazily loads one creator at a time (no batching
     * opportunity, since each is fully resolved before the next starts), turning a
     * 12-creator shortlist into ~48 round trips instead of a handful.
     * </p>
     * <p>
     * {@code emotionWeights} is the one genuine collection in the chain (it was
     * still firing one query per creator even after the joins above), so this needs
     * {@code DISTINCT} - joining a collection multiplies each score row by however
     * many weight entries its emotion vector has, and without DISTINCT the same
     * score would come back several times.
     * </p>
     */
    @Query("""
            SELECT DISTINCT s FROM VibeMatchScore s
            LEFT JOIN FETCH s.creator c
            LEFT JOIN FETCH c.emotionalProfile ep
            LEFT JOIN FETCH ep.emotions ev
            LEFT JOIN FETCH ev.emotionWeights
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
