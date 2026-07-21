// Inbound DTO — maps GET /api/v1/campaigns/{id}/creators response → CreatorShortlistPage / CreatorProfilePage
export class CreatorProfileDTO {
    constructor(apiData) {
        this.id             = apiData.id;
        this.name           = apiData.name;
        this.age            = apiData.age;
        this.gender         = apiData.gender;
        this.country        = apiData.country;
        this.vibeMatchScore = apiData.vibeMatchScore ?? 0;

        // the three signals behind the score (0-100 each) - null on old data,
        // in which case the card just skips drawing the alignment bar
        this.emotionalAlignmentScore     = apiData.emotionalAlignmentScore ?? null;
        this.categoryOverlapScore        = apiData.categoryOverlapScore ?? null;
        this.platformCompatibilityScore  = apiData.platformCompatibilityScore ?? null;

        // Each platform: { name, handle, followers }
        this.platforms      = apiData.platforms ?? [];

        this.emotionalProfile = apiData.emotionalProfile ?? {};
    }

    // Returns the top N emotion keys sorted by value — used by card and profile views
    getTopVibes(count = 3) {
        return Object.entries(this.emotionalProfile)
            .sort(([, a], [, b]) => b - a)
            .slice(0, count)
            .map(([key]) => key);
    }

    static from(apiData) {
        return new CreatorProfileDTO(apiData);
    }

    static fromList(apiList) {
        return apiList.map(CreatorProfileDTO.from);
    }
}
