/**
 * Presents recorded video and source coverage without inventing a confidence score.
 * Historical records with no coverage remain explicitly unavailable, and the last
 * contributing analysis time stays distinct from the score calculation time.
 *
 * @author Gabriel Chetty
 */
import { formatAnalysisTime } from "../utils/explainability";
import { ANALYSIS_SOURCES, availableEvidenceSources, textSourceMeaning } from "../utils/analysisSources";

export default function EvidenceCoverage({ coverage }) {
    if (!coverage) return <p className="explainability-meta">Evidence coverage was not recorded for this result.</p>;
    const available = availableEvidenceSources(coverage);
    const count = coverage.contributingVideoCount;
    return <div className="evidence-coverage">
        <p className="explainability-meta"><strong>Evidence:</strong> {count} {count === 1 ? "video" : "videos"} · Last analysed {formatAnalysisTime(coverage.lastAnalysedAt)}</p>
        <p className="explainability-meta"><strong>Sources:</strong> {available.map(source => source.label).join(" · ") || "No source coverage recorded"}</p>
    </div>;
}

export function EvidenceCoverageDetails({ coverage }) {
    if (!coverage) return <p>Refresh a video to record coverage for the current profile, then rerun campaign matching.</p>;
    return <ul className="evidence-source-list">
        {ANALYSIS_SOURCES.map(source => <li key={source.key}>
            <strong>{source.label} — {source.provider}</strong>
            <span>{source.label} analysis available for {coverage.sourceVideoCounts?.[source.key] ?? 0} of {coverage.contributingVideoCount} videos.</span>
            <span>{source.key === "imentivText" ? textSourceMeaning(coverage.sourceInputKinds?.imentivText) : source.meaning}</span>
        </li>)}
        <li>A measured strength of zero is a reading. An unavailable source supplied no reading.</li>
    </ul>;
}
