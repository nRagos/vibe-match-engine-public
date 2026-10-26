import { EMPTY_EMOTIONS } from "../components/screen elements/emotionHeatmapConfig";
import { useEffect, useState } from "react";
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
    useEffect(() => { window.scrollTo(0, 0); }, [step]);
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
        // youtube is the only channel now (the picker's gone), so it's baked in from the
        // start - that's what makes its subscriber slider show up straight away
        platformFollowerRanges: { YouTube: [0, 1000000] }, // one [min,max] per platform
        platforms: ['YouTube'],
        keywords: '', // raw comma-separated string, gets split into a list at submit time
        vibeThreshold: 70, // % a creator must score to make the shortlist
        // Step 2: Creator Criteria
        ...EMPTY_EMOTIONS,
    });

    async function handleSubmit() {
        setSubmitError("");
        try {
            // straight to this campaign's shortlist - landing on "all campaigns" stopped the demo
            const created = await submitCampaign(formData);
            navigate("/creatorshortlist", { state: { campaign: created } });
        } catch (failure) {
            setSubmitError(failure.response?.data?.detail || failure.response?.data?.error || "Could not create this campaign. Your details have been kept; try again.");
        }
    }

    return (
        // page-narrow squeezes the wizard into a comfy centered column
        <div className="page-narrow" style={{ position: "relative" }}>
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

