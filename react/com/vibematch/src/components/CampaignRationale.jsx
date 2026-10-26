/**
 * Explains the accepted suggestion rather than rewriting reasons after manual edits.
 * Original suggested strengths determine the leading reasons; current strengths
 * are compared separately to show adjustments and an earlier-brief notice.
 *
 * @author Gabriel Chetty
 */
import { EMOTION_KEYS, EMOTION_COLOURS } from "./screen elements/emotionHeatmapConfig";
import { displayStrength } from "../utils/matchExplanation";
import { formatAnalysisTime } from "../utils/explainability";

export default function CampaignRationale({ suggestion, currentStrengths = {}, brief, manual = false }) {
    if (!suggestion || suggestion.origin === "MANUAL") return <p className="explainability-meta">
        {manual || suggestion?.origin === "MANUAL" ? "Emotion strengths set manually." : "No suggestion rationale was recorded for this campaign."}
    </p>;
    const ranked = [...EMOTION_KEYS].sort((a, b) => suggestion.emotionalProfile[b] - suggestion.emotionalProfile[a]);
    const activeBrief = brief ?? suggestion.currentBrief;
    function reasonRow(key) {
        const original = suggestion.emotionalProfile[key];
        const current = currentStrengths[key];
        const changed = typeof current === "number" && Math.abs(current - original) > 0.000001;
        const rationale = suggestion.rationales?.[key];
        return <li key={key}>
            <div className="rationale-emotion"><strong className="emotion-name"><span className="explanation-emotion-dot" style={{ background: EMOTION_COLOURS[key] }} aria-hidden="true" />{key} · suggested {displayStrength(original)}%</strong>
                {changed && <span className="rationale-adjusted">Adjusted by you · now {displayStrength(current)}%</span>}</div>
            <p>{rationale?.reason || "No reason recorded."}</p>
            {rationale?.briefCue && <p className="explainability-meta">Brief cue: “{rationale.briefCue}”</p>}
            {rationale?.inferred && <span className="explainability-meta">Inferred from the brief’s context.</span>}
        </li>;
    }
    return <section className="campaign-rationale" aria-label="Campaign suggestion rationale">
        <h3>Why these emotion strengths?</h3>
        <p>{suggestion.summary}</p>
        <p className="explainability-meta">These reasons explain the original AI suggestion.</p>
        {typeof activeBrief === "string" && activeBrief.trim() !== suggestion.brief.trim() && <p role="status" className="field-warning">This suggestion is based on an earlier brief. Generate a new suggestion to use the updated brief.</p>}
        <ul className="rationale-reasons">{ranked.slice(0, 3).map(reasonRow)}</ul>
        <details className="explainability-details">
            <summary>Reasons for all eight emotions</summary>
            <ul className="rationale-reasons">{EMOTION_KEYS.map(reasonRow)}</ul>
            <p className="explainability-meta">Suggested {formatAnalysisTime(suggestion.generatedAt)} · {suggestion.model}</p>
            <p className="explainability-meta">Original brief: {suggestion.brief}</p>
        </details>
    </section>;
}
