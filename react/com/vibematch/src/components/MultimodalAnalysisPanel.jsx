// Shows three AI models (Gemini visual, Imentiv audio, Imentiv text) processing a Short
// concurrently, their individual Plutchik results as each arrives, then the aggregated
// profile. This is the "how we got there" view in raw 8-axis Plutchik space, not the
// 12-axis UI vocabulary EmotionGrid shows elsewhere on this page.

import { useState } from "react";

// one colour family (indigo), three shades - dark / mid / light per model, and the
// blended result in the middle of the range. used to be orange + teal + purple + indigo,
// the UI review said standardise ("one light and one dark... throughout")
const GEMINI_COLOUR = "#312e81";     // visual - darkest
const IMENTIV_COLOUR = "#6366f1";    // audio - mid
const TEXT_COLOUR = "#a5b4fc";       // text - lightest
const AGGREGATED_COLOUR = "#4f46e5"; // blended

const PLUTCHIK_ORDER = [
    "joy",
    "trust",
    "fear",
    "surprise",
    "sadness",
    "disgust",
    "anger",
    "anticipation",
];

// audio prosody has no correlate for these two axes, so Imentiv never reports them
const AUDIO_UNMEASURABLE = new Set(["trust", "anticipation"]);

export default function MultimodalAnalysisPanel({
    stage,
    geminiScores,
    geminiElapsedMs,
    imentivScores,
    imentivElapsedMs,
    imentivSkipped,
    imentivSkipReason,
    textScores,
    textElapsedMs,
    textSkipped,
    textSkipReason,
    aggregatedScores,
    signalWeights,
}) {
    const [viewMode, setViewMode] = useState("blended"); // "blended" or "unblended"

    if (stage === "idle") {
        return null;
    }

    const audioResolved = imentivScores != null || imentivSkipped;
    const textResolved = textScores != null || textSkipped;
    const allModelsResolved = stage === "all-models-done" || stage === "aggregated";
    const compact = stage === "aggregated";

    return (
        <article className="analysis-panel">
            <style>{`
                @keyframes multimodal-spin {
                    to { transform: rotate(360deg); }
                }
            `}</style>

            <p className="form-label" style={{ fontSize: "12px" }}>MULTIMODAL ANALYSIS</p>
            <h2>Three AI models, one content reading</h2>

            <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr 1fr", gap: "12px", marginTop: "12px" }}>
                <ModelCard
                    colour={GEMINI_COLOUR}
                    name="Gemini"
                    modality="visual"
                    processingLabel="Analysing video..."
                    complete={stage !== "processing"}
                    elapsedMs={geminiElapsedMs}
                    compact={compact}
                    weight={signalWeights?.visual}
                />
                <ModelCard
                    colour={IMENTIV_COLOUR}
                    name="Imentiv"
                    modality="audio"
                    processingLabel="Measuring prosody..."
                    complete={audioResolved}
                    skipped={imentivSkipped}
                    skipReason={imentivSkipReason}
                    elapsedMs={imentivElapsedMs}
                    compact={compact}
                    weight={signalWeights?.audio}
                />
                <ModelCard
                    colour={TEXT_COLOUR}
                    name="Imentiv"
                    modality="text"
                    processingLabel="Analysing language..."
                    complete={textResolved}
                    skipped={textSkipped}
                    skipReason={textSkipReason}
                    elapsedMs={textElapsedMs}
                    compact={compact}
                    weight={signalWeights?.text}
                />
            </div>

            <BarChart
                stage={stage}
                viewMode={viewMode}
                setViewMode={setViewMode}
                geminiScores={geminiScores}
                imentivScores={imentivScores}
                textScores={textScores}
                aggregatedScores={aggregatedScores}
            />

            {stage === "aggregated" && viewMode === "blended" && (
                <p className="analysis-footnote">
                    Trust and Anticipation carried by visual and text signals (not measurable from audio prosody).
                </p>
            )}
        </article>
    );
}

function ModelCard({
    colour,
    name,
    modality,
    processingLabel,
    complete,
    skipped,
    skipReason,
    elapsedMs,
    compact,
    weight,
}) {
    if (compact) {
        return (
            <div className="signal-card" style={{ display: "flex", alignItems: "center", gap: "8px", padding: "0.75rem 1rem" }}>
                <ColourDot colour={colour} />
                <span style={cardNameStyle}>{name}</span>
                {skipped ? <SkippedIcon /> : <CheckIcon colour={colour} />}
                <span style={cardMetaStyle}>
                    {modality}{skipped ? ", skipped" : `, weight ${weight != null ? weight.toFixed(2) : "n/a"}`}
                </span>
            </div>
        );
    }

    return (
        <div className="signal-card">
            <div style={{ display: "flex", alignItems: "center", gap: "8px", marginBottom: "10px" }}>
                <ColourDot colour={colour} />
                <span style={cardNameStyle}>{name}</span>
                <span style={{ ...cardMetaStyle, textTransform: "uppercase" }}>{modality}</span>
            </div>
            {!complete && (
                <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                    <Spinner colour={colour} />
                    <span style={cardMetaStyle}>{processingLabel}</span>
                </div>
            )}
            {complete && skipped && (
                <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                    <SkippedIcon />
                    <span style={cardMetaStyle}>Skipped{skipReason ? `: ${skipReason}` : ""}</span>
                </div>
            )}
            {complete && !skipped && (
                <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                    <CheckIcon colour={colour} />
                    <span style={cardMetaStyle}>
                        Complete{elapsedMs != null ? ` (${(elapsedMs / 1000).toFixed(1)}s)` : ""}
                    </span>
                </div>
            )}
        </div>
    );
}

