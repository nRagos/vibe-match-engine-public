import { useLayoutEffect, useRef, useState } from "react";
import { EMOTION_COLOURS } from "./emotionHeatmapConfig";
import { WHEEL_ORDER } from "../../utils/emotionPairs";

// degrees either side of an axis - leaves gaps between petals instead of a solid pie
const WEDGE_HALF_ANGLE = 18;
// invisible hit target. 15 = half the 45deg axis gap, so all eight tile edge-to-edge
const HIT_HALF_ANGLE = 22.5;

function pointOnCircle(cx, cy, angleDeg, radius) {
    const rad = (angleDeg * Math.PI) / 180;
    return [cx + radius * Math.cos(rad), cy + radius * Math.sin(rad)];
}

function axisAngle(i, count) {
    return -90 + (i * 360) / count;
}

// one petal - fixed angular width, radius is where the value carries it
function wedgePath(cx, cy, centerAngle, radius, halfAngle = WEDGE_HALF_ANGLE) {
    if (radius <= 0.5) return ""; // basically zero, nothing to draw
    const startAngle = centerAngle - halfAngle;
    const endAngle = centerAngle + halfAngle;
    const [x1, y1] = pointOnCircle(cx, cy, startAngle, radius);
    const [x2, y2] = pointOnCircle(cx, cy, endAngle, radius);
    return `M ${cx} ${cy} L ${x1} ${y1} A ${radius} ${radius} 0 0 1 ${x2} ${y2} Z`;
}

function labelFor(key) {
    return key.charAt(0).toUpperCase() + key.slice(1);
}

