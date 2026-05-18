import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import { exportAsTxt, exportAsCsv, exportAsXlsx } from "../utils/exportCreators";
import { useState, useEffect } from "react";
import LoadingPage from "./LoadingPage";
import { runMatchingForCampaign } from "../controllers/campaignController";
import { formatPercent } from "../utils/formatters";

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

export default function CreatorShortlistPage() {
    const location = useLocation();
    const navigate = useNavigate();
    const campaign = location.state?.campaign;
    const [creators, setCreators] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");

    useEffect(() => {
        if (!campaign?.id) {
            setError("Select a campaign before viewing its shortlist.");
            setLoading(false);
            return;
        }

        setLoading(true);
        setError("");
        runMatchingForCampaign(campaign.id)
            .then((matchedCreators) => {
                setCreators(matchedCreators);
                if (matchedCreators.length === 0) {
                    setError("No creators meet this campaign's threshold yet.");
                }
            })
            .catch(() => setError("Could not run matching for this campaign."))
            .finally(() => setLoading(false));
    }, [campaign?.id]);

    // gets top vibes from emotion scores
    const ep = campaign.emotionalProfile ?? {};
    const topVibes = EMOTION_KEYS
        .filter(k => ep[k] > 0)
        .sort((a, b) => ep[b] - ep[a])
        .slice(0, 2)
        .map(k => k.toUpperCase());

    if (loading) return <LoadingPage />;
    if (!campaign) {
        return (
            <div style={{ position: "relative", padding: "2rem" }}>
                <ExitButton />
                <h1>Creator Shortlist</h1>
                <p>{error}</p>
            </div>
        );
    }

    return (             
        
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />
            <h1>Creator Shortlist</h1>
            {error && <p style={{ color: "#c0392b" }}>{error}</p>}

            {/* campaign info card */}
            <Container>
                <h2 style={{ color: "#1F2330" }}>{campaign.campaignName} — {campaign.brand}</h2>
                <p>Status: {campaign.status ?? "NEW"}</p>
                <p>Launch Date: {campaign.launchDate}</p>
                <p>Platforms: {campaign.platforms.join(", ")}</p>
                <p>Budget: {campaign.budget ? `R${campaign.budget}` : "T.B.A"}</p>
                <p>Creators Matched: {creators.length}</p>
                <div style={{ display: "flex", flexWrap: "wrap", gap: "0.5rem", marginTop: "0.5rem" }}>
                    {EMOTION_KEYS.map(k => (
                        <span key={k} className="pill">{k.toUpperCase()}: {formatPercent(ep[k] ?? 0)}</span>
                    ))}
                </div>
            </Container>

            {/* export buttons */}
            <div style={{ display: "flex", gap: "0.75rem", marginTop: "1.5rem", flexWrap: "wrap" }}>
                <button className="btn-secondary" onClick={() => exportAsTxt(creators, campaign.campaignName)}>
                    Export TXT
                </button>
                <button className="btn-secondary" onClick={() => exportAsCsv(creators, campaign.campaignName)}>
                    Export CSV
                </button>
                <button className="btn-secondary" onClick={() => exportAsXlsx(creators, campaign.campaignName)}>
                    Export XLSX
                </button>
            </div>

            {/* creator grid */}
            <div className="campaign-grid" style={{ marginTop: "2rem" }}>
                {creators.map(creator => (
                    <CreatorCard
                        key={creator.id}
                        creator={creator}
                        onClick={() => navigate('/creatorprofile', { state: { creator, campaign } })}
                    />
                ))}
            </div>
        </div>
    );
}