function BarChart({ stage, viewMode, setViewMode, geminiScores, imentivScores, textScores, aggregatedScores }) {
    const isAggregated = stage === "aggregated";
    const unblended = isAggregated && viewMode === "unblended";
    const effectiveStage = unblended ? "all-models-done" : stage;

    const heading =
        stage === "processing" ? "Emotion profile (waiting for signals)"
        : stage === "gemini-done" ? "Emotion profile (visual signal)"
        : stage === "all-models-done" ? "Emotion profile (visual, audio, and text)"
        : viewMode === "blended" ? "CONTENT EMOTION SIGNALS (BLENDED)"
        : "CONTENT EMOTION SIGNALS (PER AI MODEL)";

    return (
        <div style={{ marginTop: "18px" }}>
            <p className="form-label" style={{ fontSize: "12px" }}>{heading}</p>
            <div style={{ display: "flex", flexDirection: "column", gap: "8px", marginTop: "10px" }}>
                {PLUTCHIK_ORDER.map((emotion) => (
                    <EmotionRow
                        key={emotion}
                        emotion={emotion}
                        stage={effectiveStage}
                        geminiValue={geminiScores ? geminiScores[emotion] : null}
                        imentivValue={imentivScores ? imentivScores[emotion] : null}
                        textValue={textScores ? textScores[emotion] : null}
                        aggregatedValue={aggregatedScores ? aggregatedScores[emotion] : null}
                    />
                ))}
            </div>
            {isAggregated ? (
                <>
                    <ViewToggle viewMode={viewMode} setViewMode={setViewMode} />
                    <Legend stage={effectiveStage} />
                </>
            ) : (
                <Legend stage={stage} />
            )}
        </div>
    );
}

function ViewToggle({ viewMode, setViewMode }) {
    return (
        <div style={{ display: "flex", alignItems: "center", gap: "6px", marginTop: "12px" }}>
            <button
                onClick={() => setViewMode("blended")}
                style={{
                    fontFamily: "var(--custom-badge)",
                    fontSize: "11px",
                    fontWeight: 500,
                    padding: "4px 12px",
                    borderRadius: "4px",
                    border: "0.5px solid var(--border)",
                    cursor: "pointer",
                    background: viewMode === "blended" ? AGGREGATED_COLOUR : "transparent",
                    color: viewMode === "blended" ? "#fff" : "var(--text)",
                }}
            >
                Blended
            </button>
            <button
                onClick={() => setViewMode("unblended")}
                style={{
                    fontFamily: "var(--custom-badge)",
                    fontSize: "11px",
                    fontWeight: 500,
                    padding: "4px 12px",
                    borderRadius: "4px",
                    border: "0.5px solid var(--border)",
                    cursor: "pointer",
                    background: viewMode === "unblended" ? "var(--text-h)" : "transparent",
                    color: viewMode === "unblended" ? "#fff" : "var(--text)",
                }}
            >
                Unblended
            </button>
        </div>
    );
}

function EmotionRow({ emotion, stage, geminiValue, imentivValue, textValue, aggregatedValue }) {
    const notMeasuredByAudio = AUDIO_UNMEASURABLE.has(emotion);

    return (
        <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
            <span style={emotionLabelStyle}>{emotion}</span>

            <div style={{ flex: 1 }}>
                {stage === "processing" && (
                    <BarTrack>
                        <BarFill value={0} colour="var(--surface-container)" />
                    </BarTrack>
                )}

                {stage === "gemini-done" && (
                    <BarTrack>
                        <BarFill value={geminiValue} colour={GEMINI_COLOUR} />
                    </BarTrack>
                )}

                {stage === "all-models-done" && (
                    <div style={{ display: "flex", flexDirection: "column", gap: "2px" }}>
                        <BarTrack height={6}>
                            <BarFill value={geminiValue} colour={GEMINI_COLOUR} />
                        </BarTrack>
                        <BarTrack height={6} faded={notMeasuredByAudio}>
                            {!notMeasuredByAudio && <BarFill value={imentivValue} colour={IMENTIV_COLOUR} />}
                        </BarTrack>
                        <BarTrack height={6}>
                            <BarFill value={textValue} colour={TEXT_COLOUR} />
                        </BarTrack>
                    </div>
                )}

                {stage === "aggregated" && (
                    <BarTrack>
                        <BarFill value={aggregatedValue} colour={AGGREGATED_COLOUR} />
                    </BarTrack>
                )}
            </div>

            <div style={{ width: "32px", display: "flex", flexDirection: "column", gap: "2px" }}>
                {stage === "processing" && <span style={valueLabelStyle}>&nbsp;</span>}

                {stage === "gemini-done" && <ValueLabel value={geminiValue} />}

                {stage === "all-models-done" && (
                    <>
                        <ValueLabel value={geminiValue} />
                        {notMeasuredByAudio ? (
                            <span style={{ ...valueLabelStyle, opacity: 0.5 }}>n/a</span>
                        ) : (
                            <ValueLabel value={imentivValue} />
                        )}
                        <ValueLabel value={textValue} />
                    </>
                )}

                {stage === "aggregated" && <ValueLabel value={aggregatedValue} />}
            </div>
        </div>
    );
}

