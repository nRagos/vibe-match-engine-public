import { clampPercent, formatPercent } from "../../utils/formatters";

// Same row order as the EMOTION BREAKDOWN section on CreatorProfilePage.
// exported so EmotionTimeline can borrow them instead of keeping its own copy
export const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

// Mirrors the .emotion-colours palette in index.css — one signature colour per emotion.
// if you tweak a colour, change it in BOTH places or the sliders and the heatmap will disagree
export const EMOTION_COLOURS = {
    excitement:  "#f97316",
    serenity:    "#38bdf8",
    empowerment: "#ef4444",
    playfulness: "#4ade80",
    warmth:      "#fb923c",
    joy:         "#fde047",
    anger:       "#dc2626",
    sadness:     "#6366f1",
    intensity:   "#a855f7",
    edginess:    "#f43f5e",
    inspiration: "#ec4899",
    seriousness: "#3b82f6",
};

const INK = "#0b1c30";     // matches --text-h
const PAPER = "#ffffff";   // cells now sit on plain white, like everything else
const NEUTRAL = "#c6c6cd"; // hueless midpoint for the colorbar, doubles as the border colour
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

// one column = one post, matching the timeline chart. this used to show the
// second ranges from the data but nobody thinks in "15s-30s", they think in posts
function segmentLabel(index) {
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
export default function EmotionHeatmap({ heatmap, window: postWindow }) {
    if (!heatmap || heatmap.isEmpty()) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                No emotion analysis available for this creator yet.
            </p>
        );
    }

    // only the slice the pager is pointing at (all segments if no window given).
    // numbering stays global so POST 81 is POST 81 on every page.
    // reversed so the newest post is the FIRST column - history reads left to right
    // into the past. the [...spread] copy keeps the DTO's array un-mutated.
    // note: OVERALL is always the whole-history aggregate, not just this window
    const windowStart = postWindow?.start ?? 0;
    const segments = [...(postWindow ? heatmap.segments.slice(postWindow.start, postWindow.end) : heatmap.segments)].reverse();

    const hasOverall = Object.keys(heatmap.overall).length > 0;
    const columns = [
        ...segments.map((segment, index) => ({
            label: segmentLabel(windowStart + segments.length - 1 - index),
            emotions: segment.emotions ?? {},
            isOverall: false,
        })),
        ...(hasOverall ? [{ label: "OVERALL", emotions: heatmap.overall, isOverall: true }] : []),
    ];

    const matrixHeight = EMOTION_KEYS.length * CELL_H;
    const columnTemplate = `repeat(${columns.length}, minmax(52px, 1fr))`;

    return (
        <div>
            {/* arc summary pill - PEAK pill got benched, ARC tells enough of the story on its own */}
            {heatmap.arcShape && (
                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap", marginBottom: "1rem" }}>
                    <span className="pill" style={{ fontWeight: "700" }}>ARC: {heatmap.arcShape}</span>
                </div>
            )}

            <div style={{ overflowX: "auto" }}>
                <div style={{ display: "flex", gap: "0.75rem", minWidth: "fit-content" }}>

                    {/* y axis — emotion labels, one per matrix row (offset by the matrix border).
                        sticky + an opaque bg so it pins in place while the matrix scrolls
                        past underneath it - otherwise you lose track of which row is which */}
                    <div style={{
                        display: "grid",
                        gridTemplateRows: `repeat(${EMOTION_KEYS.length}, ${CELL_H}px)`,
                        marginTop: "1px",
                        flexShrink: 0,
                        position: "sticky",
                        left: 0,
                        backgroundColor: "var(--container-bg)",
                        zIndex: 1,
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
                            border: `1px solid ${NEUTRAL}`,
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
                                                boxShadow: `inset 0 0 0 0.5px rgba(11, 28, 48, 0.12)`,
                                                // set the aggregate column apart from the timeline
                                                borderLeft: column.isOverall && columns.length > 1
                                                    ? `2px solid ${INK}`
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
                        <p style={{ ...axisLabelStyle, fontSize: "10px", color: "var(--text)", textAlign: "center", marginTop: "0.35rem" }}>
                            analysed content, newest → oldest
                        </p>
                    </div>

                    {/* colorbar — value maps to darkness in every row */}
                    <div style={{ display: "flex", gap: "0.4rem", height: `${matrixHeight + 6}px`, flexShrink: 0 }}>
                        <div style={{
                            width: "20px",
                            border: `1px solid ${NEUTRAL}`,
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
