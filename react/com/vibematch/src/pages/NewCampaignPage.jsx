import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { ExitButton } from "../components/screen elements/Exit";
// Stepper benched along with the breadcrumb below
// import Stepper from "../components/screen elements/Stepper";
import StepOne from "./StepOne";
import StepTwo from "./StepTwo";
import { submitCampaign } from "../controllers/campaignController";

export default function NewCampaignPage() {
    const navigate = useNavigate();

    const [step, setStep] = useState(1);
    const [submitError, setSubmitError] = useState("");
    const [formData, setFormData] = useState({
        // Step 1: Campaign Details
        campaignName: '',
        brand: '',
        description: '',
        // the UI calls this the deadline now - the key stays launchDate because that's
        // still the API/db column name, renaming it needs a backend migration
        launchDate: '',
        // budget removed 
        // budget: '',
        region: '',
        // followerRange: [0, 1000000],  <- benched, sliders are per-platform now
        platformFollowerRanges: {}, // e.g. { Instagram: [0, 1000000] } - one [min,max] per selected platform
        platforms: [],
        keywords: '', // raw comma-separated string, gets split into a list at submit time
        vibeThreshold: 70, // % a creator must score to make the shortlist
        // Step 2: Creator Criteria
        excitement: 0,
        serenity: 0,
        empowerment: 0,
        playfulness: 0,
        warmth: 0,
        joy: 0,
        anger: 0,
        sadness: 0,
        intensity: 0,
        edginess: 0,
        inspiration: 0,
        seriousness: 0,
    });

    async function handleSubmit() {
        setSubmitError("");
        try {
            // straight to this campaign's shortlist - landing on "all campaigns" stopped the demo
            const created = await submitCampaign(formData);
            navigate("/creatorshortlist", { state: { campaign: created } });
        } catch {
            setSubmitError("Could not create this campaign. Please check the details and try again.");
        }
    }

    return (
        // page-narrow squeezes the wizard into a comfy centered column. --page-accent
        // wears the same gold as this page's "Build a campaign" card on the home
        // screen - cascades to both steps' primary buttons from this one declaration
        <div className="page-narrow" style={{ position: "relative", "--page-accent": "#fbbf24", "--page-accent-ink": "var(--ink-on-accent)" }}>
            {/* lifted clear of the form card below - StepOne's h1 + Container don't
                leave enough room for the button at its default top offset */}
            <ExitButton style={{ top: "-0.5rem" }} />

            {/* breadcrumb benched - the step headings already say where you are */}
            {/* <div style={{ marginTop: "1.5rem" }}>
                <Stepper current={step} />
            </div> */}

            {step === 1
                ? <StepOne formData={formData} setFormData={setFormData} onNext={() => setStep(2)} />
                : <StepTwo formData={formData} setFormData={setFormData} onSubmit={handleSubmit} onBack={() => setStep(1)} />
            }
            {submitError && (
                <p className="error-text" style={{ marginTop: "1rem" }}>
                    {submitError}
                </p>
            )}
        </div>
    );
}

