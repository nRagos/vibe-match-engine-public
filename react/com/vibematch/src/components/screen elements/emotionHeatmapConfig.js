// below this an emotion is noise not signal - don't print it. mentors were clear
// that zeros and near-zeros dilute the picture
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

// Mirrors the .emotion-colours palette in index.css.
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
