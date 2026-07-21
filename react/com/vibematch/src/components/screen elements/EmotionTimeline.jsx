import { useState } from "react";
import { clampPercent, formatPercent } from "../../utils/formatters";
import { EMOTION_COLOURS, EMOTION_KEYS } from "./EmotionHeatmap";

// chart box - fixed viewBox, the svg scales itself to fit the card.
// extra room on the left and bottom for the axis titles
const W = 720;
const H = 260;
const PAD = { top: 12, right: 16, bottom: 44, left: 56 };
const INNER_W = W - PAD.left - PAD.right;
const INNER_H = H - PAD.top - PAD.bottom;

// how many emotions get drawn before the user starts toggling.
// all 12 at once is spaghetti, five tells the story
const DEFAULT_LINES = 5;

/**
 * Line-chart companion to the heatmap: same data, but drawn as one line per
 * emotion so you can literally watch the vibe move across a creator's content.
 * Click the legend pills to show/hide lines.
 */
export default function EmotionTimeline({ heatmap, window: postWindow }) {
    // which lines are showing - starts with the creator's top emotions overall
    const [visible, setVisible] = useState(() => {
        const overall = heatmap?.overall ?? {};
        const top = [...EMOTION_KEYS]
            .sort((a, b) => (overall[b] ?? 0) - (overall[a] ?? 0))
            .slice(0, DEFAULT_LINES);
        return new Set(top);
    });

    if (!heatmap || heatmap.isEmpty()) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                No emotion analysis available for this creator yet.
            </p>
        );
    }

    // only draw the slice the pager is pointing at (all of them if no window given).
    // reversed on purpose: newest post sits on the LEFT, history trails off right.
    // the [...spread] matters - .reverse() flips in place and we don't own that array
    const allSegments = heatmap.segments ?? [];
    const windowStart = postWindow?.start ?? 0;
    const segments = [...(postWindow ? allSegments.slice(postWindow.start, postWindow.end) : allSegments)].reverse();
    if (segments.length < 2) {
        // can't draw a journey through a single point
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                Need at least two analysed segments to draw a timeline.
            </p>
        );
    }

    function toggle(key) {
        setVisible(prev => {
            const next = new Set(prev);
            next.has(key) ? next.delete(key) : next.add(key);
            return next;
        });
    }

    // with a full 20-post window, labeling every single tick turns into an
    // unreadable smear - only label every kth one. dots still keep their
    // hover tooltips either way, so no data is actually lost
    const labelStep = Math.ceil(segments.length / 8);

    // x position of each segment, spread evenly across the chart
    const x = (i) => PAD.left + (i * INNER_W) / (segments.length - 1);
    // y position for a 0-100 score (0 sits at the bottom, like it should)
    const y = (v) => PAD.top + INNER_H * (1 - clampPercent(v) / 100);
    // the x axis speaks in posts, not seconds - numbering is global, so paging
    // back through history still says POST 81, not POST 1 all over again.
    // leftmost display slot = the newest post in the window, hence the countdown
    const postLabel = (i) => `POST ${windowStart + segments.length - i}`;

    const axisText = {
        fontFamily: "var(--custom-badge)",
        fontSize: "9px",
        fill: "var(--text)",
    };

    return (
        <div>
            <div style={{ overflowX: "auto" }}>
                <svg viewBox={`0 0 ${W} ${H}`} style={{ width: "100%", minWidth: "480px", display: "block" }}>

                    {/* horizontal gridlines with their 0-100 labels */}
                    {[0, 25, 50, 75, 100].map(tick => (
                        <g key={tick}>
                            <line
                                x1={PAD.left} x2={W - PAD.right}
                                y1={y(tick)} y2={y(tick)}
                                stroke="var(--surface-container-high)" strokeWidth="1"
                            />
                            <text x={PAD.left - 8} y={y(tick) + 3} textAnchor="end" style={axisText}>
                                {tick}
                            </text>
                        </g>
                    ))}

                    {/* one label per post along the bottom - thinned out to every
                        labelStep-th tick so they don't pile up on top of each other */}
                    {segments.map((segment, i) => (
                        i % labelStep === 0 && (
                            <text key={i} x={x(i)} y={H - 26} textAnchor="middle" style={{ ...axisText, fontWeight: 700 }}>
                                {postLabel(i)}
                            </text>
                        )
                    ))}

                    {/* axis titles so nobody has to guess what they're looking at */}
                    <text x={PAD.left + INNER_W / 2} y={H - 8} textAnchor="middle" style={{ ...axisText, letterSpacing: "0.08em" }}>
                        POSTS (NEWEST → OLDEST)
                    </text>
                    <text
                        transform="rotate(-90)"
                        x={-(PAD.top + INNER_H / 2)}
                        y={14}
                        textAnchor="middle"
                        style={{ ...axisText, letterSpacing: "0.08em" }}
                    >
                        EMOTION SCORE (%)
                    </text>

                    {/* the lines themselves - one per visible emotion */}
                    {EMOTION_KEYS.filter(k => visible.has(k)).map(key => {
                        const points = segments
                            .map((s, i) => `${x(i)},${y(s.emotions?.[key] ?? 0)}`)
                            .join(" ");
                        return (
                            <g key={key}>
                                <polyline
                                    points={points}
                                    fill="none"
                                    stroke={EMOTION_COLOURS[key]}
                                    strokeWidth="2.5"
                                    strokeLinejoin="round"
                                    strokeLinecap="round"
                                />
                                {/* a dot per segment, with a hover tooltip */}
                                {segments.map((s, i) => (
                                    <circle key={i} cx={x(i)} cy={y(s.emotions?.[key] ?? 0)} r="3.5" fill={EMOTION_COLOURS[key]}>
                                        <title>{`${key.toUpperCase()} · ${postLabel(i)}: ${formatPercent(s.emotions?.[key] ?? 0)}`}</title>
                                    </circle>
                                ))}
                            </g>
                        );
                    })}
                </svg>
            </div>

            {/* the legend doubles as the on/off switches */}
            <div className="timeline-legend">
                {EMOTION_KEYS.map(key => (
                    <button
                        key={key}
                        type="button"
                        className={visible.has(key) ? "pill-active" : "pill"}
                        style={visible.has(key)
                            ? { backgroundColor: EMOTION_COLOURS[key], borderColor: EMOTION_COLOURS[key], color: "#0b1c30" }
                            : {}}
                        onClick={() => toggle(key)}
                    >
                        {key}
                    </button>
                ))}
            </div>
        </div>
    );
}
