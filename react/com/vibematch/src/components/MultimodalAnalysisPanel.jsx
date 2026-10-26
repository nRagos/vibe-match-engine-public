import { useState } from "react";
import { EMOTION_KEYS, EMOTION_COLOURS } from "./screen elements/emotionHeatmapConfig";

const AGGREGATED_COLOUR = "#4f46e5";
const SOURCES = [
    { key: "gemini", name: "Gemini video", colour: "#312e81", base: .60 },
    { key: "imentivAudio", name: "Imentiv voice", colour: "#6366f1", base: .40 },
    { key: "imentivText", name: "Imentiv text", colour: "#a5b4fc", base: .20 },
];
const percent = value => value == null ? "Not measured" : `${Math.round(value * 100)}%`;

export default function MultimodalAnalysisPanel({ stage, geminiScores, imentivScores, imentivSkipped,
    textScores, textSkipped, aggregatedScores, signalWeights, geminiSkipped = false }) {
    const [view, setView] = useState("blended");
    if (stage === "idle") return null;
    const scores = { gemini: geminiScores, imentivAudio: imentivScores, imentivText: textScores };
    const complete = stage === "aggregated";
    const skipped = { gemini: geminiSkipped || (complete && !geminiScores), imentivAudio: imentivSkipped, imentivText: textSkipped };
    return <article className="analysis-panel">
        <p className="form-label">MULTIMODAL ANALYSIS</p>
        <h2>Two providers, three signals</h2>
        <div className="provider-cards">
            {SOURCES.map(source => <div className="signal-card" key={source.key}>
                <strong><i aria-hidden="true" className="provider-colour-marker" style={{ background: source.colour }} />{source.name}</strong>
                <p>{scores[source.key] ? "Complete" : skipped[source.key] ? "Unavailable / skipped" : "Processing..."}</p>
                <small>Base weight {source.base.toFixed(2)}</small>
            </div>)}
        </div>
        <div className="provider-view-toggle" role="group" aria-label="Emotion result view">
            <button type="button" className="btn-secondary" aria-pressed={view === "blended"} onClick={() => setView("blended")}>Blended</button>
            <button type="button" className="btn-secondary" aria-pressed={view === "unblended"} onClick={() => setView("unblended")}>Unblended</button>
        </div>
        <p className="form-label">{view === "blended" ? "CURRENT VIDEO - BLENDED" : "CURRENT VIDEO - PER PROVIDER"}</p>
        {EMOTION_KEYS.map(emotion => <div className="provider-emotion-row" key={emotion}>
            <span className="provider-emotion-label"><i aria-hidden="true" className="provider-colour-marker" style={{ background: EMOTION_COLOURS[emotion] }} />{emotion}</span>
            <div>
                {(view === "blended" ? [{ key: "blend", name: "Blended", colour: AGGREGATED_COLOUR, values: aggregatedScores }]
                    : SOURCES.map(s => ({ ...s, values: scores[s.key] }))).map(source => {
                    const value = source.values?.[emotion];
                    return <div key={source.key} className="provider-reading" aria-label={`${source.name}, ${emotion}: ${percent(value)}`}>
                        <div className="progress-track"><div className="progress-fill" style={{ width: `${value == null ? 0 : value * 100}%`, background: source.colour }} /></div>
                        <small>{value == null ? "n/a" : percent(value)}</small>
                    </div>;
                })}
            </div>
        </div>)}
        <p className="analysis-footnote">Unblended readings have already been mapped into these eight emotions. Voice does not measure trust or anticipation. Missing readings are not zero.</p>
        {complete && signalWeights && <details><summary>Effective blend weights</summary>
            <p>Weights are divided by the total available for each emotion.</p>
            {EMOTION_KEYS.map(emotion => <p key={emotion}><strong>{emotion}:</strong>{" "}
                {SOURCES.filter(s => signalWeights[emotion]?.[s.key] != null).map(s => `${s.name}: ${Math.round(signalWeights[emotion][s.key] * 100)}%`).join(" / ") || "Not measured"}
            </p>)}
        </details>}
    </article>;
}
