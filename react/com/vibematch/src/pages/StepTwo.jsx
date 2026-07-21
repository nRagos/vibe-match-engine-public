import { useState } from "react";
import Container from "../components/screen elements/Container";
import Slider from "../components/screen elements/Slider";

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
