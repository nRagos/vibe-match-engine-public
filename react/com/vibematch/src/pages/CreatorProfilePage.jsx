import { useState, useEffect } from "react";
import { useLocation } from "react-router-dom";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { ExitButton } from "../components/screen elements/Exit";
import Container from "../components/screen elements/Container";
import EmotionHeatmap from "../components/screen elements/EmotionHeatmap";
import { EMOTION_KEYS, EMOTION_COLOURS, EMOTION_NOISE_FLOOR } from "../components/screen elements/emotionHeatmapConfig";
import VibeRadar from "../components/screen elements/VibeRadar";
import RainbowWord from "../components/screen elements/RainbowWord";
import PlutchikWheel from "../components/screen elements/PlutchikWheel";
import EmotionTimeline from "../components/screen elements/EmotionTimeline";
import CreatorAvatar from "../components/screen elements/CreatorAvatar";
import CreatorContent from "../components/screen elements/CreatorContent";
import ScoreInfoButton from "../components/screen elements/ScoreInfoButton";
import MatchExplanation from "../components/MatchExplanation";
import ExportButton from "../components/ExportButton";
import EvidenceCoverage, { EvidenceCoverageDetails } from "../components/EvidenceCoverage";
import { fetchCreatorsForCampaign } from "../controllers/campaignController";
import { fetchCreatorEmotionHeatmap, fetchCreatorContent, fetchCreatorProfile } from "../controllers/creatorController";
import { formatScore } from "../utils/formatters";
import { softPillStyle } from "../utils/contrast";
import { exportProfileAsTxt, exportProfileAsCsv, exportProfileAsXlsx } from "../utils/exportCreators";


// posts per chart view - more than this and you get the pager instead of a squished chart
const WINDOW_SIZE = 20;

/**
 * Presents current creator evidence beside independently verified campaign score context.
 * Analysis updates reload both, keeping a saved score's explanation and coverage together.
 *
 * @author Gabriel Chetty
 */
