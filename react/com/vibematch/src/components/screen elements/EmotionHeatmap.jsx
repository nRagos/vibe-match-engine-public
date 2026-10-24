import { useMemo } from "react";
import { clampPercent, formatPercent } from "../../utils/formatters";
import { useTheme } from "../../utils/theme";

// Same row order as the EMOTION BREAKDOWN section on CreatorProfilePage.
// exported so EmotionTimeline can borrow them instead of keeping its own copy
const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

// Mirrors the .emotion-colours palette in index.css — one signature colour per emotion.
// if you tweak a colour, change it in BOTH places or the sliders and the heatmap will disagree
const EMOTION_COLOURS = {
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

// 0% → paper, 50% → the base colour, 100% → a deep inked version of it. paper/ink
// are the theme's own ramp ends (see useTheme below) so this can't stay stuck on white
function blendScale(baseHex, value, paper, ink) {
    const t = clampPercent(value) / 100;
    if (t <= 0.5) return mixHex(paper, baseHex, t / 0.5);
    return mixHex(baseHex, ink, ((t - 0.5) / 0.5) * 0.65);
}

function cellColour(emotionKey, value, paper, ink) {
    return blendScale(EMOTION_COLOURS[emotionKey] ?? paper, value, paper, ink);
}

// contrast against the actual rendered cell colour, not a fixed light/dark guess -
// paper and ink swap places between light and dark themes, so a fixed guess would
// pick the wrong label colour half the time
function relativeLuminance(rgbString) {
    const [r, g, b] = rgbString.match(/\d+/g).map(Number).map((c) => {
        const s = c / 255;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    });
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function cellTextColour(bgColour) {
    return relativeLuminance(bgColour) > 0.4 ? "var(--ink-on-accent)" : "#fff";
}

// one column = one post, matching the timeline chart. this used to show the
// second ranges from the data but nobody thinks in "15s-30s", they think in posts
function segmentLabel(index) {
    return `POST ${index + 1}`;
}

// vertical colorbar gradient: same blend as the cells, on the neutral hue
function colorbarGradient(paper, ink) {
    const stops = [];
    for (let v = 0; v <= 100; v += 10) {
        stops.push(`${blendScale(NEUTRAL, v, paper, ink)} ${v}%`);
    }
    return `linear-gradient(to top, ${stops.join(", ")})`;
}

function axisLabelStyle(ink) {
    return {
        fontFamily: "var(--custom-badge)",
        fontSize: "11px",
        color: ink,
        textTransform: "uppercase",
    };
}


export default function EmotionHeatmap({ heatmap, window: postWindow }) {
    // theme's own ramp ends - re-read whenever applyTheme fires, so switching
    // themes doesn't leave the matrix stuck on whatever it first rendered with
    const theme = useTheme();
    const { paper, ink } = useMemo(() => {
        const css = getComputedStyle(document.documentElement);
        return {
            paper: css.getPropertyValue("--heatmap-paper").trim() || "#ffffff",
            ink: css.getPropertyValue("--heatmap-ink").trim() || "#0b1c30",
        };
    }, [theme]);

    if (!heatmap || heatmap.isEmpty()) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                No emotion analysis available for this creator yet.
            </p>
        );
    }


    const windowStart = postWindow?.start ?? 0;
    const segments = postWindow ? heatmap.segments.slice(postWindow.start, postWindow.end) : heatmap.segments;

    const hasOverall = Object.keys(heatmap.overall).length > 0;
    const columns = [
        ...segments.map((segment, index) => ({
            label: segmentLabel(windowStart + index),
            emotions: segment.emotions ?? {},
            isOverall: false,
        })),
        ...(hasOverall ? [{ label: "OVERALL", emotions: heatmap.overall, isOverall: true }] : []),
    ];

    const matrixHeight = EMOTION_KEYS.length * CELL_H;
    const columnTemplate = `repeat(${columns.length}, minmax(52px, 1fr))`;

    return (
        <div>
            {/* arc summary pill  */}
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
                                ...axisLabelStyle(ink),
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
                            backgroundColor: paper,
                        }}>
                            {EMOTION_KEYS.map((key) => (
                                columns.map((column) => {
                                    const value = column.emotions[key] ?? 0;
                                    const bg = cellColour(key, value, paper, ink);
                                    return (
                                        <div
                                            key={`${key}-${column.label}`}
                                            title={`${key.toUpperCase()} · ${column.label}: ${formatPercent(value)}`}
                                            style={{
                                                backgroundColor: bg,
                                                // hairline cell seams, like a plotted matrix
                                                boxShadow: `inset 0 0 0 0.5px rgba(11, 28, 48, 0.12)`,
                                                // set the aggregate column apart from the timeline
                                                borderLeft: column.isOverall && columns.length > 1
                                                    ? `2px solid ${ink}`
                                                    : "none",
                                                display: "flex",
                                                alignItems: "center",
                                                justifyContent: "center",
                                                fontFamily: "var(--custom-badge)",
                                                fontSize: "11px",
                                                fontWeight: "700",
                                                color: cellTextColour(bg),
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
                                    ...axisLabelStyle(ink),
                                    fontSize: "10px",
                                    fontWeight: "700",
                                    textAlign: "center",
                                }}>
                                    {column.label}
                                </span>
                            ))}
                        </div>
                        <p style={{ ...axisLabelStyle(ink), fontSize: "10px", color: "var(--text)", textAlign: "center", marginTop: "0.35rem" }}>
                            analysed content, oldest → newest
                        </p>
                    </div>

                    {/* colorbar — value maps to darkness in every row */}
                    <div style={{ display: "flex", gap: "0.4rem", height: `${matrixHeight + 6}px`, flexShrink: 0 }}>
                        <div style={{
                            width: "20px",
                            border: `1px solid ${NEUTRAL}`,
                            background: colorbarGradient(paper, ink),
                        }} />
                        <div style={{
                            display: "flex",
                            flexDirection: "column",
                            justifyContent: "space-between",
                            padding: "1px 0",
                        }}>
                            {[100, 75, 50, 25, 0].map((tick) => (
                                <span key={tick} style={{ ...axisLabelStyle(ink), fontSize: "9px" }}>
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
