



export function GeneralCard({ title, content, backgroundColor }) {
    return (
        <div className="campaign-card" style={{ backgroundColor: backgroundColor ?? "var(--container-bg)" }}>
            <h2 style={{ 
                fontFamily: "var(--custom-heading)", 
                fontSize: "36px", 
                color: "black", 
                marginBottom: "0.5rem", 
                fontWeight: "900",
                //textShadow: "var(--heading-border)"
            }}
                >
                    {title}
            </h2>
            <p style={{ 
                fontFamily: "var(--custom-body)", 
                fontSize: "16px", 
                color: "black",
                //textShadow: "var(--custom-shadow)" 
            }}
                >
                    {content}
            </p>
        </div>
    );
}

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

export function CampaignCard({ campaignName, brand, launchDate, color, onClick, status = "NEW", creators = "—", emotionalProfile = {} }) {
    // derive the top 2 emotions by score to show as vibe pills
    const topVibes = EMOTION_KEYS
        .filter(k => emotionalProfile[k] > 0)
        .sort((a, b) => emotionalProfile[b] - emotionalProfile[a])
        .slice(0, 2)
        .map(k => k.toUpperCase());

    return (
        <div className="campaign-card" style={{ backgroundColor: color, cursor: "pointer" }} onClick={onClick}>
            <div style={{ display: "flex", justifyContent: "space-between" }}>
                <span className="pill">{status}</span>
                <span className="form-label">{launchDate}</span>
            </div>
            <h2 style={{ fontFamily: "var(--custom-heading)", fontWeight: "900" }}>{campaignName}</h2>
            <p className="form-label">{brand.toUpperCase()}</p>
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-end", marginTop: "1rem" }}>
                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                    {topVibes.map(v => <span key={v} className="pill">{v}</span>)}
                </div>
                <div>
                    <span style={{ fontFamily: "var(--custom-heading)", fontWeight: "900", fontSize: "2rem" }}>{creators}</span>
                    <p className="form-label">CREATORS</p>
                </div>
            </div>
        </div>
    );
}

export function CreatorCard({ creator, onClick }) {
    // top 2 emotions by score
    const topVibes = Object.entries(creator.emotionalProfile ?? {})
        .filter(([, v]) => v > 0)
        .sort(([, a], [, b]) => b - a)
        .slice(0, 2)
        .map(([k]) => k.toUpperCase());

    return (
        <div className="campaign-card" style={{ backgroundColor: "var(--container-bg)", cursor: "pointer" }} onClick={onClick}>

            {/* vibe match score badge top right */}
            <div style={{ display: "flex", justifyContent: "flex-end" }}>
                <span className="pill" style={{ backgroundColor: "#F4B628", fontWeight: "700" }}>
                    {formatScore(creator.vibeMatchScore)} MATCH
                </span>
            </div>

            <h2 style={{ fontFamily: "var(--custom-heading)", fontWeight: "900", color: "#1F2330" }}>{creator.name}</h2>

            {/* platforms with handle and follower count */}
            {creator.platforms.map(p => (
                <p key={p.name} style={{ fontFamily: "var(--custom-body)", fontSize: "13px", color: "#1F2330", margin: "0.2rem 0" }}>
                    {p.name} · {p.handle} · {p.followers.toLocaleString()} followers
                </p>
            ))}

            {/* top vibe pills */}
            <div style={{ display: "flex", gap: "0.5rem", marginTop: "0.75rem", flexWrap: "wrap" }}>
                {topVibes.map(v => <span key={v} className="pill">{v}</span>)}
            </div>
        </div>
    );
}
import { formatScore } from "../../utils/formatters";
