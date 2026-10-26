/**
 * Generates deterministic score wording shared by the interface and PDF exports.
 * Comparisons use full decimal precision; only displayed strengths are rounded.
 * The summary describes communicated content tone rather than creator personality.
 *
 * @author Gabriel Chetty
 */
import { clampPercent } from "./formatters";
import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";

// within this many points = "basically nailed it"
const CLOSE_ENOUGH = 10;
// Prefer prominent campaign targets, while retaining useful matches on low targets.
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

// Prefer close prominent targets; matching a low target also describes useful restraint.
export function strengths(gaps, count = 2) {
    return gaps
        .filter((g) => Math.abs(g.gap) <= CLOSE_ENOUGH)
        .sort((a, b) => Number(b.target >= ASKED_FOR) - Number(a.target >= ASKED_FOR)
            || (a.target >= ASKED_FOR ? b.target - a.target : Math.abs(a.gap) - Math.abs(b.gap)))
        .slice(0, count);
}

// the biggest misses - "low" if they under-deliver, "too much" if they overshoot
export function penalties(gaps, count = 2) {
    return gaps.filter((g) => Math.abs(g.gap) > CLOSE_ENOUGH)
        .sort((a, b) => Math.abs(b.gap) - Math.abs(a.gap)).slice(0, count);
}

export function displayStrength(value) {
    return Number(value.toFixed(1)).toString();
}

function describePenalty(g) {
    const direction = g.gap < 0 ? "below" : "above";
    return `${g.key} is ${displayStrength(Math.abs(g.gap))} points ${direction} your target`;
}

// Shared deterministic wording for the score UI and PDF reports.
export function plainSummary(gaps) {
    if (!gaps.length) return "A detailed explanation was not recorded for this score. Rerun matching to add one.";
    if (gaps.length === EMOTION_KEYS.length && gaps.every(g => Math.abs(g.gap) <= CLOSE_ENOUGH))
        return "The communicated tone closely matches your campaign across all eight emotions.";
    const good = strengths(gaps).map((g) => g.target < ASKED_FOR ? `the low ${g.key} target` : g.key);
    const bad = penalties(gaps).map(describePenalty);

    const parts = [];
    if (good.length) parts.push(`Close to your target for ${good.join(" and ")}`);
    if (bad.length) parts.push(`the largest differences are: ${bad.join(" and ")}`);
    if (!parts.length) return "The available emotion strengths are close to your target.";

    const sentence = parts.join("; ");
    return sentence.charAt(0).toUpperCase() + sentence.slice(1) + ".";
}

export function explanationGaps(explanation) {
    if (!explanation) return [];
    return emotionGaps(explanation.campaignStrengths, explanation.creatorStrengths);
}

// how comfortably they cleared the bar. everyone in a shortlist already passed,
// so this is about margin, not pass/fail
export function verdict(score, threshold = 70) {
    const margin = clampPercent(score) - threshold;
    if (margin >= 15) return "Strong fit";
    if (margin >= 5) return "Good fit";
    return "Borderline";
}
