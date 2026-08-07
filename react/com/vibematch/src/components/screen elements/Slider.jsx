import { useState } from "react";
import * as RadixSlider from "@radix-ui/react-slider";

// typed values can leave the slider's window but not this - a stray digit shouldn't send it into orbit
const ABSOLUTE_MAX = 2_000_000_000;

// "1 250 000" -> 1250000, or null. stripping spaces/commas first lets one digits-only
// check reject negatives, letters, symbols and decimals in a single shot
function parseTyped(text) {
    const cleaned = text.replace(/[\s,]/g, "");
    if (!/^\d+$/.test(cleaned)) return null;
    return Math.min(Number(cleaned), ABSOLUTE_MAX);
}

// value is an array:
//   [50]        single handle
//   [min, max]  dual handle - pass editable to let the MIN/MAX numbers be typed in
export default function Slider({ value, onValueChange, min, max, step, label, editable }) {
    const isDual = value.length === 2;

    // raw text while someone's mid-type. null means "not editing, just show the real value"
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

    // commit on blur/Enter. garbage reverts, and a min above the max drags the other
    // handle along - clamping instead would throw away what they deliberately typed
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

            {/* single centres one value, dual gets MIN/MAX tags, editable dual gets typeable boxes */}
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
