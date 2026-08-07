import { useState } from "react";
import { EMOTION_COLOURS, EMOTION_KEYS } from "./emotionHeatmapConfig";

// chart geometry - one set of numbers, everything else derives from these
const SIZE = 320;
const CX = SIZE / 2;
const CY = SIZE / 2;
const R = 130;

// heads up: these are independent 0-100 dials, not percentages - so the ANGLE gets
// normalised to "share of total dial-turning" while hover shows the real dial value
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

// the campaign's vibe mix as a pie - slices wear the shared palette and grow on hover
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
                                <title>{slice.key.toUpperCase()}</title>
                            </path>
                            {hasRoomForLabel && (
                                <text
                                    x={labelX}
                                    y={labelY}
                                    textAnchor="middle"
                                    style={{ fontFamily: "var(--custom-badge)", fontSize: "9px", fill: "#0b1c30", pointerEvents: "none" }}
                                >
                                    <tspan x={labelX}>{slice.key.toUpperCase()}</tspan>
                                </text>
                            )}
                        </g>
                    );
                })}
            </svg>

            {/* names the slivers too thin to label. no numbers - printing dials as % confused people */}
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: hoveredSlice ? "var(--text-h)" : "var(--text)", textAlign: "center", marginTop: "0.75rem" }}>
                {hoveredSlice
                    ? hoveredSlice.key.toUpperCase()
                    : "slice size = share of the campaign's total vibe mix"}
            </p>
        </div>
    );
}
