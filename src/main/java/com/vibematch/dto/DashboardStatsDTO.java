package com.vibematch.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * Outbound response body for {@code GET /api/v1/stats/dashboard}.
 * <p>
 * Backs the three stat tiles on the React home page: how many campaigns are
 * still in flight, how many creators the system knows about, and how well
 * matching has been going on average.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-16
 */
@Getter
@Builder
public class DashboardStatsDTO {

    private long activeCampaigns;
    private long creatorsTracked;

    /**
     * Average overall score (0-100) across every qualifying match, or null when
     * nothing has been scored yet — the UI shows a dash instead of a fake 0%.
     */
    private Double averageMatchScore;
}
