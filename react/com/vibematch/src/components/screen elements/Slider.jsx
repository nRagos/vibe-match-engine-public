import { useRef, useState } from "react";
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
export default function Slider({ value, onValueChange, min, max, step, label, ariaLabel, editable }) {
    const isDual = value.length === 2;

    // raw text sitting in the MIN/MAX boxes while someone's mid-type -
    // null means "not editing that box right now, just show the real value"
    const [drafts, setDrafts] = useState([null, null]);
    const draftValues = useRef([null, null]);

    function startEditing(index) {
        draftValues.current[index] = String(value[index]);
        setDrafts(prev => {
            const next = [...prev];
            next[index] = String(value[index]);
            return next;
        });
    }

    function updateDraft(index, text) {
        // Keep the typed value intact: removing '-' or '.' would silently change its meaning.
        draftValues.current[index] = text;
        setDrafts(prev => {
            const next = [...prev];
            next[index] = text;
            return next;
        });
    }

    // commit one box on blur/Enter: garbage or an empty box just reverts, and typing a min above the max (or a max below the min) drags the other handle along too -clamping the number instead would throw away what the user just typed on purpose
    function commitDraft(index) {
        const draft = draftValues.current[index];
        draftValues.current[index] = null;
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

    function handleDraftKey(index, event) {
        if (event.key !== "Enter" && event.key !== "Escape") return;
        event.preventDefault(); event.stopPropagation();
        if (event.key === "Escape") {
            draftValues.current[index] = null;
            setDrafts(previous => previous.map((draft, position) => position === index ? null : draft));
        }
        event.currentTarget.blur();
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
                <RadixSlider.Thumb className="slider-thumb" aria-label={isDual ? `${label ?? "Range"} minimum` : ariaLabel ?? label ?? "Value"} />
                {isDual && <RadixSlider.Thumb className="slider-thumb" aria-label={`${label ?? "Range"} maximum`} />}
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
                            aria-label={`${label ?? "Range"} minimum value`}
                            value={drafts[0] ?? value[0].toLocaleString()}
                            onFocus={() => startEditing(0)}
                            onChange={(e) => updateDraft(0, e.target.value)}
                            onBlur={() => commitDraft(0)}
                            onKeyDown={event => handleDraftKey(0, event)}
                        />
                    </span>
                    <span>
                        <span className="slider-values-tag">MAX </span>
                        <input
                            className="slider-value-input slider-value-input--right"
                            inputMode="numeric"
                            aria-label={`${label ?? "Range"} maximum value`}
                            value={drafts[1] ?? value[1].toLocaleString()}
                            onFocus={() => startEditing(1)}
                            onChange={(e) => updateDraft(1, e.target.value)}
                            onBlur={() => commitDraft(1)}
                            onKeyDown={event => handleDraftKey(1, event)}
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
