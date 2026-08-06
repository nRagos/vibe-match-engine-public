import { useState, useEffect } from "react";
import Container from "../components/screen elements/Container";
import Slider from "../components/screen elements/Slider";
import { suggestVibeWeights } from "../controllers/campaignController";
import { validateStepTwo } from "../utils/validators";

// each slider represents a vibe axis from 0 (none) to 100 (max)
const SLIDERS = [
    { key: "excitement",   label: "Excitement"   },
    { key: "serenity",     label: "Serenity"     },
    { key: "empowerment",  label: "Empowerment"  },
    { key: "playfulness",  label: "Playfulness"  },
    { key: "warmth",       label: "Warmth"       },
    { key: "joy",          label: "Joy"          },
    { key: "anger",        label: "Anger"        },
    { key: "sadness",      label: "Sadness"      },
    { key: "intensity",    label: "Intensity"    },
    { key: "edginess",     label: "Edginess"     },
    { key: "inspiration",  label: "Inspiration"  },
    { key: "seriousness",  label: "Seriousness"  },
];

export default function StepTwo({ formData, setFormData, onSubmit, onBack }) {
    const [error, setError] = useState(null);

        // the brief the AI reads. seeded from the description typed in step 1 so nobody
    // has to write the campaign out twice - still fully editable here
    const [brief, setBrief] = useState(formData.description ?? "");
    const [suggesting, setSuggesting] = useState(false);
    // blocks a second create while the first one is still in flight
    const [submitting, setSubmitting] = useState(false);
    const [summary, setSummary] = useState(null);
    const [suggestError, setSuggestError] = useState(null);

    // asks the backend to read the brief and drop the sliders where it thinks they go.
    // purely a starting point - every slider stays draggable afterwards, and a failure
    // leaves the existing values untouched so the manual path always works
    async function handleSuggest() {
        if (!brief.trim()) {
            setSuggestError("Describe the campaign first.");
            return;
        }
        setSuggesting(true);
        setSuggestError(null);
        try {
            const { emotionalProfile, summary: mood } = await suggestVibeWeights(brief);
            // only the twelve axes get overwritten - threshold and step 1 data are left alone
            setFormData(prev => ({
                ...prev,
                ...Object.fromEntries(
                    SLIDERS.map(({ key }) => [key, Math.round(emotionalProfile?.[key] ?? 0)])
                ),
            }));
            setSummary(mood);
            setError(null);
        } catch (err) {
            setSuggestError(err.response?.status === 503
                ? "AI suggestions aren't configured — set the sliders manually."
                : "Couldn't read that brief — try again, or set the sliders manually.");
        } finally {
            setSuggesting(false);
        }
    }

    // updates a single vibe slider value in formData - functional update so
    // rapid-fire slider drags can't clobber each other's changes
    function handleSlider(key, value) {
        setFormData(prev => ({ ...prev, [key]: Number(value) }));
        // drop the red submit error the moment they start fixing it - the softer
        // amber warning below takes over from here
        if (error) setError(null);
    }
    // the actual rules moved to validators.js so step one and step two check things
    // the same way. sliders have no blur to hook, so instead of waiting for the button
    // we just work out on every render whether the current sliders would pass
    const liveProblem = validateStepTwo(formData, SLIDERS.map(s => s.key));
    const hasStartedSliding = SLIDERS.some(s => formData[s.key] > 0);
    // only nudge once they've actually touched something - a fresh untouched form
    // going "this is wrong!" immediately is just rude
    const showLiveWarning = Boolean(liveProblem) && hasStartedSliding && !error;

    async function handleSubmit() {
        // creating a campaign is a real POST, and enter makes it way easier to fire
        // twice than a click does. one at a time please
        if (submitting) return;

        const err = validateStepTwo(formData, SLIDERS.map(s => s.key));
        if (err) {
            setError(err);
            return;
        }
        setError(null);
        setSubmitting(true);
        try {
            await onSubmit();
        } finally {
            setSubmitting(false);
        }
    }

    // same keyboard shortcuts as step one, one step along: enter creates the campaign,
    // escape backs up to step one instead of bailing to home - you've done a whole
    // page of work by now, escape shouldn't throw it away in one tap. press it again
    // on step one to actually leave
    useEffect(() => {
        function handleKey(e) {
            // a popup owns the keyboard while it's up
            if (document.querySelector('[role="dialog"]')) return;

            if (e.key === "Enter") {
                // enter in the brief textarea = new line
                if (e.target.tagName === "TEXTAREA") return;
                // already tabbed onto a button, let the browser press that one
                if (e.target.closest("button, a")) return;
                // IME users press enter to pick a suggested word - not for us
                if (e.isComposing) return;
                // holding the key down shouldn't machine-gun the create endpoint
                if (e.repeat) return;
                // the AI is mid-way through writing the sliders, let it finish
                if (suggesting) return;

                e.preventDefault();
                handleSubmit();
            }

            if (e.key === "Escape") {
                e.preventDefault();
                onBack();
            }
        }

        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
        // no dependency array on purpose - handleSubmit reads formData, and with []
        // this would listen forever with the sliders from the first render
    });

    return (
        <div className="emotion-colours">
            {/* <p className="form-label">STEP 2 OF 2 — VIBE</p> */}
            <h1>Dial in the feeling.</h1>

            <Container>
                {/* Need to somehow word this that the user knows that they can
                both describe the vibe and adjust the sliders */}
                <div style={{ marginBottom: "1.5rem" }}>
                    <p className="form-label">DESCRIBE THE VIBE — WE'LL PLACE THE SLIDERS FOR YOU</p>
                    <textarea
                        className="form-input"
                        value={brief}
                        onChange={(e) => setBrief(e.target.value)}
                        placeholder="e.g. beach — or a few sentences about the mood you want"
                    />
                    <div style={{ display: "flex", alignItems: "center", gap: "0.75rem", marginTop: "0.4rem" }}>
                        <button className="btn-secondary" onClick={handleSuggest} disabled={suggesting}>
                            {suggesting ? "READING…" : "SUGGEST WEIGHTS"}
                        </button>
                        {summary && (
                            <span style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)" }}>
                                {summary} — adjust anything below. {/* Need to somehow make it more obvious that they can still adjust*/}
                            </span>
                        )}
                    </div>
                    {suggestError && <p className="error-text">{suggestError}</p>}
                </div>

                <p className="form-label">SLIDE EACH AXIS. THE MATCH ENGINE READS THESE AS WEIGHTS.</p>

                {/* one row per vibe axis — single handle slider from 0 to 100 */}
                {SLIDERS.map(({ key, label }) => (
                    <div key={key} className="vibe-slider-row" style={{ "--slider-colour": `var(--${key})` }}>
                        <span className="vibe-slider-label">{label}</span>
                        <Slider
                            min={0}
                            max={100}
                            step={1}
                            value={[formData[key]]}
                            onValueChange={(val) => handleSlider(key, val[0])}
                        />
                    </div>
                ))}

                {/* <hr className="vibe-divider" /> */}

                {/* the bar a creator has to clear to make the shortlist. defaults to 70%,
                    drag it up for a pickier campaign or down to cast a wider net */}
                <div style={{ marginTop: "1.5rem" }}>
                    <p className="form-label">MINIMUM MATCH TO SHORTLIST — DEFAULTS TO 70%</p>
                    <div className="vibe-slider-row">
                        <span className="vibe-slider-label">Threshold</span>
                        <Slider
                            min={0}
                            max={100}
                            step={1}
                            value={[formData.vibeThreshold]}
                            onValueChange={(val) => setFormData(prev => ({ ...prev, vibeThreshold: val[0] }))}
                        />
                    </div>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginTop: "-0.25rem" }}>
                        only creators scoring {formData.vibeThreshold}% or higher get shortlisted
                    </p>
                </div>

                {/* the gentle version - appears while you're still sliding, doesn't block anything */}
                {showLiveWarning && <p className="field-warning">{liveProblem}</p>}

                {/* shows validation error if something is wrong */}
                {error && <p className="error-text">{error}</p>}

                {/* back goes to step 1, submit sends the whole form */}
                <div style={{ display: "flex", justifyContent: "flex-end", gap: "0.5rem" }}>
                    <button className="btn-secondary" onClick={onBack}>← BACK</button>
                    <button className="btn-primary" onClick={handleSubmit} disabled={submitting}>
                        {submitting ? "CREATING…" : "CREATE & FIND CREATORS →"}
                    </button>
                </div>
            </Container>
        </div>
    );
}
