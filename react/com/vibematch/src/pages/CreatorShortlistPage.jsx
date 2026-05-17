import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import { exportAsTxt, exportAsCsv, exportAsXlsx } from "../utils/exportCreators";
import { useState, useEffect } from "react";
import LoadingPage from "./LoadingPage";
import { fetchCreatorsForCampaign } from "../controllers/campaignController";

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

// mock creators — will be replaced with real API data when backend is ready
const MOCK_CREATORS = [
    {
        id: 1,
        name: "Jordan Lee",
        age: 24,
        gender: "Non-binary",
        country: "USA",
        platforms: [
            { name: "Instagram", handle: "@jordanlee", followers: 125000 },
            { name: "TikTok", handle: "@jordan.lee", followers: 340000 },
        ],
        emotionalProfile: { excitement: 85, playfulness: 70, edginess: 90, serenity: 15, empowerment: 75, warmth: 30, joy: 50, anger: 65, sadness: 10, intensity: 80, inspiration: 55, seriousness: 20 },
        vibeMatchScore: 87,
    },
    {
        id: 2,
        name: "Amara Osei",
        age: 27,
        gender: "Female",
        country: "Ghana",
        platforms: [
            { name: "Instagram", handle: "@amaraosei", followers: 89000 },
            { name: "YouTube", handle: "@amara.osei", followers: 210000 },
        ],
        emotionalProfile: { excitement: 70, playfulness: 80, edginess: 50, serenity: 40, empowerment: 90, warmth: 75, joy: 80, anger: 20, sadness: 35, intensity: 60, inspiration: 80, seriousness: 30 },
        vibeMatchScore: 74,
    },
    {
        id: 3,
        name: "Kai Nakamura",
        age: 22,
        gender: "Male",
        country: "Japan",
        platforms: [
            { name: "TikTok", handle: "@kai.nkm", followers: 670000 },
        ],
        emotionalProfile: { excitement: 95, playfulness: 85, edginess: 80, serenity: 10, empowerment: 65, warmth: 20, joy: 70, anger: 75, sadness: 5, intensity: 90, inspiration: 45, seriousness: 10 },
        vibeMatchScore: 92,
    },
    {
        id: 4,
        name: "Sofia Reyes",
        age: 30,
        gender: "Female",
        country: "Mexico",
        platforms: [
            { name: "Instagram", handle: "@sofiareyes", followers: 450000 },
            { name: "Substack", handle: "@sofia.reyes", followers: 12000 },
        ],
        emotionalProfile: { excitement: 60, playfulness: 55, edginess: 30, serenity: 70, empowerment: 80, warmth: 90, joy: 75, anger: 15, sadness: 45, intensity: 40, inspiration: 85, seriousness: 50 },
        vibeMatchScore: 68,
    },
];

export default function CreatorShortlistPage() {
    const location = useLocation();
    const navigate = useNavigate();
    const campaign = location.state.campaign;
    const [creators, setCreators] = useState([]);
    const [loading, setLoading] = useState(true);

    useEffect(() => {
    fetchCreatorsForCampaign(campaign.id)
        .then(data => {
            setCreators(data);
            setLoading(false);
        });
                    }, [campaign.id]);

    // gets top vibes from emotion scores
    const ep = campaign.emotionalProfile ?? {};
    const topVibes = EMOTION_KEYS
        .filter(k => ep[k] > 0)
        .sort((a, b) => ep[b] - ep[a])
        .slice(0, 2)
        .map(k => k.toUpperCase());

        if (loading) return <LoadingPage />;
    return (             
        
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />
            <h1>Creator Shortlist</h1>

            {/* campaign info card */}
            <Container>
                <h2 style={{ color: "#1F2330" }}>{campaign.campaignName} — {campaign.brand}</h2>
                <p>Status: {campaign.status ?? "NEW"}</p>
                <p>Launch Date: {campaign.launchDate}</p>
                <p>Platforms: {campaign.platforms.join(", ")}</p>
                <p>Budget: {campaign.budget ? `R${campaign.budget}` : "T.B.A"}</p>
                <p>Creators Matched: {MOCK_CREATORS.length}</p>
                <div style={{ display: "flex", flexWrap: "wrap", gap: "0.5rem", marginTop: "0.5rem" }}>
                    {EMOTION_KEYS.map(k => (
                        <span key={k} className="pill">{k.toUpperCase()}: {ep[k] ?? 0}</span>
                    ))}
                </div>
            </Container>

            {/* export buttons */}
            <div style={{ display: "flex", gap: "0.75rem", marginTop: "1.5rem", flexWrap: "wrap" }}>
                <button className="btn-secondary" onClick={() => exportAsTxt(MOCK_CREATORS, campaign.campaignName)}>
                    Export TXT
                </button>
                <button className="btn-secondary" onClick={() => exportAsCsv(MOCK_CREATORS, campaign.campaignName)}>
                    Export CSV
                </button>
                <button className="btn-secondary" onClick={() => exportAsXlsx(MOCK_CREATORS, campaign.campaignName)}>
                    Export XLSX
                </button>
            </div>

            {/* creator grid */}
            <div className="campaign-grid" style={{ marginTop: "2rem" }}>
                {MOCK_CREATORS.map(creator => (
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