function Legend({ stage }) {
    if (stage === "processing") {
        return null;
    }
    if (stage === "gemini-done") {
        return (
            <div style={legendRowStyle}>
                <LegendSwatch colour={GEMINI_COLOUR} label="visual" />
            </div>
        );
    }
    if (stage === "all-models-done") {
        return (
            <div style={legendRowStyle}>
                <LegendSwatch colour={GEMINI_COLOUR} label="visual" />
                <LegendSwatch colour={IMENTIV_COLOUR} label="audio" />
                <LegendSwatch colour={TEXT_COLOUR} label="text" />
            </div>
        );
    }
    return (
        <div style={legendRowStyle}>
            <LegendSwatch colour={AGGREGATED_COLOUR} label="blended" />
        </div>
    );
}

function LegendSwatch({ colour, label }) {
    return (
        <span style={{ display: "flex", alignItems: "center", gap: "6px", ...cardMetaStyle }}>
            <span style={{ display: "inline-block", width: "10px", height: "10px", borderRadius: "2px", background: colour }} />
            {label}
        </span>
    );
}

function BarTrack({ children, height = 8, faded = false }) {
    return (
        <div style={{
            position: "relative",
            width: "100%",
            height: `${height}px`,
            background: "var(--surface-container)",
            borderRadius: "3px",
            overflow: "hidden",
            opacity: faded ? 0.35 : 1,
        }}
        >
            {children}
        </div>
    );
}

function BarFill({ value, colour }) {
    const percent = Math.max(0, Math.min(100, (value ?? 0) * 100));
    return (
        <div style={{
            height: "100%",
            width: `${percent}%`,
            background: colour,
            borderRadius: "3px",
        }}
        />
    );
}

function ValueLabel({ value }) {
    return <span style={valueLabelStyle}>{value != null ? `${Math.round(value * 100)}%` : "-"}</span>;
}

function ColourDot({ colour }) {
    return (
        <span style={{ display: "inline-block", width: "8px", height: "8px", borderRadius: "50%", background: colour, flexShrink: 0 }} />
    );
}

function CheckIcon({ colour }) {
    return (
        <span style={{
            display: "inline-flex",
            alignItems: "center",
            justifyContent: "center",
            width: "14px",
            height: "14px",
            borderRadius: "50%",
            background: colour,
            color: "#ffffff",
            fontSize: "10px",
            lineHeight: 1,
            flexShrink: 0,
        }}
        >
            ✓
        </span>
    );
}

function SkippedIcon() {
    return (
        <span style={{
            display: "inline-flex",
            alignItems: "center",
            justifyContent: "center",
            width: "14px",
            height: "14px",
            borderRadius: "50%",
            background: "var(--surface-container-high)",
            color: "var(--text)",
            fontSize: "10px",
            lineHeight: 1,
            flexShrink: 0,
        }}
        >
            ×
        </span>
    );
}

function Spinner({ colour }) {
    return (
        <div style={{
            width: "14px",
            height: "14px",
            borderRadius: "50%",
            border: `2px solid ${colour}`,
            borderTopColor: "transparent",
            animation: "multimodal-spin 1s linear infinite",
            flexShrink: 0,
        }}
        />
    );
}

const cardNameStyle = {
    fontFamily: "var(--custom-heading)",
    fontSize: "13px",
    fontWeight: 600,
    color: "var(--text-h)",
};

const cardMetaStyle = {
    fontFamily: "var(--custom-badge)",
    fontSize: "11px",
    color: "var(--text)",
};

const emotionLabelStyle = {
    width: "90px",
    flexShrink: 0,
    textAlign: "right",
    fontFamily: "var(--custom-badge)",
    fontSize: "11px",
    color: "var(--text)",
    textTransform: "uppercase",
};

const valueLabelStyle = {
    fontFamily: "var(--custom-badge)",
    fontSize: "11px",
    color: "var(--text-h)",
};

const legendRowStyle = {
    display: "flex",
    gap: "12px",
    marginTop: "10px",
};
