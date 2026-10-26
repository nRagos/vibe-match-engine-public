import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";
// Outbound DTO — maps NewCampaignPage form state → POST /api/v1/campaigns
// Matches Java CreateCampaignDTO @RequestBody field names exactly.
export class CreateCampaignDTO {
    constructor(formData) {
        this.campaignName  = formData.campaignName;
        this.brand         = formData.brand;
        this.description   = formData.description;
        this.launchDate    = formData.launchDate;
        // budget removed from the campaign builder
        // this.budget        = formData.budget ? Number(formData.budget) : null;
        this.region        = formData.region;

        // one entry per selected channel - platform name plus its own follower range
        this.platformRequirements = (formData.platforms ?? []).map(p => ({
            platform: p,
            followerMin: formData.platformFollowerRanges?.[p]?.[0] ?? 0,
            followerMax: formData.platformFollowerRanges?.[p]?.[1] ?? 1_000_000,
        }));

        // "lifestyle, vlog, , ootd" -> ["lifestyle", "vlog", "ootd"]
        // split on commas only (multi-word keywords are a thing), trim, drop empties, dedupe
        this.keywords = [...new Set(
            (formData.keywords ?? "")
                .split(",")
                .map(k => k.trim().toLowerCase())
                .filter(Boolean)
        )];

        // minimum match score to make the shortlist, as a whole percent
        this.vibeThreshold = formData.vibeThreshold ?? 70;

        this.emotionalProfile = Object.fromEntries(EMOTION_KEYS.map(key => [key, formData[key] ?? 0]));
        this.campaignSuggestion = formData.campaignSuggestion
            ? { ...formData.campaignSuggestion, currentBrief: formData.suggestionBrief ?? formData.campaignSuggestion.currentBrief ?? formData.campaignSuggestion.brief }
            : null;
    }
}
