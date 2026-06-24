// Inbound DTO — maps GET /api/v1/creators/{id}/emotion-heatmap response → CreatorProfilePage heatmap
export class CreatorEmotionHeatmapDTO {
    constructor(apiData) {
        this.creatorId   = apiData.creatorId;
        this.creatorName = apiData.creatorName;

        // Overall arc movement (STABLE / RISING / FALLING / SPIKING / MIXED), null without an arc
        this.arcShape    = apiData.arcShape ?? null;
        this.peakEmotion = apiData.peakEmotion ?? null;

        // Aggregate vibe values { excitement: 0–100, ... } from the consolidated profile
        this.overall = apiData.overall ?? {};

        // Each segment: { startPosition, endPosition, startSecond, endSecond, emotions: { key: 0–100 } }
        this.segments = apiData.segments ?? [];
    }

    // True when there is nothing to draw — UI shows an empty state instead of a grid
    isEmpty() {
        return Object.keys(this.overall).length === 0 && this.segments.length === 0;
    }

    static from(apiData) {
        return new CreatorEmotionHeatmapDTO(apiData);
    }
}