// the eight vibe axes as petals, opposing pairs across the ring. readOnly kills the interaction.
// clamp-agnostic on purpose - it reports the raw dragged value, emotionPairs.js owns the independent-strength rule
export default function PlutchikWheel({ values, onChange, size = 380, readOnly = false }) {
    const svgRef = useRef(null);
    const [draggingKey, setDraggingKey] = useState(null);
    const [focusedKey, setFocusedKey] = useState(null);
    // setDraggingKey batches, so pointermove would read the OLD value. this ref updates immediately
    const draggingKeyRef = useRef(null);

    // same race for keyboard - holding pageup fires several keydowns before react re-renders,
    // so this tracks our pending edits and each press sees what the previous one just did
    const valuesRef = useRef(values);
    // ref writes belong in an effect, not render. still runs before paint so nobody notices
    useLayoutEffect(() => {
        valuesRef.current = values;
    }, [values]);

    const padding = 54; // room for the labels outside the rings
    const cx = size / 2;
    const cy = size / 2;
    const r = size / 2 - padding;
    // handles need SOME radius at value 0 or all eight stack on the centre point
    const minHandleRadius = Math.max(8, r * 0.05);

    const rings = [0.25, 0.5, 0.75, 1];

    // client coords -> the svg's own 0..size space, so dragging lines up when css scaled it down
    function toLocalPoint(clientX, clientY) {
        const rect = svgRef.current.getBoundingClientRect();
        const scaleX = size / rect.width;
        const scaleY = size / rect.height;
        return { x: (clientX - rect.left) * scaleX, y: (clientY - rect.top) * scaleY };
    }

    function valueFromPointer(key, clientX, clientY) {
        const { x, y } = toLocalPoint(clientX, clientY);
        const i = WHEEL_ORDER.indexOf(key);
        const angleRad = (axisAngle(i, WHEEL_ORDER.length) * Math.PI) / 180;
        const axisX = Math.cos(angleRad);
        const axisY = Math.sin(angleRad);
        // project onto the spoke, otherwise sideways drags jump to whichever axis you drifted near
        const projection = (x - cx) * axisX + (y - cy) * axisY;
        const fraction = Math.max(0, Math.min(1, projection / r));
        return Math.round(fraction * 100);
    }

    function handlePointerDown(key, e) {
        if (readOnly) return;
        // capture keeps events coming after the pointer leaves, so fast drags still track.
        // wrapped because the browser can refuse it, and that shouldn't kill the drag
        try {
            e.currentTarget.setPointerCapture(e.pointerId);
        } catch {
            // no capture - still works while the pointer stays over the handle
        }
        draggingKeyRef.current = key;
        setDraggingKey(key);
        commitValue(key, valueFromPointer(key, e.clientX, e.clientY));
    }

    function handlePointerMove(key, e) {
        if (readOnly || draggingKeyRef.current !== key) return;
        commitValue(key, valueFromPointer(key, e.clientX, e.clientY));
    }

    function handlePointerUp(key, e) {
        if (readOnly) return;
        try {
            e.currentTarget.releasePointerCapture(e.pointerId);
        } catch {
            // never captured - nothing to release
        }
        draggingKeyRef.current = null;
        setDraggingKey(null);
    }

    // pushes the value AND the tracking ref together, so held keys add up instead of reading stale
    function commitValue(key, next) {
        const clamped = Math.max(0, Math.min(100, next));
        valuesRef.current = { ...valuesRef.current, [key]: clamped };
        onChange(key, clamped);
    }

    function handleKeyDown(key, e) {
        if (readOnly) return;

        if (e.key === "Enter") {
            // don't leak up to StepTwo's listener and submit the form mid-adjustment
            e.stopPropagation();
            return;
        }

        let delta;
        switch (e.key) {
            case "ArrowUp": case "ArrowRight": delta = 1; break;
            case "ArrowDown": case "ArrowLeft": delta = -1; break;
            case "PageUp": delta = 10; break;
            case "PageDown": delta = -10; break;
            case "Home":
                e.preventDefault(); e.stopPropagation();
                commitValue(key, 0);
                return;
            case "End":
                e.preventDefault(); e.stopPropagation();
                commitValue(key, 100);
                return;
            default:
                return; // not one of ours, let it bubble
        }
        e.preventDefault();
        e.stopPropagation(); // arrow keys belong to the wheel, not page shortcuts
        const current = valuesRef.current[key] ?? 0;
        commitValue(key, current + delta);
    }

    const activeKey = draggingKey ?? focusedKey;

    return (
        <div className="wheel-wrap">
            <svg
                ref={svgRef}
                viewBox={`0 0 ${size} ${size}`}
                style={{ width: "100%", maxWidth: `${size}px`, display: "block", margin: "0 auto", overflow: "visible" }}
                role={readOnly ? "img" : "group"}
                aria-label="Plutchik-style wheel of the eight vibe emotions"
            >
                {/* faint rings at 25/50/75/100 so petal lengths are readable */}
                {rings.map(ring => (
                    <circle key={ring} cx={cx} cy={cy} r={r * ring} fill="none" stroke="var(--border)" strokeWidth="0.5" opacity="0.6" />
                ))}

                {/* one spoke per emotion, full radius */}
                {WHEEL_ORDER.map((key, i) => {
                    const [x, y] = pointOnCircle(cx, cy, axisAngle(i, WHEEL_ORDER.length), r);
                    return <line key={key} x1={cx} y1={cy} x2={x} y2={y} stroke="var(--border)" strokeWidth="0.5" opacity="0.6" />;
                })}

                {/* the petals - this is what makes it read as a wheel, not a radar */}
                {WHEEL_ORDER.map((key, i) => {
                    const value = Math.max(0, Math.min(100, values[key] ?? 0));
                    const angle = axisAngle(i, WHEEL_ORDER.length);
                    return (
                        <path
                            key={key}
                            d={wedgePath(cx, cy, angle, r * (value / 100))}
                            fill={EMOTION_COLOURS[key]}
                            fillOpacity="0.55"
                        />
                    );
                })}

                {/* connecting outline over the petals so the overall shape still reads at a glance */}
                <polygon
                    points={WHEEL_ORDER.map((key, i) => {
                        const value = Math.max(0, Math.min(100, values[key] ?? 0));
                        const [x, y] = pointOnCircle(cx, cy, axisAngle(i, WHEEL_ORDER.length), r * (value / 100));
                        return `${x.toFixed(1)},${y.toFixed(1)}`;
                    }).join(" ")}
                    fill="none"
                    stroke="var(--text-h)"
                    strokeWidth="1"
                    strokeOpacity="0.35"
                    strokeLinejoin="round"
                />

                {/* invisible sectors so you can grab ANYWHERE in a wedge, not just the fiddly handle */}
                {!readOnly && WHEEL_ORDER.map((key, i) => (
                    <path
                        key={key}
                        className="wheel-spoke-hit"
                        d={wedgePath(cx, cy, axisAngle(i, WHEEL_ORDER.length), r, HIT_HALF_ANGLE)}
                        fill="transparent"
                        onPointerDown={(e) => handlePointerDown(key, e)}
                        onPointerMove={(e) => handlePointerMove(key, e)}
                        onPointerUp={(e) => handlePointerUp(key, e)}
                    />
                ))}

                {/* draggable handles - skipped entirely for the read-only profile wheel */}
                {!readOnly && WHEEL_ORDER.map((key, i) => {
                    const value = Math.max(0, Math.min(100, values[key] ?? 0));
                    const angle = axisAngle(i, WHEEL_ORDER.length);
                    const radius = Math.max(minHandleRadius, r * (value / 100));
                    const [x, y] = pointOnCircle(cx, cy, angle, radius);
                    return (
                        <circle
                            key={key}
                            className="wheel-handle"
                            cx={x}
                            cy={y}
                            r={7}
                            fill={EMOTION_COLOURS[key]}
                            stroke="var(--container-bg)"
                            strokeWidth="2"
                            tabIndex={0}
                            role="slider"
                            aria-label={labelFor(key)}
                            aria-valuenow={value}
                            aria-valuemin={0}
                            aria-valuemax={100}
                            onPointerDown={(e) => handlePointerDown(key, e)}
                            onPointerMove={(e) => handlePointerMove(key, e)}
                            onPointerUp={(e) => handlePointerUp(key, e)}
                            onKeyDown={(e) => handleKeyDown(key, e)}
                            onFocus={() => setFocusedKey(key)}
                            onBlur={() => setFocusedKey(prev => (prev === key ? null : prev))}
                        />
                    );
                })}

                {/* axis labels, outside the rings */}
                {WHEEL_ORDER.map((key, i) => {
                    const [x, y] = pointOnCircle(cx, cy, axisAngle(i, WHEEL_ORDER.length), r + 18);
                    const anchor = Math.abs(x - cx) < 4 ? "middle" : (x > cx ? "start" : "end");
                    return (
                        <text
                            key={key}
                            x={x}
                            y={y}
                            textAnchor={anchor}
                            dominantBaseline="middle"
                            style={{ fontFamily: "var(--custom-badge)", fontSize: "10px", fill: "var(--text)", pointerEvents: "none" }}
                        >
                            {key.toUpperCase()}
                        </text>
                    );
                })}
            </svg>

            {/* names whichever petal is being dragged or has keyboard focus */}
            <p className="wheel-readout">
                {activeKey
                    ? `${labelFor(activeKey)} · ${Math.round(values[activeKey] ?? 0)}`
                    : (readOnly
                        ? "each petal's length is that emotion's measured strength"
                        : "click anywhere along a spoke to set it, or tab to a petal and use the arrow keys")}
            </p>
        </div>
    );
}
