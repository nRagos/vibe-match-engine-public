import { EMOTION_KEYS, EMPTY_EMOTIONS } from "../components/screen elements/emotionHeatmapConfig";

export const coverage = { contributingVideoCount: 12, lastAnalysedAt: "2026-10-25T12:30:00Z",
    sourceVideoCounts: { gemini: 12, imentivAudio: 9, imentivText: 12 }, mappingVersion: "test" };
export const explanation = { campaignStrengths: { ...EMPTY_EMOTIONS, joy: 80, trust: 70, anticipation: 60 },
    creatorStrengths: { ...EMPTY_EMOTIONS, joy: 76.25, trust: 65, anticipation: 25 },
    evidenceCoverage: coverage, calculatedAt: "2026-10-25T12:35:00Z", creatorProfileUpdatedAt: "2026-10-25T12:30:00Z" };

export function suggestionResponse(emotionalProfile = { ...EMPTY_EMOTIONS, joy: 75, trust: 25 }) {
    return { usable: true, emotionalProfile, summary: "Joyful reassurance", model: "fixture-model",
        promptVersion: "explainable-test", generatedAt: "2026-10-25T12:30:00Z",
        rationales: Object.fromEntries(EMOTION_KEYS.map(key => [key, {
            reason: `${key} follows the campaign context.`, briefCue: "", inferred: true,
        }])) };
}
