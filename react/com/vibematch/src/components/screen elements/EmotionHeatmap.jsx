import { clampPercent, formatPercent } from "../../utils/formatters";

// Same row order as the EMOTION BREAKDOWN section on CreatorProfilePage
const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

// Mirrors the .emotion-colours palette in index.css — one signature colour per emotion
const EMOTION_COLOURS = {
    excitement:  "#fcf8b1",
    serenity:    "#a6dffd",
    empowerment: "#feb7b7",
    playfulness: "#bcffae",
    warmth:      "#ffd3b6",
    joy:         "#fbeaa8",
    anger:       "#ffc2c2",
    sadness:     "#9daefa",
    intensity:   "#dfb5ff",
    edginess:    "#d7b0b0",
    inspiration: "#fdb3fd",
    seriousness: "#a9a9fd",
};

const INK = "#1F2330";
const PAPER = "#fdf6e7"; // matches --input-bg

// linear blend between two hex colours, t in [0, 1]
function mixHex(hexA, hexB, t) {
    const a = parseInt(hexA.slice(1), 16);
    const b = parseInt(hexB.slice(1), 16);
    const channel = (shift) => {
        const ca = (a >> shift) & 0xff;
        const cb = (b >> shift) & 0xff;
        return Math.round(ca + (cb - ca) * t);
    };
    return `rgb(${channel(16)}, ${channel(8)}, ${channel(0)})`;
}

// 0% → paper, 50% → the emotion's pastel, 100% → a deep inked version of it
function cellColour(emotionKey, value) {
    const t = clampPercent(value) / 100;
    const base = EMOTION_COLOURS[emotionKey] ?? PAPER;
    if (t <= 0.5) return mixHex(PAPER, base, t / 0.5);
    return mixHex(base, INK, ((t - 0.5) / 0.5) * 0.65);
}

// dark text on light cells, light text once the cell gets inked
function cellTextColour(value) {
    return clampPercent(value) > 72 ? "#fff" : INK;
}

function segmentLabel(segment, index) {
    if (segment.startSecond != null && segment.endSecond != null) {
        return `${segment.startSecond}s–${segment.endSecond}s`;
    }
    return `POST ${index + 1}`;
}

/**
 * Colour-coordinated heatmap of a creator's emotions.
 * Rows are the twelve vibe axes; columns are the creator's analysed content
 * segments in journey order, plus an OVERALL column from the aggregate profile.
 */
export default function EmotionHeatmap({ heatmap }) {
    if (!heatmap || heatmap.isEmpty()) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "#888" }}>
                No emotion analysis available for this creator yet.
            </p>
        );
    }

    const hasOverall = Object.keys(heatmap.overall).length > 0;
    const columns = [
        ...heatmap.segments.map((segment, index) => ({
            label: segmentLabel(segment, index),
            emotions: segment.emotions ?? {},
        })),
        ...(hasOverall ? [{ label: "OVERALL", emotions: heatmap.overall }] : []),
    ];

    const gridStyle = {
        display: "grid",
        gridTemplateColumns: `130px repeat(${columns.length}, minmax(48px, 1fr))`,
        gap: "4px",
        alignItems: "stretch",
    };

    return (
        <div>
            {/* arc summary pills */}
            {(heatmap.arcShape || heatmap.peakEmotion) && (
                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap", marginBottom: "1rem" }}>
                    {heatmap.arcShape && (
                        <span className="pill" style={{ fontWeight: "700" }}>ARC: {heatmap.arcShape}</span>
                    )}
                    {heatmap.peakEmotion && (
                        <span className="pill" style={{ backgroundColor: INK, color: "#fff", fontWeight: "700" }}>
                            PEAK: {heatmap.peakEmotion}
                        </span>
                    )}
                </div>
            )}

            <div style={{ overflowX: "auto" }}>
                <div style={gridStyle}>
                    {/* header row */}
                    <span />
                    {columns.map((column) => (
                        <span key={column.label} style={{
                            fontFamily: "var(--custom-badge)",
                            fontSize: "10px",
                            fontWeight: "700",
                            color: INK,
                            textAlign: "center",
                            alignSelf: "end",
                            paddingBottom: "0.25rem",
                        }}>
                            {column.label}
                        </span>
                    ))}

                    {/* one row per emotion */}
                    {EMOTION_KEYS.map((key) => (
                        [
                            <span key={`${key}-label`} style={{
                                fontFamily: "var(--custom-badge)",
                                fontSize: "11px",
                                color: INK,
                                textTransform: "uppercase",
                                textAlign: "right",
                                paddingRight: "0.5rem",
                                alignSelf: "center",
                            }}>
                                {key}
                            </span>,
                            ...columns.map((column) => {
                                const value = column.emotions[key] ?? 0;
                                return (
                                    <div
                                        key={`${key}-${column.label}`}
                                        title={`${key.toUpperCase()} · ${column.label}: ${formatPercent(value)}`}
                                        style={{
                                            backgroundColor: cellColour(key, value),
                                            border: `2px solid ${INK}`,
                                            borderRadius: "8px",
                                            minHeight: "32px",
                                            display: "flex",
                                            alignItems: "center",
                                            justifyContent: "center",
                                            fontFamily: "var(--custom-badge)",
                                            fontSize: "10px",
                                            fontWeight: "700",
                                            color: cellTextColour(value),
                                        }}
                                    >
                                        {Math.round(clampPercent(value))}
                                    </div>
                                );
                            }),
                        ]
                    ))}
                </div>
            </div>

            {/* intensity legend */}
            <div style={{ display: "flex", alignItems: "center", gap: "0.5rem", marginTop: "1rem" }}>
                <span style={{ fontFamily: "var(--custom-badge)", fontSize: "10px", color: INK }}>LOW</span>
                <div style={{ display: "flex", gap: "3px" }}>
                    {[0, 25, 50, 75, 100].map((step) => (
                        <div key={step} style={{
                            width: "26px",
                            height: "14px",
                            borderRadius: "4px",
                            border: `2px solid ${INK}`,
                            backgroundColor: cellColour("joy", step),
                        }} />
                    ))}
                </div>
                <span style={{ fontFamily: "var(--custom-badge)", fontSize: "10px", color: INK }}>HIGH</span>
            </div>
        </div>
    );
}
