/**
 * Keeps required legacy review on the same form and validation as ordinary edits.
 * Confirmation may save unchanged strengths because review itself is required
 * before the campaign can use the current emotion model.
 *
 * @author Gabriel Chetty
 */
import CampaignEmotionForm from "./CampaignEmotionForm";

export default function CampaignEmotionReview({ campaign, onSaved }) {
    return <section className="page-narrow emotion-colours">
        <h1>Review campaign emotions</h1>
        <p>Your saved eight-emotion targets have been preserved. Confirm or edit these independent strengths before matching.</p>
        <CampaignEmotionForm key={campaign.id} campaign={campaign} reviewRequired onSaved={onSaved} />
    </section>;
}
