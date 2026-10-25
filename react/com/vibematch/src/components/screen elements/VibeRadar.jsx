import { EMOTION_KEYS } from "./emotionHeatmapConfig";

// same t/c colours the score explainer uses - keep them matching or the modal lies.
// themed via CSS vars now (see --target-ink/--measured-ink in index.css) so the
// colourblind themes can swap in their own verified-safe pair instead
const TARGET_COLOUR = "var(--target-ink)";
const CREATOR_COLOUR = "var(--measured-ink)";

// point on a circle at some angle + radius, same helper the pie chart uses
function pointOnCircle(cx, cy, angleDeg, radius) {
    const rad = (angleDeg * Math.PI) / 180;
    return [cx + radius * Math.cos(rad), cy + radius * Math.sin(rad)];
}

// one axis per emotion, evenly spaced, first one at 12 o'clock
function axisAngle(i, count) {
    return -90 + (i * 360) / count;
}

// always walks ALL 8 keys - different vertices would make the overlap nonsense
function polygonPoints(emotions, cx, cy, r) {
    return EMOTION_KEYS
        .map((key, i) => {
            const value = Math.max(0, Math.min(100, emotions?.[key] ?? 0));
            const [x, y] = pointOnCircle(cx, cy, axisAngle(i, EMOTION_KEYS.length), r * (value / 100));
            return `${x.toFixed(1)},${y.toFixed(1)}`;
        })
        .join(" ");
}

// target vs measured on one radar. the overlap is the point - it's what makes "97%" visible
export default function VibeRadar({ campaignEmotions, creatorEmotions, size = 320, showLabels = true }) {
    // labels need room outside the rings, so the shape shrinks when they're on
    const padding = showLabels ? 54 : 6;
    const cx = size / 2;
    const cy = size / 2;
    const r = size / 2 - padding;

    const rings = [0.25, 0.5, 0.75, 1];
    const hasTarget = Boolean(campaignEmotions);

    return (
        <div style={{ maxWidth: "100%" }}>
            <svg
                viewBox={`0 0 ${size} ${size}`}
                style={{ width: "100%", maxWidth: `${size}px`, display: "block", margin: "0 auto", overflow: "visible" }}
                role="img"
                aria-label="Campaign target vibe compared against this creator's measured vibe"
            >
                {/* faint rings at 25/50/75/100 so values are readable */}
                {rings.map(ring => (
                    <circle
                        key={ring}
                        cx={cx}
                        cy={cy}
                        r={r * ring}
                        fill="none"
                        stroke="var(--border)"
                        strokeWidth="0.5"
                        opacity="0.6"
                    />
                ))}

                {/* one spoke per emotion */}
                {EMOTION_KEYS.map((key, i) => {
                    const [x, y] = pointOnCircle(cx, cy, axisAngle(i, EMOTION_KEYS.length), r);
                    return <line key={key} x1={cx} y1={cy} x2={x} y2={y} stroke="var(--border)" strokeWidth="0.5" opacity="0.6" />;
                })}

                {/* creator underneath, campaign on top - target is the thing you're judging against */}
                <polygon
                    points={polygonPoints(creatorEmotions, cx, cy, r)}
                    fill={CREATOR_COLOUR}
                    fillOpacity="0.25"
                    stroke={CREATOR_COLOUR}
                    strokeWidth="2"
                    strokeLinejoin="round"
                />
                {hasTarget && (
                    <polygon
                        points={polygonPoints(campaignEmotions, cx, cy, r)}
                        fill={TARGET_COLOUR}
                        fillOpacity="0.2"
                        stroke={TARGET_COLOUR}
                        strokeWidth="2"
                        strokeLinejoin="round"
                    />
                )}

                {showLabels && EMOTION_KEYS.map((key, i) => {
                    const [x, y] = pointOnCircle(cx, cy, axisAngle(i, EMOTION_KEYS.length), r + 16);
                    // nudge the anchor so left-side labels don't run over the chart
                    const anchor = Math.abs(x - cx) < 4 ? "middle" : (x > cx ? "start" : "end");
                    return (
                        <text
                            key={key}
                            x={x}
                            y={y}
                            textAnchor={anchor}
                            dominantBaseline="middle"
                            style={{ fontFamily: "var(--custom-badge)", fontSize: "9px", fill: "var(--text)" }}
                        >
                            {key.toUpperCase()}
                        </text>
                    );
                })}
            </svg>

            {showLabels && (
                <div style={{ display: "flex", justifyContent: "center", gap: "1.25rem", marginTop: "0.75rem", flexWrap: "wrap" }}>
                    {hasTarget && <LegendDot colour={TARGET_COLOUR} label="Campaign target" />}
                    <LegendDot colour={CREATOR_COLOUR} label="Creator measured" />
                </div>
            )}
        </div>
    );
}

function LegendDot({ colour, label }) {
    return (
        <span style={{ display: "inline-flex", alignItems: "center", gap: "0.4rem", fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)" }}>
            <span style={{ width: 10, height: 10, borderRadius: 2, backgroundColor: colour, display: "inline-block" }} />
            {label}
        </span>
    );
}
