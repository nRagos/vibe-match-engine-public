/**
 * Explains a saved emotional-alignment score using its original input snapshot.
 * Expanded rows retain numeric targets, strengths, and signed gaps so colour is
 * not required to understand the comparison.
 *
 * @author Gabriel Chetty
 */
import { EMOTION_KEYS, EMOTION_COLOURS } from "./screen elements/emotionHeatmapConfig";
import { displayStrength, explanationGaps, plainSummary } from "../utils/matchExplanation";
import { formatAnalysisTime } from "../utils/explainability";
import EvidenceCoverage, { EvidenceCoverageDetails } from "./EvidenceCoverage";

export default function MatchExplanation({ explanation }) {
    const gaps = explanationGaps(explanation);
    const byEmotion = Object.fromEntries(gaps.map(row => [row.key, row]));
    return <section className="match-explanation" aria-label="Vibe match explanation">
        <p className="explainability-label">Emotional alignment</p>
        <p className="explainability-summary">{plainSummary(gaps)}</p>
        <EvidenceCoverage coverage={explanation?.evidenceCoverage} />
        {gaps.length === EMOTION_KEYS.length && <details className="explainability-details" onClick={event => event.stopPropagation()} onKeyDown={event => event.stopPropagation()}>
            <summary>Why this score?</summary>
            <p>This score compares the communicated tone of the analysed content with your campaign’s eight emotion targets. All eight gaps have equal weight; larger gaps have greater influence.</p>
            <div className="emotion-comparison" role="table" aria-label="Campaign and creator emotion strengths">
                <div className="emotion-comparison-row emotion-comparison-heading" role="row">
                    <span role="columnheader">Emotion</span><span role="columnheader">Campaign / Creator</span><span role="columnheader">Gap (points)</span>
                </div>
                {EMOTION_KEYS.map(key => {
                    const row = byEmotion[key];
                    return <div className="emotion-comparison-row" role="row" key={key}>
                        <span role="cell" className="emotion-name"><span className="explanation-emotion-dot" style={{ background: EMOTION_COLOURS[key] }} aria-hidden="true" />{key}</span>
                        <div role="cell">
                            <div className="comparison-reading"><span>Campaign {displayStrength(row.target)}%</span><div className="comparison-track"><i style={{ width: `${row.target}%` }} /></div></div>
                            <div className="comparison-reading comparison-reading--creator"><span>Creator {displayStrength(row.measured)}%</span><div className="comparison-track"><i style={{ width: `${row.measured}%` }} /></div></div>
                        </div>
                        <span role="cell">{row.gap > 0 ? "+" : ""}{displayStrength(row.gap)}</span>
                    </div>;
                })}
            </div>
            <p className="explainability-meta">Score calculated {formatAnalysisTime(explanation.calculatedAt)}</p>
            <EvidenceCoverageDetails coverage={explanation.evidenceCoverage} />
        </details>}
    </section>;
}
