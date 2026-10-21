import { useMemo } from "react";
import { clampPercent, formatPercent } from "../../utils/formatters";
import { useTheme } from "../../utils/theme";
// borrowed from the shared config so the rows can't drift from every other chart
import { EMOTION_KEYS } from "./emotionHeatmapConfig";

const BORDER = "#c6c6cd"; // matrix + legend outline
const CELL_H = 34;        // px, shared by cells and row labels so everything lines up
const LEGEND_TICKS = [0, 25, 50, 75, 100];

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

// one ramp for every row: 0 = gray, 100 = red. the old version gave each emotion
// its own colour, which meant a 60 in yellow and a 60 in purple looked nothing alike
// and you couldn't compare rows at a glance. now darker/redder = stronger, full stop
function cellColour(value, cold, hot) {
    return mixHex(cold, hot, clampPercent(value) / 100);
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

// legend gradient: literally the same function as the cells, so it can't lie
function legendGradient(cold, hot) {
    const stops = LEGEND_TICKS.map((v) => `${cellColour(v, cold, hot)} ${v}%`);
    return `linear-gradient(to right, ${stops.join(", ")})`;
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
    const { cold, hot, ink } = useMemo(() => {
        const css = getComputedStyle(document.documentElement);
        return {
            cold: css.getPropertyValue("--heatmap-cold").trim() || "#eceef1",
            hot: css.getPropertyValue("--heatmap-hot").trim() || "#b91c1c",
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
                            border: `1px solid ${BORDER}`,
                            backgroundColor: cold,
                        }}>
                            {EMOTION_KEYS.map((key) => (
                                columns.map((column) => {
                                    const value = column.emotions[key] ?? 0;
                                    const bg = cellColour(value, cold, hot);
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

                </div>
            </div>

            {/* legend — sits outside the scroller so it never scrolls away with the matrix */}
            <div style={{ marginTop: "1rem", maxWidth: "360px" }}>
                <p style={{ ...axisLabelStyle(ink), fontSize: "10px", fontWeight: "700", marginBottom: "0.35rem" }}>
                    how strongly it showed up
                </p>
                <div
                    role="img"
                    aria-label="colour scale from gray at 0 to red at 100"
                    style={{ height: "12px", border: `1px solid ${BORDER}`, background: legendGradient(cold, hot) }}
                />
                <div style={{ display: "flex", justifyContent: "space-between", marginTop: "0.25rem" }}>
                    {LEGEND_TICKS.map((tick) => (
                        <span key={tick} style={{ ...axisLabelStyle(ink), fontSize: "9px" }}>{tick}</span>
                    ))}
                </div>
                <div style={{ display: "flex", justifyContent: "space-between", marginTop: "0.1rem" }}>
                    <span style={{ ...axisLabelStyle(ink), fontSize: "9px", color: "var(--text)" }}>barely there</span>
                    <span style={{ ...axisLabelStyle(ink), fontSize: "9px", color: "var(--text)" }}>ran the show</span>
                </div>
            </div>
        </div>
    );
}