export default function CreatorProfilePage() {
    const location = useLocation();
    const { creator: initialCreator, campaign } = location.state ?? {};
    const [liveCreator, setLiveCreator] = useState(null);
    const [scoreStale, setScoreStale] = useState(false);
    const [scoreContext, setScoreContext] = useState(null);
    const [scorePending, setScorePending] = useState(Boolean(campaign?.id));
    const [scoreError, setScoreError] = useState("");
    const creator = liveCreator?.id === initialCreator?.id ? liveCreator : initialCreator;

    const [heatmapResult, setHeatmapResult] = useState(null);
    const [contentResult, setContentResult] = useState(null);
    const [profileError, setProfileError] = useState("");
    const [readPending, setReadPending] = useState(false);
    const [reloadToken, setReloadToken] = useState(0);

    // null means "pinned to newest", so fresh analyses show up on their own
    const [windowEnd, setWindowEnd] = useState(null);

    useEffect(() => {
        if (!initialCreator?.id) return;
        let cancelled = false, revision = 0;
        async function reload(updated = false) {
            const current = ++revision;
            setReadPending(true);
            if (campaign?.id) { setScorePending(true); setScoreError(""); }
            if (updated) { setScoreStale(true); setScoreContext(null); }
            // Fetch campaign context separately: current profile data cannot explain an older saved score.
            const results = await Promise.allSettled([fetchCreatorProfile(initialCreator.id), fetchCreatorEmotionHeatmap(initialCreator.id), fetchCreatorContent(initialCreator.id),
                campaign?.id ? fetchCreatorsForCampaign(campaign.id) : Promise.resolve(null)]);
            if (cancelled || current !== revision) return;
            if (results[0].status === "fulfilled") setLiveCreator({ ...initialCreator, ...results[0].value });
            setProfileError(results[0].status === "fulfilled" ? "" : "Could not refresh creator details. Showing the previously loaded profile.");
            if (campaign?.id) {
                if (results[3].status === "fulfilled") {
                    const match = results[3].value?.find(item => item.id === initialCreator.id);
                    const currentProfile = results[0].status === "fulfilled" ? results[0].value : null;
                    const changed = currentProfile?.profileUpdatedAt && match?.matchExplanation?.creatorProfileUpdatedAt
                        && new Date(currentProfile.profileUpdatedAt).getTime() !== new Date(match.matchExplanation.creatorProfileUpdatedAt).getTime();
                    setScoreContext(changed ? null : match ?? null);
                    setScoreStale(!match || Boolean(changed));
                } else {
                    setScoreContext(null);
                    setScoreError("Could not verify the campaign match score. Reopen the shortlist to try again.");
                }
                setScorePending(false);
            }
            setHeatmapResult({ creatorId: initialCreator.id, data: results[1].status === "fulfilled" ? results[1].value : null,
                error: results[1].status === "fulfilled" ? "" : "Could not load the emotion heatmap." });
            setContentResult({ creatorId: initialCreator.id, data: results[2].status === "fulfilled" ? results[2].value : null,
                error: results[2].status === "fulfilled" ? "" : "Could not load analysed content." });
            setReadPending(false);
        }
        function refresh(event) { if (event.detail?.creatorId === initialCreator.id) reload(true); }
        reload();
        window.addEventListener("vibematch:analysis-updated", refresh);
        return () => { cancelled = true; window.removeEventListener("vibematch:analysis-updated", refresh); };
    }, [initialCreator, campaign?.id, reloadToken]);

    const currentHeatmapResult = heatmapResult?.creatorId === creator?.id ? heatmapResult : null;
    const heatmap = currentHeatmapResult?.data ?? null;
    const heatmapError = currentHeatmapResult?.error ?? "";
    const heatmapLoading = Boolean(creator?.id) && currentHeatmapResult === null;
    const currentContentResult = contentResult?.creatorId === creator?.id ? contentResult : null;
    const contentError = currentContentResult?.error ?? "";
    const retryReads = () => setReloadToken(value => value + 1);

    if (!creator) {
        return (
            <div style={{ position: "relative", padding: "2rem" }}>
                <ExitButton />
                <h1 className="page-heading">No creator data found.</h1>
            </div>
        );
    }

    const exportCampaign = scoreContext && !scoreStale && !scorePending ? campaign?.campaignName : null;
    const exportCreator = { ...creator, vibeMatchScore: exportCampaign ? scoreContext.vibeMatchScore : undefined,
        emotionalAlignmentScore: exportCampaign ? scoreContext.emotionalAlignmentScore : null };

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

    const platforms = creator.platforms ?? [];

    // one window shared by timeline + heatmap so both charts show the same slice
    const totalPosts = heatmap?.segments?.length ?? 0;
    const windowEndResolved = Math.min(windowEnd ?? totalPosts, totalPosts);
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
        <div style={{ position: "relative", display: "flow-root" }}>
            {/* lifted a bit so it doesn't breathe down the match score's neck */}
            <ExitButton style={{ top: "0.25rem" }} />

            {/* top margin clears the × vertically - this row's right edge is the
                match score, so it can't use .page-heading's horizontal padding */}
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginTop: "3rem", marginBottom: "1rem", flexWrap: "wrap", gap: "1rem" }}>
                <div style={{ display: "flex", alignItems: "center", gap: "1rem", maxWidth: "100%", minWidth: 0 }}>
                    <CreatorAvatar name={creator.name} src={creator.profileImageUrl} size={72} />
                    <h1 style={{ margin: 0, minWidth: 0, overflowWrap: "anywhere" }}>
                        {creator.name}
                    </h1>
                </div>
                <div style={{ textAlign: "right", width: "min(100%, 32rem)" }}>
                    {/* no campaign = no score to show. browsing creators straight from
                        View Creators has nothing to match against, and "0.00% match"
                        reads like a real bad grade */}
                    {campaign && scoreContext && !scoreStale && !scorePending && (
                        <>
                            {/* same big coloured score as the shortlist cards - green when they
                                cleared the campaign's bar, amber when they only just made it */}
                            <div style={{ display: "flex", alignItems: "center", justifyContent: "flex-end", gap: "0.5rem" }}>
                                <span className={(scoreContext.vibeMatchScore ?? 0) >= (campaign.vibeThreshold ?? 70) ? "score-badge score-badge--good" : "score-badge score-badge--meh"}>
                                    {formatScore(scoreContext.vibeMatchScore)} <small>match</small>
                                </span>
                                <ScoreInfoButton size={16} />
                            </div>
                            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", marginTop: "0.5rem" }}>
                                with {campaign.campaignName} · needed ≥{campaign.vibeThreshold ?? 70}%
                            </p>
                            <MatchExplanation explanation={scoreContext.matchExplanation} />
                        </>
                    )}
                </div>
            </div>

            {scoreStale && campaign && <p role="status">Profile updated. Rerun campaign matching to calculate a fresh score.</p>}
            {scorePending && <p role="status">Checking campaign match score…</p>}
            {scoreError && <p role="status">{scoreError}</p>}
            {(profileError || contentError || heatmapError || scoreError) && <div className="request-error" role="alert">
                <span>{profileError || "Some creator information could not be loaded."}</span>
                <button className="pill" type="button" disabled={readPending} onClick={retryReads}>Try again</button>
            </div>}
            <section aria-label="Current profile evidence coverage">
                <EvidenceCoverage coverage={creator.evidenceCoverage} />
                <details className="explainability-details"><summary>Current profile evidence sources</summary><EvidenceCoverageDetails coverage={creator.evidenceCoverage} /></details>
            </section>
            <p className="form-label" role="status">
                {creator.emotionRefreshRequired ? "Refresh a video below to build the current eight-emotion profile."
                    : creator.evidenceCoverage ? `${creator.evidenceCoverage.contributingVideoCount} videos contribute to this profile.`
                    : `${creator.contributingVideoCount ?? 0} analysed content items contribute to this profile; video coverage was not recorded.`}
                {creator.awaitingRefreshCount > 0 && ` ${creator.awaitingRefreshCount} videos await refresh.`}
            </p>
            {Object.keys(creator.previousEmotionalProfile ?? {}).length > 0 && (
                <details style={{ marginBottom: "1rem" }}>
                    <summary>Previous profile ? reference only</summary>
                    <p>These earlier results are excluded from current matching.</p>
                    <div className="timeline-legend">
                        {EMOTION_KEYS.map(key => <span key={key} style={{ color: EMOTION_COLOURS[key] }}>{key} {Math.round(creator.previousEmotionalProfile[key] ?? 0)}%</span>)}
                    </div>
                </details>
            )}

            {/* grab-and-go copies of everything on this page, as one tidy toolbar */}
            <div style={{ display: "flex", gap: "0.5rem", marginBottom: "1rem", flexWrap: "wrap", alignItems: "center" }}>
                <span className="form-label" style={{ margin: "0 0.25rem 0 0" }}>EXPORT</span>
                <ExportButton onExport={() => exportProfileAsXlsx(exportCreator, heatmap, exportCampaign)}>XLSX</ExportButton>
                <ExportButton onExport={() => exportProfileAsCsv(exportCreator, heatmap, exportCampaign)}>CSV</ExportButton>
                <ExportButton onExport={() => exportProfileAsTxt(exportCreator, heatmap, exportCampaign)}>TXT</ExportButton>
            </div>

            {/* platforms + top vibes + the campaign, squashed into one strip. used to be two
                big half-empty cards (UI review: "doesn't need as much white space") */}
            <section className="profile-summary" style={campaign ? undefined : { gridTemplateColumns: "repeat(2, minmax(0, 1fr))" }}>
                <div>
                    <p className="form-label">PLATFORMS</p>
                    {platforms.length === 0 && <p>No linked platforms recorded.</p>}
                    {platforms.map(p => (
                        <p key={p.name} style={{ fontFamily: "var(--custom-body)", fontSize: "14px", color: "var(--text-h)", margin: "0 0 0.25rem" }}>
                            <strong>{p.name}</strong>{" "}
                            {/* only link it if there's a real url - our seeded handles go nowhere */}
                            {p.accountUrl ? (
                                <a href={p.accountUrl} target="_blank" rel="noopener noreferrer" className="link-external" style={{ marginTop: 0 }}>
                                    {p.handle} ↗
                                </a>
                            ) : (
                                <span style={{ color: "var(--text)" }}>{p.handle}</span>
                            )}
                            <span style={{ color: "var(--text)" }}> · {p.followers == null ? "Followers unavailable" : `${p.followers.toLocaleString()} ${p.name?.toLowerCase() === "youtube" ? "subscribers" : "followers"}`}</span>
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
                    {!currentContentResult && <p role="status">Loading analysed content…</p>}
                    {contentError && <p>{contentError}</p>}
                    {currentContentResult && !contentError && <CreatorContent videos={currentContentResult.data ?? []} />}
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
