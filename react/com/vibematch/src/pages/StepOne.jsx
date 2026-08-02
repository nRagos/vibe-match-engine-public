import { useState } from "react";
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
    Instagram: "#a855f7",  // purple
    TikTok:    "#2dd4bf",  // teal
    YouTube:   "#ef4444",  // red
};
// youtube people are subscribers, everyone else is followers
const FOLLOWER_TERM = { Instagram: "FOLLOWER", TikTok: "FOLLOWER", YouTube: "SUBSCRIBER" };

// slider window: snap outward to the surrounding millions, so a typed 1.25M min
// gives you a [1M, 2M] slider instead of a thumb glued to the right edge.
// derived straight from the committed [min, max] on purpose - no separate state
// to keep in sync, and floor/ceil landing on an exact million don't move the
// window mid-drag
const MILLION = 1_000_000;
function sliderWindow([min, max]) {
    const lo = Math.floor(min / MILLION) * MILLION;
    const hi = Math.max(Math.ceil(max / MILLION) * MILLION, lo + MILLION);
    return { lo, hi };
}

// which check belongs to which box. keeps handleBlur from turning into a switch
// statement the size of a small country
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
    // which boxes the user has actually visited - no point yelling about a field
    // they havent even reached yet
    const [touched, setTouched] = useState({});

    // updates whichever field the user typed in.
    // functional update (prev => ...) instead of reading the closed-over formData -
    // otherwise two updates landing in the same tick can clobber each other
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

    // toggles a platform in/out of the selected list - selecting one seeds its
    // slider range, deselecting drops the range and the slider vanishes with it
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
        // platforms once, we re-check on every click instead
        if (touched.platforms) {
            setFieldErrors(prev => ({ ...prev, platforms: validatePlatforms(nextPlatforms) }));
        }
    }

    // the safety net. blur catches things early but Next is what actually blocks you,
    // and it lights up every unhappy field at once instead of one at a time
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

                {/* comma-separated keywords - "lifestyle, vlog, lifestyle vlog" splits into 3.
                    fussiest field on the page, see validateKeywords for why */}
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
                    {/* pills cant show their own error like a TextBox can, so it goes here */}
                    {fieldErrors.platforms && <p className="field-error">{fieldErrors.platforms}</p>}

                </div>
                </div>



                {/* one follower slider per selected channel - pick a platform, get its slider.
                    rendered in PLATFORMS order so the list doesn't jump around as you click.
                    min/max are typeable now, so the window widens to whatever millions the
                    typed numbers land in instead of always being stuck at 0-1,000,000 */}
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
                    <button className="btn-secondary" onClick={() => navigate(-1)}>← CANCEL</button>
                    <button className="btn-primary" onClick={handleNext}>NEXT: BUILD THE VIBE →</button>
                </div>

            </Container>
        </div>
    );
}