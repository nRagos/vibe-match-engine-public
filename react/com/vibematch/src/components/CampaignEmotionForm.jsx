/**
 * Shares saved-emotion editing between the modal and required legacy review.
 * Draft strengths and accepted rationale stay local until Save succeeds. Manual
 * edits preserve the original suggestion, while a complete new suggestion replaces it.
 *
 * @author Gabriel Chetty
 */
import { useEffect, useImperativeHandle, useRef, useState } from "react";
import PlutchikWheel from "./screen elements/PlutchikWheel";
import { EMOTION_KEYS, EMOTION_COLOURS } from "./screen elements/emotionHeatmapConfig";
import CampaignRationale from "./CampaignRationale";
import { reviewCampaignEmotions, suggestVibeWeights } from "../controllers/campaignController";
import { acceptCampaignSuggestion } from "../utils/explainability";
import { campaignEmotionsChanged, canEditCampaignEmotions, emotionEditRestriction, parseEmotionDraft, sameSuggestion, validEmotionDraft } from "../utils/campaignEmotions";

export default function CampaignEmotionForm({ campaign, onSaved, onCancel, onSavingChange, reviewRequired = false, ref }) {
    const [draft, setDraft] = useState(() => ({ ...campaign.emotionalProfile }));
    const [suggestion, setSuggestion] = useState(campaign.campaignSuggestion ?? null);
    const [busy, setBusy] = useState(null);
    const [error, setError] = useState("");
    const [discard, setDiscard] = useState(false);
    const activeRequest = useRef(null);
    const revision = useRef(0);
    const alive = useRef(false);
    const keepEditing = useRef(null);
    const cancelButton = useRef(null);
    // Keep raw input strings in the draft so clearing a field does not silently enter zero.
    const profile = parseEmotionDraft(draft);
    const valid = validEmotionDraft(profile);
    const emotionsChanged = campaignEmotionsChanged(campaign, profile);
    const suggestionChanged = !sameSuggestion(suggestion, campaign.campaignSuggestion);
    const dirty = emotionsChanged || suggestionChanged;
    const editable = canEditCampaignEmotions(campaign.status);
    const wheelValues = Object.fromEntries(EMOTION_KEYS.map(key => [key,
        Number.isFinite(profile[key]) ? Math.max(0, Math.min(100, profile[key])) : 0]));

    useEffect(() => {
        alive.current = true;
        return () => { alive.current = false; };
    }, []);
    useEffect(() => { if (discard) keepEditing.current?.focus(); }, [discard]);

    function requestClose() {
        if (activeRequest.current === "saving") return;
        if (!editable) { onCancel?.(); return; }
        if (dirty) setDiscard(true);
        else onCancel?.();
    }
    useImperativeHandle(ref, () => ({ requestClose }));

    async function suggest() {
        if (activeRequest.current || !editable) return;
        const request = ++revision.current;
        activeRequest.current = "suggesting";
        setBusy("suggesting"); setError("");
        const brief = campaign.description || campaign.campaignName;
        try {
            const result = await suggestVibeWeights(brief);
            // Closing the editor or starting a newer request makes this result irrelevant.
            if (!alive.current || request !== revision.current) return;
            if (!result.usable) throw new Error(result.rejectionReason || "Describe a campaign mood before requesting a suggestion.");
            const accepted = acceptCampaignSuggestion(result, brief);
            setDraft({ ...accepted.emotionalProfile });
            setSuggestion(accepted);
        } catch (failure) {
            if (alive.current && request === revision.current)
                setError(failure.response?.data?.detail || failure.response?.data?.error || failure.message || "Could not suggest emotions. Your changes have been kept.");
        } finally {
            if (alive.current && request === revision.current) { activeRequest.current = null; setBusy(null); }
        }
    }

    async function save(event) {
        event.preventDefault();
        if (activeRequest.current || !editable || !valid || (!dirty && !reviewRequired)) return;
        const request = ++revision.current;
        activeRequest.current = "saving";
        setBusy("saving"); setError(""); onSavingChange?.(true);
        try {
            // Omitted metadata preserves the saved suggestion; manual edits do not replace it.
            const updated = await reviewCampaignEmotions(campaign.id, profile, suggestionChanged ? suggestion : null);
            if (alive.current && request === revision.current)
                onSaved(updated, { emotionsChanged: emotionsChanged || reviewRequired });
        } catch (failure) {
            if (alive.current && request === revision.current)
                setError(failure.response?.data?.detail || failure.response?.data?.error || failure.message || "Could not save campaign emotions. Your changes have been kept.");
        } finally {
            if (alive.current && request === revision.current) {
                activeRequest.current = null; setBusy(null); onSavingChange?.(false);
            }
        }
    }

    if (!editable) return <p role="status">{emotionEditRestriction(campaign.status)}</p>;
    return <form className="campaign-emotion-form emotion-colours" onSubmit={save} noValidate>
        <p>Set eight independent emotion strengths from 0 to 100. They do not need to total 100%.</p>
        <p className="explainability-meta">Saving changed strengths clears outdated creator matches. Run matching again when you are ready.</p>
        <fieldset disabled={Boolean(busy)} className="campaign-emotion-fields">
            <PlutchikWheel values={wheelValues} readOnly={Boolean(busy)} onChange={(key, value) => setDraft(previous => ({ ...previous, [key]: value }))} />
            <div className="campaign-emotion-inputs">
                {EMOTION_KEYS.map(key => <label key={key}>
                    <span className="emotion-name"><span className="explanation-emotion-dot" style={{ background: EMOTION_COLOURS[key] }} aria-hidden="true" />{key}</span>
                    <input type="number" min="0" max="100" step="any" className="form-input" aria-label={`${key[0].toUpperCase()}${key.slice(1)} strength`}
                        value={draft[key] ?? ""} aria-invalid={!Number.isFinite(profile[key]) || profile[key] < 0 || profile[key] > 100}
                        onChange={event => setDraft(previous => ({ ...previous, [key]: event.target.value }))} />
                </label>)}
            </div>
            <button type="button" className="btn-secondary" onClick={suggest}>
                {busy === "suggesting" ? "Suggesting…" : "Suggest from campaign brief"}
            </button>
        </fieldset>
        <CampaignRationale suggestion={suggestion} currentStrengths={profile} />
        {!valid && <p role="alert" className="error-text">Set every emotion from 0 to 100, with at least one strength above zero.</p>}
        {error && <p role="alert" className="error-text">{error}</p>}
        {discard && <div className="campaign-emotion-discard" role="alert">
            <p>Discard your unsaved emotion changes?</p>
            <div className="campaign-emotion-actions">
                <button ref={keepEditing} type="button" className="btn-secondary" onClick={() => { setDiscard(false); cancelButton.current?.focus(); }}>Keep editing</button>
                <button type="button" className="btn-primary" onClick={() => onCancel?.()}>Discard changes</button>
            </div>
        </div>}
        <div className="campaign-emotion-actions">
            {onCancel && <button ref={cancelButton} type="button" className="btn-secondary" disabled={busy === "saving"} onClick={requestClose}>Cancel</button>}
            <button type="submit" className="btn-primary" disabled={Boolean(busy) || !valid || (!dirty && !reviewRequired)}>
                {busy === "saving" ? "Saving…" : reviewRequired ? "Confirm strengths & continue" : "Save changes"}
            </button>
        </div>
    </form>;
}
