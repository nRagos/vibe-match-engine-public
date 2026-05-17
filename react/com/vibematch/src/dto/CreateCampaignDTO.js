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
        this.platforms     = formData.platforms ?? [];

        // Split JS [min, max] array into two discrete fields Java can bind
        this.followerMin   = formData.followerRange?.[0] ?? 0;
        this.followerMax   = formData.followerRange?.[1] ?? 1_000_000;

        this.emotionalProfile = {
            excitement:  formData.excitement  ?? 0,
            serenity:    formData.serenity    ?? 0,
            empowerment: formData.empowerment ?? 0,
            playfulness: formData.playfulness ?? 0,
            warmth:      formData.warmth      ?? 0,
            joy:         formData.joy         ?? 0,
            anger:       formData.anger       ?? 0,
            sadness:     formData.sadness     ?? 0,
            intensity:   formData.intensity   ?? 0,
            edginess:    formData.edginess    ?? 0,
            inspiration: formData.inspiration ?? 0,
            seriousness: formData.seriousness ?? 0,
        };
    }
}
