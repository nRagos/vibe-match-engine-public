import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { ExitButton } from "../components/screen elements/Exit";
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
        try {
            setSubmitError("");
            await submitCampaign(formData);
            navigate("/contentupload"); // ITERATION 1 - will nav to campaign overview in future
        } catch {
            setSubmitError("Could not create the campaign. Is the backend running on port 8080?");
        }
    }

    return (
        // page-narrow squeezes the wizard into a comfy centered column
        <div className="page-narrow" style={{ position: "relative" }}>
            <ExitButton />

            {/* the lil breadcrumb circles so you always know which step you're on */}
            <div className="stepper" style={{ marginTop: "1.5rem" }}>
                <div className="stepper-step">
                    <div className={step === 1 ? "stepper-circle stepper-circle--active" : "stepper-circle"}>1</div>
                    <span className="stepper-label">Setup</span>
                </div>
                <div className="stepper-step">
                    <div className={step === 2 ? "stepper-circle stepper-circle--active" : "stepper-circle"}>2</div>
                    <span className="stepper-label">Emotion Vibe</span>
                </div>
            </div>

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

