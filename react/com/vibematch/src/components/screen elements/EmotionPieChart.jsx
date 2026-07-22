import { useState } from "react";
import { EMOTION_COLOURS, EMOTION_KEYS } from "./emotionHeatmapConfig";
import { formatPercent } from "../../utils/formatters";

// chart geometry - one set of numbers, everything else derives from these
const SIZE = 320;
const CX = SIZE / 2;
const CY = SIZE / 2;
const R = 130;

// heads up: these slider values are NOT percentages of each other, they're
// independent 0-100 dials (a campaign can have excitement 75 AND inspiration 100
// at the same time). so the slice ANGLE has to be normalised to "share of the
// total dial-turning", but the number we show on hover is the real dial value.
// those two numbers are different on purpose - see the caption under the chart
function buildSlices(emotions) {
    const withValues = EMOTION_KEYS
        .map((key) => [key, emotions[key] ?? 0])
        .filter(([, value]) => value > 0);

    const total = withValues.reduce((sum, [, value]) => sum + value, 0);
    if (total === 0) return [];

    let angleSoFar = -90; // start the first slice at 12 o'clock, not 3 o'clock
    return withValues.map(([key, value]) => {
        const sweep = (value / total) * 360;
        const startAngle = angleSoFar;
        angleSoFar += sweep;
        return { key, value, startAngle, sweep };
    });
}

// point on the pie's circle at a given angle (degrees) and radius
function pointOnCircle(angleDeg, radius) {
    const rad = (angleDeg * Math.PI) / 180;
    return [CX + radius * Math.cos(rad), CY + radius * Math.sin(rad)];
}

// the "M ... A ... Z" path for one wedge of the pie
function slicePath(startAngle, sweep) {
    const endAngle = startAngle + sweep;
    const [x1, y1] = pointOnCircle(startAngle, R);
    const [x2, y2] = pointOnCircle(endAngle, R);
    const largeArc = sweep > 180 ? 1 : 0;
    return `M ${CX} ${CY} L ${x1} ${y1} A ${R} ${R} 0 ${largeArc} 1 ${x2} ${y2} Z`;
}

/**
 * Interactive pie chart for a campaign's vibe mix. Each slice is coloured with
 * that emotion's signature colour (same palette as the sliders/heatmap), shows
 * its name when there's room, and grows + reveals its value on hover.
 */
export default function EmotionPieChart({ emotions }) {
    const [hovered, setHovered] = useState(null);
    const slices = buildSlices(emotions ?? {});

    if (slices.length === 0) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                No vibe set for this campaign yet.
            </p>
        );
    }

    const hoveredSlice = slices.find((s) => s.key === hovered);

    return (
        <div>
            <svg
                viewBox={`0 0 ${SIZE} ${SIZE}`}
                style={{ width: "100%", maxWidth: "360px", display: "block", margin: "0 auto" }}
            >
                {slices.map((slice) => {
                    const isHovered = hovered === slice.key;
                    // label sits partway out from the centre, at the slice's midpoint angle
                    const midAngle = slice.startAngle + slice.sweep / 2;
                    const [labelX, labelY] = pointOnCircle(midAngle, R * 0.62);
                    // skinny slices can't fit a label - they still get a hover + the readout below
                    const hasRoomForLabel = slice.sweep >= 18;

                    return (
                        <g
                            key={slice.key}
                            onMouseEnter={() => setHovered(slice.key)}
                            onMouseLeave={() => setHovered(null)}
                            style={{
                                cursor: "pointer",
                                transform: isHovered ? "scale(1.06)" : "scale(1)",
                                transformOrigin: `${CX}px ${CY}px`,
                                transformBox: "view-box", // without this the scale origin goes haywire
                                transition: "transform 0.15s ease, opacity 0.15s ease",
                                opacity: hovered && !isHovered ? 0.85 : 1,
                            }}
                        >
                            <path d={slicePath(slice.startAngle, slice.sweep)} fill={EMOTION_COLOURS[slice.key]}>
                                <title>{`${slice.key.toUpperCase()}: ${formatPercent(slice.value)}`}</title>
                            </path>
                            {hasRoomForLabel && (
                                <text
                                    x={labelX}
                                    y={labelY}
                                    textAnchor="middle"
                                    style={{ fontFamily: "var(--custom-badge)", fontSize: "9px", fill: "#0b1c30", pointerEvents: "none" }}
                                >
                                    <tspan x={labelX} dy={isHovered ? "-0.3em" : 0}>{slice.key.toUpperCase()}</tspan>
                                    {isHovered && (
                                        <tspan x={labelX} dy="1.1em" style={{ fontWeight: 700 }}>
                                            {formatPercent(slice.value)}
                                        </tspan>
                                    )}
                                </text>
                            )}
                        </g>
                    );
                })}
            </svg>

            {/* readout line - this is what makes the tiny slivers (like a 7deg anger slice)
                actually readable, since there's no room to print anything on them directly */}
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: hoveredSlice ? "var(--text-h)" : "var(--text)", textAlign: "center", marginTop: "0.75rem" }}>
                {hoveredSlice
                    ? `${hoveredSlice.key.toUpperCase()} · ${formatPercent(hoveredSlice.value)}`
                    : "slice size = share of the campaign's total vibe mix"}
            </p>
        </div>
    );
}
