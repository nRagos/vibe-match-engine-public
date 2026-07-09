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
const PAPER = "#fdf6e7";   // matches --input-bg
const NEUTRAL = "#cfc9be"; // hueless midpoint for the colorbar — value maps to darkness in every row
const CELL_H = 34;         // px, shared by cells, row labels and the colorbar so everything lines up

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

// 0% → paper, 50% → the base colour, 100% → a deep inked version of it
function blendScale(baseHex, value) {
    const t = clampPercent(value) / 100;
    if (t <= 0.5) return mixHex(PAPER, baseHex, t / 0.5);
    return mixHex(baseHex, INK, ((t - 0.5) / 0.5) * 0.65);
}

function cellColour(emotionKey, value) {
    return blendScale(EMOTION_COLOURS[emotionKey] ?? PAPER, value);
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

// vertical colorbar gradient: same blend as the cells, on the neutral hue
function colorbarGradient() {
    const stops = [];
    for (let v = 0; v <= 100; v += 10) {
        stops.push(`${blendScale(NEUTRAL, v)} ${v}%`);
    }
    return `linear-gradient(to top, ${stops.join(", ")})`;
}

const axisLabelStyle = {
    fontFamily: "var(--custom-badge)",
    fontSize: "11px",
    color: INK,
    textTransform: "uppercase",
};

/**
 * Colour-coordinated heatmap matrix of a creator's emotions.
 * Rows are the twelve vibe axes; columns are the creator's analysed content
 * segments in journey order, plus an OVERALL column from the aggregate profile.
 * Cell colour encodes the score: paper (0) → the emotion's colour (50) → ink (100).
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
            isOverall: false,
        })),
        ...(hasOverall ? [{ label: "OVERALL", emotions: heatmap.overall, isOverall: true }] : []),
    ];

    const matrixHeight = EMOTION_KEYS.length * CELL_H;
    const columnTemplate = `repeat(${columns.length}, minmax(52px, 1fr))`;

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
                <div style={{ display: "flex", gap: "0.75rem", minWidth: "fit-content" }}>

                    {/* y axis — emotion labels, one per matrix row (offset by the matrix border) */}
                    <div style={{
                        display: "grid",
                        gridTemplateRows: `repeat(${EMOTION_KEYS.length}, ${CELL_H}px)`,
                        marginTop: "3px",
                        flexShrink: 0,
                    }}>
                        {EMOTION_KEYS.map((key) => (
                            <span key={key} style={{
                                ...axisLabelStyle,
                                textAlign: "right",
                                paddingRight: "0.6rem",
                                alignSelf: "center",
                            }}>
                                {key}
                            </span>
                        ))}
                    </div>

                    {/* matrix + x axis labels */}
                    <div style={{ flex: 1, minWidth: 0 }}>
                        <div style={{
                            display: "grid",
                            gridTemplateColumns: columnTemplate,
                            gridAutoRows: `${CELL_H}px`,
                            border: `3px solid ${INK}`,
                            backgroundColor: PAPER,
                        }}>
                            {EMOTION_KEYS.map((key) => (
                                columns.map((column) => {
                                    const value = column.emotions[key] ?? 0;
                                    return (
                                        <div
                                            key={`${key}-${column.label}`}
                                            title={`${key.toUpperCase()} · ${column.label}: ${formatPercent(value)}`}
                                            style={{
                                                backgroundColor: cellColour(key, value),
                                                // hairline cell seams, like a plotted matrix
                                                boxShadow: `inset 0 0 0 0.5px rgba(31, 35, 48, 0.18)`,
                                                // set the aggregate column apart from the timeline
                                                borderLeft: column.isOverall && columns.length > 1
                                                    ? `3px solid ${INK}`
                                                    : "none",
                                                display: "flex",
                                                alignItems: "center",
                                                justifyContent: "center",
                                                fontFamily: "var(--custom-badge)",
                                                fontSize: "11px",
                                                fontWeight: "700",
                                                color: cellTextColour(value),
                                            }}
                                        >
                                            {Math.round(clampPercent(value))}
                                        </div>
                                    );
                                })
                            ))}
                        </div>

                        {/* x axis — one label per column */}
                        <div style={{
                            display: "grid",
                            gridTemplateColumns: columnTemplate,
                            marginTop: "0.35rem",
                        }}>
                            {columns.map((column) => (
                                <span key={column.label} style={{
                                    ...axisLabelStyle,
                                    fontSize: "10px",
                                    fontWeight: "700",
                                    textAlign: "center",
                                }}>
                                    {column.label}
                                </span>
                            ))}
                        </div>
                        <p style={{ ...axisLabelStyle, fontSize: "10px", color: "#888", textAlign: "center", marginTop: "0.35rem" }}>
                            analysed content, oldest → newest
                        </p>
                    </div>

                    {/* colorbar — value maps to darkness in every row */}
                    <div style={{ display: "flex", gap: "0.4rem", height: `${matrixHeight + 6}px`, flexShrink: 0 }}>
                        <div style={{
                            width: "20px",
                            border: `3px solid ${INK}`,
                            background: colorbarGradient(),
                        }} />
                        <div style={{
                            display: "flex",
                            flexDirection: "column",
                            justifyContent: "space-between",
                            padding: "1px 0",
                        }}>
                            {[100, 75, 50, 25, 0].map((tick) => (
                                <span key={tick} style={{ ...axisLabelStyle, fontSize: "9px" }}>
                                    {tick}
                                </span>
                            ))}
                        </div>
                    </div>

                </div>
            </div>
        </div>
    );
}
