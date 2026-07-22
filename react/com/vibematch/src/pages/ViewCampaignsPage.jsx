import { ExitButton } from "../components/screen elements/Exit";
import { CampaignCard } from "../components/screen elements/Card";
import { useNavigate } from "react-router-dom";
import { useEffect, useState } from "react";
import { fetchCampaigns } from "../controllers/campaignController";
import LoadingPage from "./LoadingPage";


export default function ViewCampaignsPage() {
    const navigate = useNavigate();
    const [campaigns, setCampaigns] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");

    useEffect(() => {
        fetchCampaigns()
            .then(setCampaigns)
            .catch(() => setError("Could not load campaigns."))
            .finally(() => setLoading(false));
    }, []);

    if (loading) return <LoadingPage />;

    return (

        <div style={{ position: "relative" }}>
            {/* nudged up a smidge so the x stops headbutting the top-right card */}
            <ExitButton style={{ top: "-0.3rem" }} />
            <h1> View Campaigns </h1>
            {error && <p className="error-text">{error}</p>}


            <div className="campaign-grid">
                {campaigns.map((campaign) => (
                    <CampaignCard key={campaign.id} {...campaign} onClick={() => navigate('/creatorshortlist', { state: { campaign } })} />
                ))}
            </div>

        </div>
    );
}
