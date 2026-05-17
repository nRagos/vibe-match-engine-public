// Inbound DTO — maps GET /api/v1/campaigns response → ViewCampaignsPage
// Reassembles followerMin/followerMax back into the [min,max] array the UI uses.
export class CampaignResponseDTO {
    constructor(apiData) {
        this.id            = apiData.id;
        this.campaignName  = apiData.campaignName;
        this.brand         = apiData.brand;
        this.description   = apiData.description;
        this.launchDate    = apiData.launchDate;
        this.budget        = apiData.budget;
        this.region        = apiData.region;
        this.platforms     = apiData.platforms ?? [];
        this.status        = apiData.status ?? "DRAFT";
        this.creatorCount  = apiData.creatorCount ?? 0;

        // Rebuild the array shape the UI expects
        this.followerRange = [apiData.followerMin ?? 0, apiData.followerMax ?? 1_000_000];

        this.emotionalProfile = apiData.emotionalProfile ?? {};
    }

    static from(apiData) {
        return new CampaignResponseDTO(apiData);
    }

    static fromList(apiList) {
        return apiList.map(CampaignResponseDTO.from);
    }
}
