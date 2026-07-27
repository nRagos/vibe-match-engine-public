import { useState } from "react";
import * as RadixSlider from "@radix-ui/react-slider";

// typed inputs can go past whatever window the slider is currently showing, but
// not past this - nobody has 2 billion followers and a stray extra digit shouldn't
// send the slider window into orbit
const ABSOLUTE_MAX = 2_000_000_000;

// "1 250 000" / "1,250,000" -> 1250000, or null if anything non-numeric survives.
// stripping whitespace and commas first means the digits-only check rejects
// negatives, letters, symbols and decimals all in one shot
function parseTyped(text) {
    const cleaned = text.replace(/[\s,]/g, "");
    if (!/^\d+$/.test(cleaned)) return null;
    return Math.min(Number(cleaned), ABSOLUTE_MAX);
}

// value is an array — one number [50] for single handle, two [min, max] for dual handle
// onValueChange fires when a handle moves, returns the updated array.
// pass editable on a dual slider to let the MIN/MAX numbers themselves be typed in
export default function Slider({ value, onValueChange, min, max, step, label, editable }) {
    const isDual = value.length === 2;

    // raw text sitting in the MIN/MAX boxes while someone's mid-type -
    // null means "not editing that box right now, just show the real value"
    const [drafts, setDrafts] = useState([null, null]);

    function startEditing(index) {
        setDrafts(prev => {
            const next = [...prev];
            next[index] = String(value[index]);
            return next;
        });
    }

    function updateDraft(index, text) {
        // letters and symbols never even land in the box - digits, spaces, commas only
        const filtered = text.replace(/[^\d\s,]/g, "");
        setDrafts(prev => {
            const next = [...prev];
            next[index] = filtered;
            return next;
        });
    }

    // commit one box on blur/Enter: garbage or an empty box just reverts, and typing
    // a min above the max (or a max below the min) drags the other handle along too -
    // clamping the number instead would throw away what the user just typed on purpose
    function commitDraft(index) {
        const draft = drafts[index];
        setDrafts(prev => {
            const next = [...prev];
            next[index] = null;
            return next;
        });
        if (draft === null) return;

        const parsed = parseTyped(draft);
        if (parsed === null) return;

        const next = [...value];
        next[index] = parsed;
        if (next[0] > next[1]) {
            next[index === 0 ? 1 : 0] = parsed;
        }
        onValueChange(next);
    }

    return (
        <div className="slider-wrapper">
            {label && <label className="form-label">{label}</label>}

            <RadixSlider.Root
                className="slider-root"
                min={min}
                max={max}
                step={step || 1}
                value={value}
                onValueChange={onValueChange}
            >
                <RadixSlider.Track className="slider-track">
                    <RadixSlider.Range className="slider-range" />
                </RadixSlider.Track>

                {/* renders one thumb for single, two thumbs for dual */}
                <RadixSlider.Thumb className="slider-thumb" aria-label={isDual ? "Minimum" : "Value"} />
                {isDual && <RadixSlider.Thumb className="slider-thumb" aria-label="Maximum" />}
            </RadixSlider.Root>

            {/* show values below — single shows one centred, dual shows min and max on each side.
                dual mode gets lil MIN/MAX tags so you know which number is which.
                editable dual mode swaps the plain numbers for actual typeable boxes */}
            {isDual && editable ? (
                <div className="slider-values">
                    <span>
                        <span className="slider-values-tag">MIN </span>
                        <input
                            className="slider-value-input"
                            inputMode="numeric"
                            value={drafts[0] ?? value[0].toLocaleString()}
                            onFocus={() => startEditing(0)}
                            onChange={(e) => updateDraft(0, e.target.value)}
                            onBlur={() => commitDraft(0)}
                            onKeyDown={(e) => { if (e.key === "Enter") e.currentTarget.blur(); }}
                        />
                    </span>
                    <span>
                        <span className="slider-values-tag">MAX </span>
                        <input
                            className="slider-value-input slider-value-input--right"
                            inputMode="numeric"
                            value={drafts[1] ?? value[1].toLocaleString()}
                            onFocus={() => startEditing(1)}
                            onChange={(e) => updateDraft(1, e.target.value)}
                            onBlur={() => commitDraft(1)}
                            onKeyDown={(e) => { if (e.key === "Enter") e.currentTarget.blur(); }}
                        />
                    </span>
                </div>
            ) : (
                <div className="slider-values">
                    <span>{isDual && <span className="slider-values-tag">MIN </span>}{value[0].toLocaleString()}</span>
                    {isDual && <span><span className="slider-values-tag">MAX </span>{value[1].toLocaleString()}</span>}
                </div>
            )}
        </div>
    );
}
