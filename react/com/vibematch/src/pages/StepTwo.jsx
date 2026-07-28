import { useState } from "react";
import Container from "../components/screen elements/Container";
import Slider from "../components/screen elements/Slider";
import { suggestVibeWeights } from "../controllers/campaignController";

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
    }
/*OKAY here we go some validation
Need at least 4? sliders above zero
But they cant be within a 20 point range- its the same as having no preference? or is it????? more thought needed */
    function validate() {
        const values = SLIDERS.map(s => formData[s.key]); //gives array of just the values of the sliders
        const nonZero = values.filter(v => v > 0); //filters out the 0s so we can only see which sliders have been affected

        if (nonZero.length < 4) return "Please set at least 4 vibe axes above zero.";

        const highest = Math.max(...nonZero); //I didnt know Math was a thing holy moly thats nice
        const lowest = Math.min(...nonZero);
        if (highest - lowest < 20) return "Your vibe axes are too similar — spread them out more.";

        return null;
    }

    function handleSubmit() {
        const err = validate();
        if (err) {
            setError(err);
            return;
        }
        setError(null);
        onSubmit();
    }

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

                {/* shows validation error if something is wrong */}
                {error && <p className="error-text">{error}</p>}

                {/* back goes to step 1, submit sends the whole form */}
                <div style={{ display: "flex", justifyContent: "flex-end", gap: "0.5rem" }}>
                    <button className="btn-secondary" onClick={onBack}>← BACK</button>
                    <button className="btn-primary" onClick={handleSubmit}>CREATE CAMPAIGN →</button>
                </div>
            </Container>
        </div>
    );
}
