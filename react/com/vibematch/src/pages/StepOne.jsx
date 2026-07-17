import { useState } from "react";
import Container from "../components/screen elements/Container";
import TextBox from "../components/screen elements/TextBox";
import PillButton from "../components/screen elements/PillButton";
import Slider from "../components/screen elements/Slider";
import { useNavigate } from "react-router-dom";

const PLATFORMS = ["Instagram", "TikTok", "YouTube"];//, "Twitch", "Substack", "Pinterest"];

export default function StepOne({ formData, setFormData, onNext }) {
    const navigate = useNavigate();
    const [error, setError] = useState(null);

    // updates whichever field the user typed in.
    // functional update (prev => ...) instead of reading the closed-over formData -
    // otherwise two updates landing in the same tick can clobber each other
    function handleChange(e) {
        setFormData(prev => ({ ...prev, [e.target.name]: e.target.value }));
    }

    // toggles a platform in/out of the selected list
    function togglePlatform(platform) {
        setFormData(prev => {
            const already = prev.platforms.includes(platform);
            return {
                ...prev,
                platforms: already
                    ? prev.platforms.filter(p => p !== platform)
                    : [...prev.platforms, platform]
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

                {/* date, region in a row — budget removed from the campaign builder */}
                <div style={{ display: "flex", gap: "1rem" }}>
                    <TextBox label="Launch Date" name="launchDate" value={formData.launchDate} onChange={handleChange} type="date" />
                    {/* <TextBox label="Budget (R)" name="budget" value={formData.budget} onChange={handleChange} placeholder="T.B.A" type="number" /> */}
                    <TextBox label="Region" name="region" value={formData.region} onChange={handleChange} placeholder="Global" />
                    {/* platform pill toggles */}
                <div>
                    <label className="form-label">Channels</label>
                    <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap", marginTop: "0.4rem" }}>
                        {PLATFORMS.map(p => (
                            <PillButton key={p} active={formData.platforms.includes(p)} onClick={() => togglePlatform(p)}>
                                {p.toUpperCase()}
                            </PillButton>
                        ))}
                    </div>
                    
                </div>
                </div>

                

                {/* dual handle slider for follower count range holy moly*/}
                <Slider
                    label="Follower Count"
                    min={0}
                    max={1000000}
                    step={10000}
                    value={formData.followerRange}
                    onValueChange={(val) => setFormData(prev => ({ ...prev, followerRange: val }))}
                />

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