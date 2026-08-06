import { useState, useEffect } from "react";
import Container from "../components/screen elements/Container";
import TextBox from "../components/screen elements/TextBox";
import PillButton from "../components/screen elements/PillButton";
import Slider from "../components/screen elements/Slider";
import { useNavigate } from "react-router-dom";
import {
    validateCampaignName,
    validateBrand,
    validateDescription,
    validateKeywords,
    validateLaunchDate,
    validatePlatforms,
    validateStepOne,
    firstError,
} from "../utils/validators";

const PLATFORMS = ["Instagram", "TikTok", "YouTube"];//, "Twitch", "Substack", "Pinterest"];

// each platform gets a signature colour - pill and slider wear the same one
const PLATFORM_COLOURS = {
    Instagram: "#a855f7",  
    TikTok:    "#2dd4bf",  
    YouTube:   "#ef4444",
};
// youtube people are subscribers
const FOLLOWER_TERM = { Instagram: "FOLLOWER", TikTok: "FOLLOWER", YouTube: "SUBSCRIBER" };

//  slider window is always a million wide, but it can shift up and down to accommodate the user's selection
const MILLION = 1_000_000;
function sliderWindow([min, max]) {
    const lo = Math.floor(min / MILLION) * MILLION;
    const hi = Math.max(Math.ceil(max / MILLION) * MILLION, lo + MILLION);
    return { lo, hi };
}


const FIELD_VALIDATORS = {
    campaignName: validateCampaignName,
    brand:        validateBrand,
    description:  validateDescription,
    keywords:     validateKeywords,
    launchDate:   validateLaunchDate,
};

