package com.vibematch.repository;

import com.vibematch.model.VibeMatchScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VibeMatchScoreRepository extends JpaRepository<VibeMatchScore, UUID> {

    Optional<VibeMatchScore> findByCreatorIdAndCampaignId(
            @Param("creatorId") UUID creatorId,
            @Param("campaignId") UUID campaignId);

    List<VibeMatchScore> findByCampaignIdOrderByOverallScoreDesc(
            @Param("campaignId") UUID campaignId);

    List<VibeMatchScore> findByCreatorId(
            @Param("creatorId") UUID creatorId);

    long countByCampaignId(@Param("campaignId") UUID campaignId);

    long countByCampaignIdAndMeetsThresholdTrue(@Param("campaignId") UUID campaignId);

    // Only scores that beat the campaign threshold
    @Query("""
            SELECT s FROM VibeMatchScore s
            WHERE s.campaign.id = :campaignId
              AND s.meetsThreshold = true
            ORDER BY s.overallScore DESC
            """)
    List<VibeMatchScore> findQualifyingScoresByCampaignId(
            @Param("campaignId") UUID campaignId);
}
