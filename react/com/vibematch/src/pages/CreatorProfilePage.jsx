import { useState, useEffect } from "react";
import { useLocation } from "react-router-dom";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { ExitButton } from "../components/screen elements/Exit";
import Container from "../components/screen elements/Container";
import EmotionHeatmap from "../components/screen elements/EmotionHeatmap";
import { EMOTION_COLOURS, EMOTION_NOISE_FLOOR } from "../components/screen elements/emotionHeatmapConfig";
import VibeRadar from "../components/screen elements/VibeRadar";
import RainbowWord from "../components/screen elements/RainbowWord";
import PlutchikWheel from "../components/screen elements/PlutchikWheel";
import EmotionTimeline from "../components/screen elements/EmotionTimeline";
import CreatorAvatar from "../components/screen elements/CreatorAvatar";
import CreatorContent from "../components/screen elements/CreatorContent";
import { fetchCreatorEmotionHeatmap, fetchCreatorContent } from "../controllers/creatorController";
import { formatScore } from "../utils/formatters";
import { exportProfileAsTxt, exportProfileAsCsv, exportProfileAsXlsx } from "../utils/exportCreators";

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

// posts per chart view - more than this and you get the pager instead of a squished chart
const WINDOW_SIZE = 20;

export default function CreatorProfilePage() {
    const location = useLocation();
    const { creator, campaign } = location.state ?? {};

    const [heatmapResult, setHeatmapResult] = useState(null);
    const [content, setContent] = useState([]);

    // null means "pinned to newest", so fresh analyses show up on their own
    const [windowEnd, setWindowEnd] = useState(null);

    useEffect(() => {
        if (!creator?.id) return;

        let cancelled = false;
        fetchCreatorEmotionHeatmap(creator.id)
            .then((data) => {
                if (!cancelled) setHeatmapResult({ creatorId: creator.id, data, error: "" });
            })
            .catch(() => {
                if (!cancelled) {
                    setHeatmapResult({
                        creatorId: creator.id,
                        data: null,
                        error: "Could not load the emotion heatmap for this creator.",
                    });
                }
            });

        return () => { cancelled = true; };
    }, [creator?.id]);

    // their shorts for the content grid. same cancelled guard - strict mode double-fires effects
    useEffect(() => {
        if (!creator?.id) return;

        let cancelled = false;
        fetchCreatorContent(creator.id)
            .then((data) => { if (!cancelled) setContent(data); })
            .catch(() => { if (!cancelled) setContent([]); });

        return () => { cancelled = true; };
    }, [creator?.id]);

    const currentHeatmapResult = heatmapResult?.creatorId === creator?.id ? heatmapResult : null;
    const heatmap = currentHeatmapResult?.data ?? null;
    const heatmapError = currentHeatmapResult?.error ?? "";
    const heatmapLoading = Boolean(creator?.id) && currentHeatmapResult === null;

    if (!creator) {
        return (
            <div style={{ position: "relative", padding: "2rem" }}>
                <ExitButton />
                <h1 className="page-heading">No creator data found.</h1>
            </div>
        );
    }

    // drop the noise - a wall of 0% rows tells you nothing
    const emotionEntries = EMOTION_KEYS
        .map((key) => [key, creator.emotionalProfile?.[key] ?? 0])
        .filter(([, value]) => value >= EMOTION_NOISE_FLOOR)
        .sort(([, a], [, b]) => b - a);

    // keys stay lowercase - EMOTION_COLOURS is keyed on that, uppercase is for labels only
    const topVibes = emotionEntries
        .filter(([, value]) => value > 0)
        .slice(0, 3)
        .map(([key]) => key);

    const totalFollowers = creator.platforms.reduce((sum, p) => sum + p.followers, 0);

    // one window shared by timeline + heatmap so both charts show the same slice
    const totalPosts = heatmap?.segments?.length ?? 0;
    const windowEndResolved = windowEnd ?? totalPosts;
    const windowStart = Math.max(0, windowEndResolved - WINDOW_SIZE);
    const postWindow = { start: windowStart, end: windowEndResolved };

    function showOlder() {
        setWindowEnd(Math.max(WINDOW_SIZE, windowEndResolved - WINDOW_SIZE));
    }

    function showNewer() {
        const next = windowEndResolved + WINDOW_SIZE;
        // hitting the newest slice? go back to null so we stay pinned there
        setWindowEnd(next >= totalPosts ? null : next);
    }

    // charts read oldest -> newest, so ‹ digs into history and › comes back toward now
    const pager = !heatmapLoading && !heatmapError && totalPosts > WINDOW_SIZE ? (
        <div className="pager">
            <button className="icon-btn" type="button" onClick={showOlder} disabled={windowStart === 0} aria-label="older posts">
                <ChevronLeft size={16} />
            </button>
            <span>POSTS {windowStart + 1}–{windowEndResolved} OF {totalPosts}</span>
            <button className="icon-btn" type="button" onClick={showNewer} disabled={windowEndResolved >= totalPosts} aria-label="newer posts">
                <ChevronRight size={16} />
            </button>
        </div>
    ) : null;

    return (
        <div style={{ position: "relative", padding: "2rem" }}>
            {/* lifted a bit so it doesn't breathe down the match score's neck */}
            <ExitButton style={{ top: "0.25rem" }} />

            {/* top margin clears the × vertically - this row's right edge is the
                match score, so it can't use .page-heading's horizontal padding */}
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginTop: "1.5rem", marginBottom: "1.5rem", flexWrap: "wrap", gap: "1rem" }}>
                <div style={{ display: "flex", alignItems: "center", gap: "1rem" }}>
                    <CreatorAvatar name={creator.name} src={creator.profileImageUrl} size={72} />
                    <h1 style={{ margin: 0 }}>
                        {creator.name}
                    </h1>
                </div>
                <div style={{ textAlign: "right" }}>
                    {/* no campaign = no score to show. browsing creators straight from
                        View Creators has nothing to match against, and "0.00% match"
                        reads like a real bad grade */}
                    {campaign && (
                        <>
                            {/* RIP the giant yellow pill - now a big number with a tiny label */}
                            <div style={{ display: "flex", alignItems: "baseline", justifyContent: "flex-end", gap: "0.4rem" }}>
                                <span className="match-score" style={{ fontSize: "2rem" }}>
                                    {formatScore(creator.vibeMatchScore)}
                                </span>
                                <span className="form-label" style={{ marginBottom: 0 }}>match</span>
                            </div>
                            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginTop: "0.5rem" }}>
                                with {campaign.campaignName}
                            </p>
                        </>
                    )}
                </div>
            </div>

            {/* grab-and-go copies of everything on this page, shortlist style */}
            <div style={{ display: "flex", gap: "0.75rem", marginBottom: "1.5rem", flexWrap: "wrap" }}>
                <button className="btn-secondary" onClick={() => exportProfileAsTxt(creator, heatmap, campaign?.campaignName)}>
                    Export TXT
                </button>
                <button className="btn-secondary" onClick={() => exportProfileAsCsv(creator, heatmap, campaign?.campaignName)}>
                    Export CSV
                </button>
                <button className="btn-secondary" onClick={() => exportProfileAsXlsx(creator, heatmap, campaign?.campaignName)}>
                    Export XLSX
                </button>
            </div>

            <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: "1.5rem" }}>

                {/* platforms */}
                <Container>
                    <p className="form-label">PLATFORMS</p>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginBottom: "1rem" }}>
                        {totalFollowers.toLocaleString()} total followers
                    </p>
                    {/* one tidy bordered row per platform, styling lives in .list-row now */}
                    {creator.platforms.map(p => (
                        <div key={p.name} className="list-row" style={{ marginBottom: "0.5rem" }}>
                            <div>
                                <p style={{ fontFamily: "var(--custom-heading)", fontWeight: "700", fontSize: "14px", color: "var(--text-h)", margin: 0 }}>{p.name}</p>
                                {/* only link it if there's a real url - our seeded handles go nowhere */}
                                {p.accountUrl ? (
                                    <a
                                        href={p.accountUrl}
                                        target="_blank"
                                        rel="noopener noreferrer"
                                        style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--secondary)", textDecoration: "underline" }}
                                    >
                                        {p.handle} ↗
                                    </a>
                                ) : (
                                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", margin: 0 }}>{p.handle}</p>
                                )}
                            </div>
                            <span className="pill" style={{ fontWeight: "700" }}>
                                {p.followers.toLocaleString()}
                            </span>
                        </div>
                    ))}
                </Container>

                {/* top vibes */}
                <Container>
                    <p className="form-label">TOP <RainbowWord word="VIBES" /></p>
                    <div style={{ display: "flex", flexWrap: "wrap", gap: "0.5rem", marginTop: "0.5rem" }}>
                        {/* each top vibe wears its own emotion colour now instead of plain black */}
                        {topVibes.map(v => (
                            <span key={v} className="pill" style={{ backgroundColor: EMOTION_COLOURS[v], borderColor: EMOTION_COLOURS[v], color: "var(--ink-on-accent)", fontWeight: "700" }}>
                                {v.toUpperCase()}
                            </span>
                        ))}
                    </div>
                    {campaign && (
                        <>
                            <p className="form-label" style={{ marginTop: "1.5rem" }}>MATCHED TO</p>
                            <p style={{ fontFamily: "var(--custom-heading)", fontWeight: "700", fontSize: "15px", color: "var(--text-h)" }}>
                                {campaign.campaignName}
                            </p>
                            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)" }}>
                                {campaign.brand} · {campaign.launchDate}
                            </p>
                        </>
                    )}
                </Container>
            </div>

            {/* the money shot - asked-for vs actual. only when we arrived from a campaign */}
            {campaign && (
                <div style={{ marginTop: "1.5rem" }}>
                    <Container>
                        <p className="form-label" style={{ marginBottom: "0.25rem" }}><RainbowWord word="VIBE" /> MATCH BREAKDOWN</p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginBottom: "1rem" }}>
                            where {creator.name} lines up with {campaign.campaignName} — overlap is the match
                        </p>
                        <VibeRadar
                            campaignEmotions={campaign.emotionalProfile}
                            creatorEmotions={creator.emotionalProfile}
                            size={340}
                        />
                    </Container>
                </div>
            )}

            {/* their actual posts, emotion scores sat right under the clip they came from */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <p className="form-label" style={{ marginBottom: "1rem" }}>ANALYSED CONTENT</p>
                    <CreatorContent videos={content} />
                </Container>
            </div>

            {/* read-only wheel, no clamping - a measurement can break the builder's sum<=100 rule */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <p className="form-label" style={{ marginBottom: "1rem" }}>EMOTION BREAKDOWN</p>
                    {emotionEntries.length === 0 ? (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                            Nothing strong enough to report yet — this creator's profile is still flat.
                        </p>
                    ) : (
                        <PlutchikWheel values={creator.emotionalProfile ?? {}} readOnly size={320} />
                    )}
                </Container>
            </div>

            {/* same data as the heatmap, drawn as lines so you can watch the vibe move */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: "0.5rem", marginBottom: "0.25rem" }}>
                        <p className="form-label" style={{ marginBottom: 0 }}>EMOTION TIMELINE</p>
                        {pager}
                    </div>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginBottom: "1rem" }}>
                        how the top emotions evolve across this creator's analysed content — click a pill to show or hide its line
                    </p>
                    {heatmapLoading && (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                            Loading timeline...
                        </p>
                    )}
                    {!heatmapLoading && heatmapError && (
                        <p className="error-text">
                            {heatmapError}
                        </p>
                    )}
                    {!heatmapLoading && !heatmapError && (
                        <EmotionTimeline heatmap={heatmap} window={postWindow} />
                    )}
                </Container>
            </div>

            {/* emotion heatmap */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: "0.5rem", marginBottom: "0.25rem" }}>
                        <p className="form-label" style={{ marginBottom: 0 }}>EMOTION HEATMAP</p>
                        {pager}
                    </div>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginBottom: "1rem" }}>
                        how each emotion shows up across this creator's analysed content
                    </p>
                    {heatmapLoading && (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                            Loading heatmap...
                        </p>
                    )}
                    {!heatmapLoading && heatmapError && (
                        <p className="error-text">
                            {heatmapError}
                        </p>
                    )}
                    {!heatmapLoading && !heatmapError && (
                        <EmotionHeatmap heatmap={heatmap} window={postWindow} />
                    )}
                </Container>
            </div>
        </div>
    );
}
