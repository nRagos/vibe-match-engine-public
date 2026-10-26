/**
 * Shares emotion-edit validation, status rules, and decimal comparisons.
 * Independent strengths do not need to sum to 100; empty or invalid input must
 * remain invalid instead of being silently treated as a measured zero.
 *
 * @author Gabriel Chetty
 */
import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";

export function canEditCampaignEmotions(status) {
    return status === "APPROVED" || status === "REVIEWING";
}

export function emotionEditRestriction(status) {
    if (canEditCampaignEmotions(status)) return "";
    if (status === "MATCHING") return "Emotion targets are read-only while matching runs.";
    if (status === "FINALISED") return "Finalised campaigns have read-only emotion targets.";
    if (status === "ARCHIVED") return "Archived campaigns have read-only emotion targets.";
    if (status === "PENDING_APPROVAL") return "Emotion targets are read-only while the campaign awaits approval.";
    return "Emotion editing is available for approved campaigns and campaigns in review.";
}

export function parseEmotionDraft(draft) {
    return Object.fromEntries(EMOTION_KEYS.map(key => [key,
        draft[key] === "" || draft[key] == null ? Number.NaN : Number(draft[key])]));
}

export function validEmotionDraft(profile) {
    return EMOTION_KEYS.every(key => Number.isFinite(profile[key]) && profile[key] >= 0 && profile[key] <= 100)
        && EMOTION_KEYS.some(key => profile[key] > 0);
}

export function campaignEmotionsChanged(campaign, profile) {
    return Boolean(campaign.emotionReviewRequired) || EMOTION_KEYS.some(key =>
        !Number.isFinite(profile[key]) || !Number.isFinite(campaign.emotionalProfile?.[key])
        || Math.abs(profile[key] - campaign.emotionalProfile[key]) > 1e-10);
}

export function sameSuggestion(left, right) {
    const stable = value => JSON.stringify(value ?? null, (_key, item) =>
        item && typeof item === "object" && !Array.isArray(item)
            ? Object.fromEntries(Object.entries(item).sort(([a], [b]) => a.localeCompare(b))) : item);
    return stable(left) === stable(right);
}
