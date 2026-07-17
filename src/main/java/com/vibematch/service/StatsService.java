package com.vibematch.service;

import com.vibematch.dto.DashboardStatsDTO;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Builds the small headline numbers shown on the React home page: how many
 * campaigns are still moving, how many creators the system knows about, and
 * how well matching has been going on average.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-16
 */
@Service
public class StatsService {

    private static final List<CampaignStatus> INACTIVE_STATUSES = List.of(
            CampaignStatus.FINALISED, CampaignStatus.ARCHIVED);

    private final CampaignRepository campaignRepository;
    private final CreatorRepository creatorRepository;
    private final VibeMatchScoreRepository vibeMatchScoreRepository;

    public StatsService(
            CampaignRepository campaignRepository,
            CreatorRepository creatorRepository,
            VibeMatchScoreRepository vibeMatchScoreRepository
    ) {
        this.campaignRepository = campaignRepository;
        this.creatorRepository = creatorRepository;
        this.vibeMatchScoreRepository = vibeMatchScoreRepository;
    }

    /**
     * Gathers the dashboard headline numbers for the home page.
     *
     * @return active campaign count, tracked creator count, and average
     *         qualifying match score (null when nothing has been scored yet)
     */
    public DashboardStatsDTO getDashboardStats() {
        // "active" = not finalised, not archived - still somewhere in the pipeline
        long activeCampaigns = campaignRepository.countByStatusNotIn(INACTIVE_STATUSES);
        long creatorsTracked = creatorRepository.count();

        BigDecimal averageScore = vibeMatchScoreRepository.averageQualifiedScore();
        // scores are stored 0.0-1.0, the UI wants a 0-100 percentage
        Double averageMatchScore = averageScore != null ? averageScore.doubleValue() * 100.0 : null;

        return DashboardStatsDTO.builder()
                .activeCampaigns(activeCampaigns)
                .creatorsTracked(creatorsTracked)
                .averageMatchScore(averageMatchScore)
                .build();
    }
}
