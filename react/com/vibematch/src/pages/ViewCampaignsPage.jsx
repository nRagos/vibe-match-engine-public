import { ExitButton } from "../components/screen elements/Exit";
import { CampaignCard } from "../components/screen elements/Card";
import {useNavigate } from "react-router-dom";
import { useEffect, useState } from "react";
import { fetchCampaigns } from "../controllers/campaignController";
import LoadingPage from "./LoadingPage";

const CARD_COLORS = ["var(--card-coral)", "var(--card-amber)", "var(--card-teal)", "var(--card-sage)", "var(--card-slate)", "var(--card-purple)"];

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
            <ExitButton />
            <h1> View Campaigns </h1>
            {error && <p style={{ color: "#c0392b" }}>{error}</p>}
           

            <div className="campaign-grid">
    {campaigns.map((campaign, index) => (
        <CampaignCard key={campaign.id} {...campaign} color={CARD_COLORS[index % CARD_COLORS.length]} onClick={() => navigate('/creatorshortlist', { state: { campaign } })} />
    ))}
           </div>

        </div>
    );
}
