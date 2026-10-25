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
import ScoreInfoButton from "../components/screen elements/ScoreInfoButton";
import { fetchCreatorEmotionHeatmap, fetchCreatorContent } from "../controllers/creatorController";
import { formatScore } from "../utils/formatters";
import { softPillStyle } from "../utils/contrast";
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
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginTop: "1.5rem", marginBottom: "1rem", flexWrap: "wrap", gap: "1rem" }}>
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
                            {/* same big coloured score as the shortlist cards - green when they
                                cleared the campaign's bar, amber when they only just made it */}
                            <div style={{ display: "flex", alignItems: "center", justifyContent: "flex-end", gap: "0.5rem" }}>
                                <span className={(creator.vibeMatchScore ?? 0) >= (campaign.vibeThreshold ?? 70) ? "score-badge score-badge--good" : "score-badge score-badge--meh"}>
                                    {formatScore(creator.vibeMatchScore)} <small>match</small>
                                </span>
                                <ScoreInfoButton size={16} />
                            </div>
                            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginTop: "0.5rem" }}>
                                with {campaign.campaignName} · needed ≥{campaign.vibeThreshold ?? 70}%
                            </p>
                        </>
                    )}
                </div>
            </div>

            {/* grab-and-go copies of everything on this page, as one tidy toolbar */}
            <div style={{ display: "flex", gap: "0.5rem", marginBottom: "1rem", flexWrap: "wrap", alignItems: "center" }}>
                <span className="form-label" style={{ margin: "0 0.25rem 0 0" }}>EXPORT</span>
                <button className="btn-secondary btn--compact" onClick={() => exportProfileAsXlsx(creator, heatmap, campaign?.campaignName)}>XLSX</button>
                <button className="btn-secondary btn--compact" onClick={() => exportProfileAsCsv(creator, heatmap, campaign?.campaignName)}>CSV</button>
                <button className="btn-secondary btn--compact" onClick={() => exportProfileAsTxt(creator, heatmap, campaign?.campaignName)}>TXT</button>
            </div>

            {/* platforms + top vibes + the campaign, squashed into one strip. used to be two
                big half-empty cards (UI review: "doesn't need as much white space") */}
            <section className="profile-summary" style={campaign ? undefined : { gridTemplateColumns: "repeat(2, minmax(0, 1fr))" }}>
                <div>
                    <p className="form-label">PLATFORMS · {totalFollowers.toLocaleString()} FOLLOWERS</p>
                    {creator.platforms.map(p => (
                        <p key={p.name} style={{ fontFamily: "var(--custom-body)", fontSize: "14px", color: "var(--text-h)", margin: "0 0 0.25rem" }}>
                            <strong>{p.name}</strong>{" "}
                            {/* only link it if there's a real url - our seeded handles go nowhere */}
                            {p.accountUrl ? (
                                <a href={p.accountUrl} target="_blank" rel="noopener noreferrer" style={{ color: "var(--secondary)" }}>
                                    {p.handle} ↗
                                </a>
                            ) : (
                                <span style={{ color: "var(--text)" }}>{p.handle}</span>
                            )}
                            <span style={{ color: "var(--text)" }}> · {p.followers.toLocaleString()}</span>
                        </p>
                    ))}
                </div>

                <div>
                    <p className="form-label">TOP <RainbowWord word="VIBES" /></p>
                    <div style={{ display: "flex", flexWrap: "wrap", gap: "0.4rem" }}>
                        {/* soft-tinted pills in each emotion's own colour */}
                        {topVibes.map(v => (
                            <span key={v} className="pill" style={softPillStyle(EMOTION_COLOURS[v])}>
                                {v}
                            </span>
                        ))}
                    </div>
                </div>

                {campaign && (
                    <div>
                        <p className="form-label">MATCHED TO</p>
                        <p style={{ fontFamily: "var(--custom-heading)", fontWeight: "700", fontSize: "15px", color: "var(--text-h)", margin: 0 }}>
                            {campaign.campaignName}
                        </p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", margin: "0.2rem 0 0" }}>
                            {campaign.brand} · {campaign.launchDate}
                        </p>
                    </div>
                )}
            </section>

            {/* the money shot - asked-for vs actual. only when we arrived from a campaign */}
            {campaign && (
                <div style={{ marginTop: "1rem" }}>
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
            <div style={{ marginTop: "1rem" }}>
                <Container>
                    <p className="form-label" style={{ marginBottom: "1rem" }}>ANALYSED CONTENT</p>
                    <CreatorContent videos={content} />
                </Container>
            </div>

            {/* read-only wheel, no clamping - a measurement can break the builder's sum<=100 rule */}
            <div style={{ marginTop: "1rem" }}>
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
            <div style={{ marginTop: "1rem" }}>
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
            <div style={{ marginTop: "1rem" }}>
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
