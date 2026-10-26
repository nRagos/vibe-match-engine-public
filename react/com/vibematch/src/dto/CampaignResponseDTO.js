// Inbound DTO — maps GET /api/v1/campaigns response → ViewCampaignsPage
export class CampaignResponseDTO {
    constructor(apiData) {
        this.id            = apiData.id;
        this.campaignSuggestion = apiData.campaignSuggestion ?? null;
        this.emotionReviewRequired = apiData.emotionReviewRequired ?? true;
        this.campaignName  = apiData.campaignName;
        this.brand         = apiData.brand;
        this.description   = apiData.description;
        this.launchDate    = apiData.launchDate;
        // budget benched - the backend stopped sending it, so this was always undefined
        // this.budget        = apiData.budget;
        this.region        = apiData.region;
        this.platforms     = apiData.platforms ?? [];
        this.status        = apiData.status ?? "DRAFT";
        this.creatorCount  = apiData.creatorCount ?? 0;

        // same { Platform: [min, max] } shape the wizard uses - no flattening into one pair
        this.platformFollowerRanges = Object.fromEntries(
            (apiData.platformRequirements ?? []).map(r => [r.platform, [r.followerMin ?? 0, r.followerMax ?? 1_000_000]])
        );

        // Terms checked against saved creator categories and video metadata.
        this.keywords = apiData.keywords ?? [];
        // minimum match score a creator needs to make the shortlist, as a whole percent
        this.vibeThreshold = apiData.vibeThreshold ?? 70;

        this.emotionalProfile = apiData.emotionalProfile ?? {};
    }

    static from(apiData) {
        return new CampaignResponseDTO(apiData);
    }

    static fromList(apiList) {
        return apiList.map(CampaignResponseDTO.from);
    }
}
