import { useState, useEffect } from "react";
import { useLocation } from "react-router-dom";
import { ExitButton } from "../components/screen elements/Exit";
import Container from "../components/screen elements/Container";
import EmotionHeatmap from "../components/screen elements/EmotionHeatmap";
import { fetchCreatorEmotionHeatmap } from "../controllers/creatorController";
import { clampPercent, formatScore, formatPercent } from "../utils/formatters";

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

export default function CreatorProfilePage() {
    const location = useLocation();
    const { creator, campaign } = location.state ?? {};

    const [heatmap, setHeatmap] = useState(null);
    const [heatmapLoading, setHeatmapLoading] = useState(true);
    const [heatmapError, setHeatmapError] = useState("");

    useEffect(() => {
        if (!creator?.id) {
            setHeatmapLoading(false);
            return;
        }

        setHeatmapLoading(true);
        setHeatmapError("");
        fetchCreatorEmotionHeatmap(creator.id)
            .then(setHeatmap)
            .catch(() => setHeatmapError("Could not load the emotion heatmap for this creator."))
            .finally(() => setHeatmapLoading(false));
    }, [creator?.id]);

    if (!creator) {
        return (
            <div style={{ position: "relative", padding: "2rem" }}>
                <ExitButton />
                <h1>No creator data found.</h1>
            </div>
        );
    }

    const emotionEntries = EMOTION_KEYS
        .map((key) => [key, creator.emotionalProfile?.[key] ?? 0])
        .sort(([, a], [, b]) => b - a);

    const topVibes = emotionEntries
        .filter(([, value]) => value > 0)
        .slice(0, 3)
        .map(([key]) => key.toUpperCase());

    const totalFollowers = creator.platforms.reduce((sum, p) => sum + p.followers, 0);

    return (
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />

            {/* big ol name and bio details */}
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginBottom: "2rem", flexWrap: "wrap", gap: "1rem" }}>
                <div>
                    <h1 style={{ margin: 0, fontFamily: "var(--custom-heading)", fontWeight: "900", color: "#1F2330" }}>
                        {creator.name}
                    </h1>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "#1F2330", marginTop: "0.25rem" }}>
                        {creator.age} | {creator.gender} | {creator.country}
                    </p>
                </div>
                <div style={{ textAlign: "right" }}>
                    <span style={{
                        display: "inline-block",
                        padding: "0.75rem 1.5rem",
                        backgroundColor: "#F4B628",
                        border: "3px solid #1F2330",
                        borderRadius: "999px",
                        boxShadow: "4px 4px 0 #1F2330",
                        fontFamily: "var(--custom-heading)",
                        fontWeight: "900",
                        fontSize: "1.5rem",
                        color: "#1F2330",
                    }}>
                        {formatScore(creator.vibeMatchScore)} MATCH
                    </span>
                    {campaign && (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#1F2330", marginTop: "0.5rem" }}>
                            with {campaign.campaignName}
                        </p>
                    )}
                </div>
            </div>

            <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: "1.5rem" }}>

                {/* platforms */}
                <Container>
                    <p className="form-label">PLATFORMS</p>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#888", marginBottom: "1rem" }}>
                        {totalFollowers.toLocaleString()} total followers
                    </p>
                    {creator.platforms.map(p => (
                        <div key={p.name} style={{
                            display: "flex",
                            justifyContent: "space-between",
                            alignItems: "center",
                            padding: "0.75rem 1rem",
                            border: "2px solid #1F2330",
                            borderRadius: "12px",
                            marginBottom: "0.5rem",
                            backgroundColor: "var(--input-bg)",
                        }}>
                            <div>
                                <p style={{ fontFamily: "var(--custom-heading)", fontWeight: "700", fontSize: "14px", color: "#1F2330", margin: 0 }}>{p.name}</p>
                                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#555", margin: 0 }}>{p.handle}</p>
                            </div>
                            <span className="pill" style={{ fontWeight: "700" }}>
                                {p.followers.toLocaleString()}
                            </span>
                        </div>
                    ))}
                </Container>

                {/* top vibes */}
                <Container>
                    <p className="form-label">TOP VIBES</p>
                    <div style={{ display: "flex", flexWrap: "wrap", gap: "0.5rem", marginTop: "0.5rem" }}>
                        {topVibes.map(v => (
                            <span key={v} className="pill" style={{ backgroundColor: "#1F2330", color: "#fff", fontWeight: "700" }}>
                                {v}
                            </span>
                        ))}
                    </div>
                    {campaign && (
                        <>
                            <p className="form-label" style={{ marginTop: "1.5rem" }}>MATCHED TO</p>
                            <p style={{ fontFamily: "var(--custom-heading)", fontWeight: "700", fontSize: "15px", color: "#1F2330" }}>
                                {campaign.campaignName}
                            </p>
                            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#555" }}>
                                {campaign.brand} · {campaign.launchDate}
                            </p>
                        </>
                    )}
                </Container>
            </div>

            {/* emotion breakdown */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <p className="form-label" style={{ marginBottom: "1rem" }}>EMOTION BREAKDOWN</p>
                    {emotionEntries.map(([k, value]) => (
                        <div key={k} style={{ marginBottom: "0.75rem" }}>
                            <div style={{ display: "flex", justifyContent: "space-between", marginBottom: "0.25rem" }}>
                                <span style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#1F2330", textTransform: "uppercase" }}>
                                    {k}
                                </span>
                                <span style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#1F2330", fontWeight: "700" }}>
                                    {formatPercent(value)}
                                </span>
                            </div>
                            <div className="progress-track">
                                <div
                                    className="progress-fill"
                                    style={{ width: `${clampPercent(value)}%` }}
                                />
                            </div>
                        </div>
                    ))}
                </Container>
            </div>

            {/* emotion heatmap */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <p className="form-label" style={{ marginBottom: "0.25rem" }}>EMOTION HEATMAP</p>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#888", marginBottom: "1rem" }}>
                        how each emotion shows up across this creator's analysed content
                    </p>
                    {heatmapLoading && (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "#888" }}>
                            Loading heatmap...
                        </p>
                    )}
                    {!heatmapLoading && heatmapError && (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "#c0392b" }}>
                            {heatmapError}
                        </p>
                    )}
                    {!heatmapLoading && !heatmapError && (
                        <EmotionHeatmap heatmap={heatmap} />
                    )}
                </Container>
            </div>
        </div>
    );
}
