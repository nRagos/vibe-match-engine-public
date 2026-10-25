import { useState } from "react";
import PlutchikWheel from "./screen elements/PlutchikWheel";
import { EMOTION_KEYS, validateSuggestedProfile } from "./screen elements/emotionHeatmapConfig";
import { reviewCampaignEmotions, suggestVibeWeights } from "../controllers/campaignController";

export default function CampaignEmotionReview({ campaign, onSaved }) {
    const [profile, setProfile] = useState(campaign.emotionalProfile);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    async function act(suggest) {
        if (busy) return;
        setBusy(true); setError("");
        try {
            if (suggest) {
                const result = await suggestVibeWeights(campaign.description || campaign.campaignName);
                if (!result.usable) throw new Error(result.rejectionReason);
                setProfile(validateSuggestedProfile(result.emotionalProfile));
            } else {
                const valid = validateSuggestedProfile(profile);
                onSaved(await reviewCampaignEmotions(campaign.id, valid));
            }
        } catch (failure) { setError(failure.response?.data?.detail || failure.message || "Could not review this campaign."); }
        finally { setBusy(false); }
    }
    return <section className="page-narrow emotion-colours">
        <h1>Review campaign emotions</h1>
        <p>Your saved eight-emotion targets have been preserved. Confirm or edit these independent strengths before matching.</p>
        <fieldset disabled={busy} style={{ border: 0, padding: 0 }}>
            <PlutchikWheel values={profile} readOnly={busy} onChange={(key, value) => setProfile(previous => ({ ...previous, [key]: value }))} />
            <div className="timeline-legend">{EMOTION_KEYS.map(key => <span key={key}>{key} {Math.round(profile[key] || 0)}%</span>)}</div>
            <div className="provider-view-toggle">
                <button type="button" className="btn-secondary" onClick={() => act(true)}>Suggest weights from brief</button>
                <button type="button" className="btn-primary" onClick={() => act(false)}>{busy ? "Saving..." : "Confirm strengths & continue"}</button>
            </div>
        </fieldset>
        {error && <p role="alert" className="error-text">{error}</p>}
    </section>;
}
