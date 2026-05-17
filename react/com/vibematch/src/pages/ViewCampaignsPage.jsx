import { ExitButton } from "../components/screen elements/Exit";
import { CampaignCard } from "../components/screen elements/Card";
import {useNavigate } from "react-router-dom";

const CARD_COLORS = ["var(--card-coral)", "var(--card-amber)", "var(--card-teal)", "var(--card-sage)", "var(--card-slate)", "var(--card-purple)"];

// mock campaigns using the same structure as formData in NewCampaignPage
const MOCK_CAMPAIGNS = [
    {
        id: 1,
        campaignName: "Atmosphere SS25",
        brand: "Adidas",
        description: "A bold summer campaign for the streets.",
        launchDate: "2025-08-12",
        budget: "50000",
        region: "Global",
        followerRange: [10000, 500000],
        platforms: ["Instagram", "TikTok"],
        emotionalProfile: { excitement: 80, playfulness: 60, edginess: 90, serenity: 10, empowerment: 70, warmth: 20, joy: 55, anger: 70, sadness: 10, intensity: 75, inspiration: 40, seriousness: 15 },
    },
    {
        id: 2,
        campaignName: "Sunrise Edition",
        brand: "Red Bull",
        description: "Energy and optimism for the morning crowd.",
        launchDate: "2025-09-02",
        budget: "80000",
        region: "Europe",
        followerRange: [50000, 1000000],
        platforms: ["YouTube", "Instagram"],
        emotionalProfile: { excitement: 90, playfulness: 75, edginess: 40, serenity: 20, empowerment: 85, warmth: 60, joy: 80, anger: 30, sadness: 15, intensity: 70, inspiration: 80, seriousness: 10 },
    },
    {
        id: 3,
        campaignName: "Quiet Run",
        brand: "Nike",
        description: "Mindful movement for the everyday athlete.",
        launchDate: "2025-09-21",
        budget: "120000",
        region: "USA",
        followerRange: [100000, 2000000],
        platforms: ["Instagram", "Substack"],
        emotionalProfile: { excitement: 30, playfulness: 20, edginess: 10, serenity: 90, empowerment: 80, warmth: 70, joy: 65, anger: 10, sadness: 50, intensity: 25, inspiration: 75, seriousness: 60 },
    },
];

export default function ViewCampaignsPage() {
    const navigate = useNavigate();

    return (
        
        <div style={{ position: "relative" }}>
            <ExitButton />
            <h1> View Campaigns </h1>
           

            <div className="campaign-grid">
    {MOCK_CAMPAIGNS.map((campaign, index) => (
        <CampaignCard key={campaign.id} {...campaign} color={CARD_COLORS[index % CARD_COLORS.length]} onClick={() => navigate('/creatorshortlist', { state: { campaign } })} />
    ))}
           </div>

        </div>
    );
}