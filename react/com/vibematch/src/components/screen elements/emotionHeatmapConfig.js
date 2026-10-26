/** Canonical eight Plutchik dimensions. Display filtering never changes score inputs. */
export const EMOTION_NOISE_FLOOR = 5;
export const EMOTION_KEYS = ["joy", "trust", "fear", "surprise", "sadness", "disgust", "anger", "anticipation"];
export const EMOTION_COLOURS = {
    joy: "#fde047",
    trust: "#4ade80",
    fear: "#6366f1",
    surprise: "#38bdf8",
    sadness: "#3b82f6",
    disgust: "#a855f7",
    anger: "#dc2626",
    anticipation: "#f97316",
};
export const EMPTY_EMOTIONS = Object.fromEntries(EMOTION_KEYS.map(key => [key, 0]));
export function validateSuggestedProfile(profile) {
    if (!profile || Object.keys(profile).length !== 8 || EMOTION_KEYS.some(key =>
        typeof profile[key] !== "number" || !Number.isFinite(profile[key]) || profile[key] < 0 || profile[key] > 100)
        || !EMOTION_KEYS.some(key => profile[key] > 0)) throw new Error("The AI returned an incomplete suggestion. Your strengths have been kept.");
    return Object.fromEntries(EMOTION_KEYS.map(key => [key, profile[key]]));
}
