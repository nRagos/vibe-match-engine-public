import { useState } from "react";
import Container from "../components/screen elements/Container";
import TextBox from "../components/screen elements/TextBox";
import PillButton from "../components/screen elements/PillButton";
import Slider from "../components/screen elements/Slider";
import { useNavigate } from "react-router-dom";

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

export default function StepOne({ formData, setFormData, onNext }) {
    const navigate = useNavigate();
    const [error, setError] = useState(null);

    // updates whichever field the user typed in.
    // functional update (prev => ...) instead of reading the closed-over formData -
    // otherwise two updates landing in the same tick can clobber each other
    function handleChange(e) {
        setFormData(prev => ({ ...prev, [e.target.name]: e.target.value }));
    }

    // toggles a platform in/out of the selected list - selecting one seeds its
    // slider range, deselecting drops the range and the slider vanishes with it
    function togglePlatform(platform) {
        setFormData(prev => {
            const already = prev.platforms.includes(platform);
            const nextRanges = { ...prev.platformFollowerRanges };
            if (already) {
                delete nextRanges[platform];
            } else {
                nextRanges[platform] = [0, 1000000]; // fresh slider starts wide open
            }
            return {
                ...prev,
                platforms: already
                    ? prev.platforms.filter(p => p !== platform)
                    : [...prev.platforms, platform],
                platformFollowerRanges: nextRanges,
            };
        });
    }

    // checks all fields before allowing user to proceed to step 2
    function validate() {
        if (!formData.campaignName.trim()) return "Campaign name is required.";
        if (!formData.brand.trim()) return "Brand is required.";
        if (formData.description.length > 400) return "Description must be under 400 characters.";
        if (!formData.launchDate) return "Launch date is required.";
        if (new Date(formData.launchDate) < new Date().setHours(0, 0, 0, 0)) return "Launch date must be today or in the future.";
        // budget removed from the campaign builder
        // if (formData.budget && Number(formData.budget) <= 0) return "Budget must be a positive number.";
        if (formData.platforms.length === 0) return "Please select at least one channel.";
        return null;
    }

    function handleNext() {
        const err = validate();
        if (err) {
            setError(err);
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
                    <TextBox label="Campaign Name" name="campaignName" value={formData.campaignName} onChange={handleChange} placeholder="e.g. Atmosphere SS25" />
                    <TextBox label="Brand" name="brand" value={formData.brand} onChange={handleChange} placeholder="e.g. Adidas Originals" />
                </div>

                {/* full width description textarea */}
                <TextBox label="Campaign Description" name="description" value={formData.description} onChange={handleChange} placeholder="A few sentences about what we're launching, the audience, and the feeling we want it to give people..." multiline />

                {/* comma-separated keywords - "lifestyle, vlog, lifestyle vlog" splits into 3 */}
                <TextBox label="Keywords" name="keywords" value={formData.keywords} onChange={handleChange} placeholder="lifestyle, vlog, lifestyle vlog, ootd" />

                {/* date, region in a row — budget removed from the campaign builder */}
                <div style={{ display: "flex", gap: "1rem" }}>
                    <TextBox label="Launch Date" name="launchDate" value={formData.launchDate} onChange={handleChange} type="date" />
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