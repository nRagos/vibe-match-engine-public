/**
 * Hosts the shared emotion form in a modal with guarded dismissal.
 * Close requests pass through the form's unsaved-change check; saving temporarily
 * blocks dismissal and focus returns to the opener when the editor closes.
 *
 * @author Gabriel Chetty
 */
import { useRef, useState } from "react";
import Modal from "./screen elements/Modal";
import CampaignEmotionForm from "./CampaignEmotionForm";

export default function CampaignEmotionEditor({ campaign, onSaved, onClose }) {
    const form = useRef(null);
    const [saving, setSaving] = useState(false);
    return <Modal open title="Edit campaign emotions" subtitle={campaign.campaignName} closeDisabled={saving}
        onClose={() => form.current?.requestClose()}>
        <CampaignEmotionForm key={campaign.id} ref={form} campaign={campaign} onSavingChange={setSaving} onCancel={onClose}
            onSaved={(updated, changes) => { onSaved(updated, changes); onClose(); }} />
    </Modal>;
}
