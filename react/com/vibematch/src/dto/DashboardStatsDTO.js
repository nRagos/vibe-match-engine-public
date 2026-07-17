// Inbound DTO — maps GET /api/v1/stats/dashboard response → HomePage's stat tiles
export class DashboardStatsDTO {
    constructor(apiData) {
        this.activeCampaigns   = apiData.activeCampaigns ?? 0;
        this.creatorsTracked   = apiData.creatorsTracked ?? 0;

        // null means "nothing scored yet" - the tile shows a dash instead of 0%
        this.averageMatchScore = apiData.averageMatchScore ?? null;
    }

    static from(apiData) {
        return new DashboardStatsDTO(apiData);
    }
}
