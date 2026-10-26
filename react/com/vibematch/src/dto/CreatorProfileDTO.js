// Inbound DTO — maps GET /api/v1/campaigns/{id}/creators response → CreatorShortlistPage / CreatorProfilePage
export class CreatorProfileDTO {
    constructor(apiData) {
        this.id             = apiData.id;
        this.name           = apiData.name;
        // null for anyone without a real photo, avatar falls back to initials
        this.profileImageUrl = apiData.profileImageUrl ?? null;
        this.age            = apiData.age;
        this.gender         = apiData.gender;
        this.country        = apiData.country;
        this.vibeMatchScore = apiData.vibeMatchScore ?? 0;
        this.matchExplanation = apiData.matchExplanation ?? null;
        this.evidenceCoverage = apiData.evidenceCoverage ?? null;
        this.profileUpdatedAt = apiData.profileUpdatedAt ?? null;

        // the signal behind the score (0-100). null on old data, card skips the bar then
        this.emotionalAlignmentScore     = apiData.emotionalAlignmentScore ?? null;

        // Each platform: { name, handle, followers }
        this.platforms      = apiData.platforms ?? [];

        this.emotionalProfile = apiData.emotionalProfile ?? {};
        this.previousEmotionalProfile = apiData.previousEmotionalProfile ?? {};
        this.emotionRefreshRequired = apiData.emotionRefreshRequired ?? !apiData.hasEmotionalProfile;
        this.contributingVideoCount = apiData.contributingVideoCount ?? 0;
        this.awaitingRefreshCount = apiData.awaitingRefreshCount ?? 0;

        // false = the AI pipeline hasn't profiled them yet. defaulting to true would
        // hide the badge on any response that forgot the field, which is the wrong way
        // round - better to over-report "not analysed" than to quietly claim they are
        this.hasEmotionalProfile = apiData.hasEmotionalProfile ?? false;

        // what the creator's comment sections feel - { vibes, rawEmotions, commentCount,
        // shortsAnalysed, updatedAt }. export-only insight, never part of the match score.
        // null until comments on an analysed Short have been read
        this.audienceProfile = apiData.audienceProfile ?? null;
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
