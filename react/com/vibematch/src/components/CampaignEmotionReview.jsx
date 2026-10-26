import CampaignEmotionForm from "./CampaignEmotionForm";

export default function CampaignEmotionReview({ campaign, onSaved }) {
    return <section className="page-narrow emotion-colours">
        <h1>Review campaign emotions</h1>
        <p>Your saved eight-emotion targets have been preserved. Confirm or edit these independent strengths before matching.</p>
        <CampaignEmotionForm key={campaign.id} campaign={campaign} reviewRequired onSaved={onSaved} />
    </section>;
}
