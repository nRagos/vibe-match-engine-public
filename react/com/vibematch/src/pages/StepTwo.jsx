import { useState, useEffect, useRef } from "react";
import Container from "../components/screen elements/Container";
import Slider from "../components/screen elements/Slider";
import PlutchikWheel from "../components/screen elements/PlutchikWheel";
import RainbowWord from "../components/screen elements/RainbowWord";
import { EMOTION_KEYS, EMOTION_COLOURS } from "../components/screen elements/emotionHeatmapConfig";
import { suggestVibeWeights } from "../controllers/campaignController";
import { validateStepTwo } from "../utils/validators";
import CampaignRationale from "../components/CampaignRationale";
import { acceptCampaignSuggestion } from "../utils/explainability";


// each slider represents a vibe axis from 0 (none) to 100 (max)
const SLIDERS = EMOTION_KEYS.map(key => ({ key, label: key[0].toUpperCase() + key.slice(1) }));

export default function StepTwo({ formData, setFormData, onSubmit, onBack }) {
    const revision = useRef(0);
    const requestActive = useRef(false);
    const submissionActive = useRef(false);
    useEffect(() => () => { revision.current++; }, []);
    const [error, setError] = useState(null);

    // the brief the AI reads, seeded from step 1 so nobody writes the campaign out twice
    const [brief, setBrief] = useState(formData.suggestionBrief ?? formData.description ?? "");
    const [suggesting, setSuggesting] = useState(false);
    // blocks a second create while the first one is still in flight
    const [submitting, setSubmitting] = useState(false);
    const [suggestError, setSuggestError] = useState(null);

    // a starting point, not a lock - everything stays draggable, and a failure changes nothing
    async function handleSuggest() {
        if (requestActive.current) return;
        const version = revision.current;
        if (!brief.trim() || brief.length > 1000) {
            setSuggestError("Describe the campaign in 1 to 1000 characters first.");
            return;
        }
        requestActive.current = true;
        setSuggesting(true);
        setSuggestError(null);
        try {
            const result = await suggestVibeWeights(brief);

            if (version !== revision.current) return;

            // gibberish, bare numbers, nothing about feeling - say so and leave the wheel alone
            if (result.usable === false) {
                setSuggestError(result.rejectionReason || "That brief doesn't describe a mood we can read.");
                return;
            }

            // Reject incomplete suggestions before changing any controls.
            const suggestion = acceptCampaignSuggestion(result, brief);
            // only the eight axes get overwritten - threshold and step 1 data are left alone
            setFormData(prev => ({ ...prev, ...suggestion.emotionalProfile, campaignSuggestion: suggestion }));
            setError(null);
        } catch (err) {
            if (version === revision.current) setSuggestError(err.response?.data?.detail || err.message || "AI suggestions could not be completed. Your strengths have been kept.");
        } finally {
            requestActive.current = false;
            setSuggesting(false);
        }
    }

    // benched with the slider rows below, in case the wheel doesn't stick
    // function handleSlider(key, value) {
    //     setFormData(prev => ({ ...prev, [key]: Number(value) }));
    //     if (error) setError(null);
    // }

    // Each wheel control changes one independent strength.
    function handleWheelChange(key, value) {
        revision.current++;
        setFormData(prev => ({ ...prev, [key]: value }));
        // drop the red error the moment they start fixing it, amber below takes over
        if (error) setError(null);
    }
    // whatever's above zero, in fixed SLIDERS order - sorting by value would make the
    // list reshuffle under your cursor mid-drag, which is horrible to watch
    const dialledUp = SLIDERS.filter(s => (formData[s.key] ?? 0) > 0);

    // no blur to hook on a wheel, so just work out every render whether it'd pass
    const liveProblem = validateStepTwo(formData, SLIDERS.map(s => s.key));
    const hasStartedSliding = SLIDERS.some(s => formData[s.key] > 0);
    // a fresh untouched form shouting "this is wrong!" is just rude
    const showLiveWarning = Boolean(liveProblem) && hasStartedSliding && !error;

    async function handleSubmit() {
        // this is a real POST and enter fires twice more easily than a click. one at a time please
        if (submissionActive.current) return;

        const err = validateStepTwo(formData, SLIDERS.map(s => s.key));
        if (err) {
            setError(err);
            return;
        }
        setError(null);
        submissionActive.current = true;
        setSubmitting(true);
        try {
            await onSubmit();
        } finally {
            submissionActive.current = false;
            setSubmitting(false);
        }
    }

    // enter creates, escape backs up to step one rather than binning a page of work
    useEffect(() => {
        function handleKey(e) {
            // a popup owns the keyboard while it's up
            if (document.querySelector('[role="dialog"]')) return;

            if (e.key === "Enter") {
                // enter in the brief textarea = new line
                if (e.target.tagName === "TEXTAREA") return;
                // already tabbed onto a button, let the browser press that one
                if (e.target.closest("button, a, summary")) return;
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
        // no dep array on purpose - with [] this would listen forever with first-render values
    });

    return (
        <div className="emotion-colours">
            {/* <p className="form-label">STEP 2 OF 2 — VIBE</p> */}
            {/* page-heading reserves the top-right corner for NewCampaignPage's exit
                button - StepOne's h1 already had this, this one was missing it and
                the × was landing right on top of the text */}
            <h1 className="page-heading">Dial in the <RainbowWord word="feeling" rainbow />.</h1>

            <Container>
                {/* TODO: word this so it's clear you can describe the vibe AND adjust it after */}
                <div style={{ marginBottom: "1.5rem" }}>
                    <p className="form-label">DESCRIBE THE <RainbowWord word="VIBE" /> — WE'LL PLACE THE SLIDERS FOR YOU</p>
                    <textarea
                        className="form-input"
                        value={brief}
                        maxLength={1000}
                        onChange={(e) => {
                            revision.current++;
                            setBrief(e.target.value);
                            setFormData(prev => ({ ...prev, suggestionBrief: e.target.value }));
                        }}
                        placeholder="e.g. beach — or a few sentences about the mood you want"
                    />
                    <div style={{ display: "flex", alignItems: "center", gap: "0.75rem", marginTop: "0.4rem" }}>
                        <button className="btn-secondary" onClick={handleSuggest} disabled={suggesting}>
                            {suggesting ? "READING…" : "SUGGEST WEIGHTS"}
                        </button>
                    </div>
                    {suggestError && <p className="error-text">{suggestError}</p>}
                    <CampaignRationale suggestion={formData.campaignSuggestion} currentStrengths={formData} brief={brief} manual />
                </div>

                <p className="form-label">CLICK A SPOKE TO SET IT, DRAG TO FINE-TUNE. EACH STRENGTH IS INDEPENDENT; THEY NEED NOT TOTAL 100%.</p>

                <PlutchikWheel
                    values={Object.fromEntries(SLIDERS.map(s => [s.key, formData[s.key]]))}
                    onChange={handleWheelChange}
                />

                {/* live tally - reads straight off formData, so it moves as the wheel does */}
                <div className="vibe-tally">
                    <p className="form-label">THIS CAMPAIGN'S <RainbowWord word="VIBE" /></p>
                    {dialledUp.length === 0 ? (
                        <p className="vibe-tally-empty">nothing set yet — click a spoke to start</p>
                    ) : (
                        <ul className="vibe-tally-list">
                            {dialledUp.map(({ key, label }) => (
                                <li key={key} className="vibe-tally-item">
                                    <span className="vibe-tally-dot" style={{ backgroundColor: EMOTION_COLOURS[key] }} />
                                    <span className="vibe-tally-name">{label}</span>
                                    <span className="vibe-tally-value">{formData[key]}</span>
                                </li>
                            ))}
                        </ul>
                    )}
                </div>

                {/* <hr className="vibe-divider" /> */}

                {/* the bar a creator clears to make the shortlist - up for pickier, down for wider */}
                <div style={{ marginTop: "1.5rem" }}>
                    <p className="form-label">MINIMUM MATCH TO SHORTLIST — DEFAULTS TO 70%</p>
                    <div className="vibe-slider-row">
                        <span className="vibe-slider-label">Threshold</span>
                        <Slider
                            ariaLabel="Minimum match to shortlist"
                            min={0}
                            max={100}
                            step={1}
                            value={[formData.vibeThreshold]}
                            onValueChange={(val) => { revision.current++; setFormData(prev => ({ ...prev, vibeThreshold: val[0] })); }}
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
                <div className="form-actions">
                    <button className="btn-secondary" onClick={onBack}>← BACK</button>
                    <button className="btn-primary btn-primary--card1" onClick={handleSubmit} disabled={submitting}>
                        {submitting ? "CREATING…" : "CREATE & FIND CREATORS →"}
                    </button>
                </div>
            </Container>
        </div>
    );
}
