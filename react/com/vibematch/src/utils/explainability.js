/**
 * Validates accepted rationale metadata and formats recorded analysis times.
 * Suggestion acceptance is all-or-nothing so incomplete provider output cannot
 * replace either the user's current controls or an already accepted rationale.
 *
 * @author Gabriel Chetty
 */
import { EMOTION_KEYS, validateSuggestedProfile } from "../components/screen elements/emotionHeatmapConfig";

export function formatAnalysisTime(value) {
    if (!value || !Number.isFinite(new Date(value).getTime())) return "time not recorded";
    return new Intl.DateTimeFormat(undefined, {
        year: "numeric", month: "short", day: "numeric", hour: "2-digit", minute: "2-digit", timeZoneName: "short",
    }).format(new Date(value));
}

// Validate the complete response before changing the editable strengths or accepted rationale.
export function acceptCampaignSuggestion(result, brief) {
    const emotionalProfile = validateSuggestedProfile(result.emotionalProfile);
    if (!result.summary?.trim() || !result.model || !result.promptVersion
        || !result.generatedAt || !Number.isFinite(new Date(result.generatedAt).getTime())
        || !EMOTION_KEYS.every(key => {
            const rationale = result.rationales?.[key];
            return rationale?.reason?.trim() && typeof rationale.inferred === "boolean"
                && (rationale.inferred || rationale.briefCue?.trim())
                && (!rationale.briefCue || brief.toLowerCase().includes(rationale.briefCue.toLowerCase()));
        })) throw new Error("The AI returned an incomplete rationale. Your strengths have been kept.");
    return { origin: "AI", brief: result.brief ?? brief.trim(), currentBrief: brief.trim(), emotionalProfile, summary: result.summary,
        rationales: result.rationales, model: result.model, promptVersion: result.promptVersion, generatedAt: result.generatedAt };
}
