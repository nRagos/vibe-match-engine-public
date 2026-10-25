import { clampPercent } from "./formatters";
import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";

// turns "campaign wanted X, creator gives Y" into words a brand manager can act on.
// lives on its own so the pdf AND the on-screen explainability (#14) can share it

// within this many points = "basically nailed it"
const CLOSE_ENOUGH = 10;
// an emotion the brand dialled below this isn't something they really asked for,
// so it doesn't count as a strength when the creator happens to match it
const ASKED_FOR = 30;

// one row per emotion both sides have: target, measured, and the gap between them.
// sorted worst gap first, because that's what drags the score down
export function emotionGaps(campaignEmotions = {}, creatorEmotions = {}) {
    return EMOTION_KEYS
        .filter((key) => typeof campaignEmotions?.[key] === "number" && Number.isFinite(campaignEmotions[key])
            && typeof creatorEmotions?.[key] === "number" && Number.isFinite(creatorEmotions[key]))
        .map((key) => {
            const target = clampPercent(campaignEmotions[key]);
            const measured = clampPercent(creatorEmotions[key]);
            return { key, target, measured, gap: measured - target };
        })
        .sort((a, b) => Math.abs(b.gap) - Math.abs(a.gap));
}

// the stuff the brand actually wanted AND the creator delivers, best first
export function strengths(gaps, count = 2) {
    return gaps
        .filter((g) => g.target >= ASKED_FOR && Math.abs(g.gap) <= CLOSE_ENOUGH)
        .sort((a, b) => b.target - a.target)
        .slice(0, count);
}

// the biggest misses - "low" if they under-deliver, "too much" if they overshoot
export function penalties(gaps, count = 2) {
    return gaps.filter((g) => Math.abs(g.gap) > CLOSE_ENOUGH).slice(0, count);
}

function describePenalty(g) {
    const direction = g.gap < 0 ? "low" : "too much";
    return `${direction} ${g.key} (wanted ${Math.round(g.target)}, got ${Math.round(g.measured)})`;
}

// e.g. "Strong on anticipation and joy; penalised for low trust (wanted 70, got 25)."
export function plainSummary(gaps) {
    const good = strengths(gaps).map((g) => g.key);
    const bad = penalties(gaps).map(describePenalty);

    const parts = [];
    if (good.length) parts.push(`Strong on ${good.join(" and ")}`);
    if (bad.length) parts.push(`penalised for ${bad.join(" and ")}`);
    if (!parts.length) return "Close to the target across the board, with no single emotion standing out.";

    const sentence = parts.join("; ");
    return sentence.charAt(0).toUpperCase() + sentence.slice(1) + ".";
}

// how comfortably they cleared the bar. everyone in a shortlist already passed,
// so this is about margin, not pass/fail
export function verdict(score, threshold = 70) {
    const margin = clampPercent(score) - threshold;
    if (margin >= 15) return "Strong fit";
    if (margin >= 5) return "Good fit";
    return "Borderline";
}
