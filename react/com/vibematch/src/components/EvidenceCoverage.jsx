/**
 * Presents recorded video and source coverage without inventing a confidence score.
 * Historical records with no coverage remain explicitly unavailable, and the last
 * contributing analysis time stays distinct from the score calculation time.
 *
 * @author Gabriel Chetty
 */
import { formatAnalysisTime } from "../utils/explainability";

const SOURCES = [
    { key: "gemini", label: "Video", provider: "Gemini", meaning: "Video context and delivery." },
    { key: "imentivAudio", label: "Voice", provider: "Imentiv", meaning: "Vocal expression." },
    { key: "imentivText", label: "Text", provider: "Imentiv", meaning: "Analysis of Gemini’s generated video summary. This text source depends on the video interpretation." },
];

export default function EvidenceCoverage({ coverage }) {
    if (!coverage) return <p className="explainability-meta">Evidence coverage was not recorded for this result.</p>;
    const available = SOURCES.filter(source => coverage.sourceVideoCounts?.[source.key] > 0);
    const count = coverage.contributingVideoCount;
    return <div className="evidence-coverage">
        <p className="explainability-meta"><strong>Evidence:</strong> {count} {count === 1 ? "video" : "videos"} · Last analysed {formatAnalysisTime(coverage.lastAnalysedAt)}</p>
        <p className="explainability-meta"><strong>Sources:</strong> {available.map(source => source.label).join(" · ") || "No source coverage recorded"}</p>
    </div>;
}

export function EvidenceCoverageDetails({ coverage }) {
    if (!coverage) return <p>Refresh a video to record coverage for the current profile, then rerun campaign matching.</p>;
    return <ul className="evidence-source-list">
        {SOURCES.map(source => <li key={source.key}>
            <strong>{source.label} — {source.provider}</strong>
            <span>{source.label} analysis available for {coverage.sourceVideoCounts?.[source.key] ?? 0} of {coverage.contributingVideoCount} videos.</span>
            <span>{source.key === "imentivText" && coverage.sourceInputKinds?.imentivText?.includes("TRANSCRIPT")
                ? coverage.sourceInputKinds.imentivText.includes("GEMINI_SUMMARY")
                    ? "Analysis of video transcripts and Gemini-generated summaries, according to each video's recorded input."
                    : "Analysis of the video's spoken transcript. This source does not depend on Gemini's video summary."
                : source.meaning}</span>
        </li>)}
        <li>A measured strength of zero is a reading. An unavailable source supplied no reading.</li>
    </ul>;
}
