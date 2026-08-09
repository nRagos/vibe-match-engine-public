/**
 * Defines the shared emotion order, palette, and Plutchik-to-vibe projection used
 * by creator-analysis results and the rest of the frontend emotion views.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
// keep one explicit order so charts and analysis grids do not depend on API
// property order, and so absent emotions still have a predictable position.

// below this an emotion is noise not signal - don't print it
export const EMOTION_NOISE_FLOOR = 5;

export const EMOTION_KEYS = [
    "excitement",
    "playfulness",
    "edginess",
    "serenity",
    "empowerment",
    "warmth",
    "joy",
    "anger",
    "sadness",
    "intensity",
    "inspiration",
    "seriousness",
];

// mirrors .emotion-colours in index.css - change a colour in both places
export const EMOTION_COLOURS = {
    excitement: "#f97316",
    serenity: "#38bdf8",
    empowerment: "#ef4444",
    playfulness: "#4ade80",
    warmth: "#fb923c",
    joy: "#fde047",
    anger: "#dc2626",
    sadness: "#6366f1",
    intensity: "#a855f7",
    edginess: "#f43f5e",
    inspiration: "#ec4899",
    seriousness: "#3b82f6",
};

// Gemini/API values can be missing, numeric strings, or outside the expected
// range; normalise them to a safe 0..1 value before any UI calculation.
const clampScore = (value) => {
    const score = Number(value);
    return Number.isFinite(score) ? Math.min(1, Math.max(0, score)) : 0;
};

// derived vibes give each contributing Plutchik signal equal influence.
const average = (scores, keys) => (
    keys.reduce((total, key) => total + clampScore(scores?.[key]), 0) / keys.length
);

// Mirrors EmotionTheoryMapper.plutchikToCampaignVibes so creator-analysis
// results use the same twelve audience-facing emotions as the rest of the UI.
// The same projection accepts a single Gemini result or the weighted creator profile.
export function plutchikToVibeScores(scores = {}) {
    const sourceScores = scores ?? {};
    return {
        excitement: average(sourceScores, ["joy", "anticipation", "surprise"]),
        playfulness: average(sourceScores, ["joy", "surprise"]),
        edginess: average(sourceScores, ["surprise", "disgust", "anger"]),
        serenity: average(sourceScores, ["joy", "trust"]),
        empowerment: average(sourceScores, ["joy", "trust", "anticipation"]),
        warmth: average(sourceScores, ["joy", "trust"]),
        joy: clampScore(sourceScores.joy),
        anger: clampScore(sourceScores.anger),
        sadness: clampScore(sourceScores.sadness),
        intensity: average(sourceScores, ["fear", "surprise", "anger", "anticipation"]),
        inspiration: average(sourceScores, ["joy", "trust", "anticipation"]),
        seriousness: average(sourceScores, ["trust", "fear", "sadness", "disgust"]),
    };
}