export default function StepOne({ formData, setFormData, onNext }) {
    const navigate = useNavigate();
    const [error, setError] = useState(null);
    // one message per field, so each box can complain about itself right where it lives
    const [fieldErrors, setFieldErrors] = useState({});
    const [touched, setTouched] = useState({});

    // updates whichever field the user typed in.
    
    function handleChange(e) {
        const { name, value } = e.target;
        setFormData(prev => ({ ...prev, [name]: value }));

        // only ever *remove* errors while typing - nagging someone mid-word is rude.
        // but leaving a red message up after they've fixed it is worse, so we check
        if (fieldErrors[name]) {
            const check = FIELD_VALIDATORS[name];
            if (check && !check(value)) {
                setFieldErrors(prev => ({ ...prev, [name]: null }));
            }
        }
    }

    // the new bit: the moment you leave a box, it tells you if it's unhappy
    function handleBlur(e) {
        const { name, value } = e.target;
        const check = FIELD_VALIDATORS[name];
        if (!check) return;
        setTouched(prev => ({ ...prev, [name]: true }));
        setFieldErrors(prev => ({ ...prev, [name]: check(value) }));
    }

    // toggles a platform in/out of the selected list - selecting one seeds slider range 
    function togglePlatform(platform) {
        const already = formData.platforms.includes(platform);
        const nextPlatforms = already
            ? formData.platforms.filter(p => p !== platform)
            : [...formData.platforms, platform];

        setFormData(prev => {
            const nextRanges = { ...prev.platformFollowerRanges };
            if (already) {
                delete nextRanges[platform];
            } else {
                nextRanges[platform] = [0, 1000000]; // fresh slider starts wide open
            }
            return {
                ...prev,
                platforms: nextPlatforms,
                platformFollowerRanges: nextRanges,
            };
        });

        // pills have no blur to hook into, so once they've been told off about
        if (touched.platforms) {
            setFieldErrors(prev => ({ ...prev, platforms: validatePlatforms(nextPlatforms) }));
        }
    }

    // safety net: if they try to leave the page, validate everything and either move on or show the first error
    function handleNext() {
        const errors = validateStepOne(formData);
        // everything counts as visited now - they tried to leave, they get the full picture
        setTouched({ campaignName: true, brand: true, description: true, keywords: true, launchDate: true, platforms: true });
        setFieldErrors(errors);

        const summary = firstError(errors);
        if (summary) {
            setError(summary);
            return;
        }
        setError(null);
        onNext();
    }

    useEffect(() => {
        function handleKey(e) {
            //keyboard shortcut stuff kinda
            if (document.querySelector('[role="dialog"]')) return;

            if (e.key === "Enter") {
                // enter in a textarea = new line
                if (e.target.tagName === "TEXTAREA") return;
                // already tabbed onto button
                if (e.target.closest("button, a")) return;
                // IME users press enter to pick a suggested word - not for us
                if (e.isComposing) return;

                e.preventDefault();
                handleNext();
            }

            if (e.key === "Escape") {
                e.preventDefault();
                navigate("/");
            }
        }

        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
        // no dependency array on purpose - handleNext reads formData, and with []
        // this would listen forever with the empty formData from the first render
    });

    return (
        <div>
            <h1>What are we matching for?</h1>
            <Container>

                {/* campaign name + brand side by side */}
                <div style={{ display: "flex", gap: "1rem" }}>
                    <TextBox label="Campaign Name" name="campaignName" value={formData.campaignName} onChange={handleChange} onBlur={handleBlur} error={fieldErrors.campaignName} placeholder="e.g. Atmosphere SS25" />
                    <TextBox label="Brand" name="brand" value={formData.brand} onChange={handleChange} onBlur={handleBlur} error={fieldErrors.brand} placeholder="e.g. Adidas Originals" />
                </div>

                {/* full width description textarea */}
                <TextBox label="Campaign Description" name="description" value={formData.description} onChange={handleChange} onBlur={handleBlur} error={fieldErrors.description} placeholder="A few sentences about what we're launching, the audience, and the feeling we want it to give people..." multiline />

                {/* comma-separated keywords - "lifestyle, vlog, lifestyle vlog" splits into 3 */}
                <TextBox label="Keywords" name="keywords" value={formData.keywords} onChange={handleChange} onBlur={handleBlur} error={fieldErrors.keywords} placeholder="lifestyle, vlog, lifestyle vlog, ootd" />

                {/* date, region in a row — budget removed from the campaign builder */}
                <div style={{ display: "flex", gap: "1rem" }}>
                    <TextBox label="Launch Date" name="launchDate" value={formData.launchDate} onChange={handleChange} onBlur={handleBlur} error={fieldErrors.launchDate} type="date" />
                    {/* <TextBox label="Budget (R)" name="budget" value={formData.budget} onChange={handleChange} placeholder="T.B.A" type="number" /> */}
                    {/* region benched for now - still sent to the backend as an empty string */}
                    {/* <TextBox label="Region" name="region" value={formData.region} onChange={handleChange} placeholder="Global" /> */}
                    {/* platform pill toggles - active pill wears its platform's signature colour */}
                <div>
                    <label className="form-label">Channels</label>
                    <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap", marginTop: "0.4rem" }}>
                        {PLATFORMS.map(p => {
                            const selected = formData.platforms.includes(p);
                            return (
                                <PillButton
                                    key={p}
                                    active={selected}
                                    style={selected
                                        ? { backgroundColor: PLATFORM_COLOURS[p], borderColor: PLATFORM_COLOURS[p], color: "#0b1c30" }
                                        : undefined}
                                    onClick={() => togglePlatform(p)}
                                >
                                    {p.toUpperCase()}
                                </PillButton>
                            );
                        })}
                    </div>
                    {/* pill error stuff */}
                    {fieldErrors.platforms && <p className="field-error">{fieldErrors.platforms}</p>}

                </div>
                </div>



                {/* one follower slider per selected channel and the slider should widen if >1mill I hope*/}
                {PLATFORMS.filter(p => formData.platforms.includes(p)).map(p => {
                    const { lo, hi } = sliderWindow(formData.platformFollowerRanges[p]);
                    return (
                        <div key={p} style={{ "--slider-colour": PLATFORM_COLOURS[p] }}>
                            <Slider
                                label={`${p.toUpperCase()} ${FOLLOWER_TERM[p]} COUNT`}
                                min={lo}
                                max={hi}
                                step={10000}
                                editable
                                value={formData.platformFollowerRanges[p]}
                                onValueChange={(val) => setFormData(prev => ({
                                    ...prev,
                                    platformFollowerRanges: { ...prev.platformFollowerRanges, [p]: val },
                                }))}
                            />
                        </div>
                    );
                })}

                {/* shows validation error if something is wrong */}
                {error && <p className="error-text">{error}</p>}

                {/* cancel goes back, next moves to step 2 */}
                <div style={{ display: "flex", justifyContent: "space-between", marginTop: "0.5rem" }}>
                    <button className="btn-secondary" onClick={() => navigate("/")}>← CANCEL</button>
                    <button className="btn-primary" onClick={handleNext}>NEXT: DIAL IN THE VIBE →</button>
                </div>

            </Container>
        </div>
    );
}