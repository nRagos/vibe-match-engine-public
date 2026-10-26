import CampaignEmotionReview from "../components/CampaignEmotionReview";
import CampaignRationale from "../components/CampaignRationale";
import CampaignEmotionEditor from "../components/CampaignEmotionEditor";
import ExportButton from "../components/ExportButton";
import { canEditCampaignEmotions, emotionEditRestriction } from "../utils/campaignEmotions";
import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import { ChevronLeft, ChevronRight } from "lucide-react";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import PillButton from "../components/screen elements/PillButton";
// pie benched for plain bars on the review's advice - labels in skinny slices got messy
// import EmotionPieChart from "../components/screen elements/EmotionPieChart";
import EmotionBars from "../components/screen elements/EmotionBars";
import RainbowWord from "../components/screen elements/RainbowWord";
import { exportAsTxt, exportAsCsv, exportAsXlsx, exportAsPdf } from "../utils/exportCreators";
import { useState, useEffect, useRef } from "react";
import LoadingPage from "./LoadingPage";
import { fetchCreatorsForCampaign, filterCreatorsForCampaign, runMatchingForCampaign } from "../controllers/campaignController";

// the toggleable chips. platform presence isn't here on purpose - you can't turn it off
const DIMENSIONS = [
    { key: "CONTENT_CATEGORY", label: "KEYWORD MATCH" },
    { key: "FOLLOWER_RANGE",   label: "FOLLOWER RANGE" },
];

// creators per page of the shortlist
const PAGE_SIZE = 9;

/**
 * Coordinates campaign filters, saved match results, and editable campaign targets.
 * Saving new strengths invalidates in-flight reads and clears stale results while
 * retaining the selected filters for the user's next explicit matching run.
 *
 * @author Gabriel Chetty
 */
export default function CreatorShortlistPage() {
    const location = useLocation();
    const navigate = useNavigate();
    const routeCampaign = location.state?.campaign;
    const [campaignUpdate, setCampaignUpdate] = useState(null);
    const usingLocalCampaign = campaignUpdate && campaignUpdate.source === routeCampaign;
    const campaign = usingLocalCampaign ? campaignUpdate.value : routeCampaign;
    const emotionsUpdated = usingLocalCampaign ? campaignUpdate.emotionsUpdated : Boolean(location.state?.emotionsUpdated);
    const [editingEmotions, setEditingEmotions] = useState(false);
    const [matchingRequired, setMatchingRequired] = useState(Boolean(location.state?.emotionsUpdated));
    const [creators, setCreators] = useState([]);
    const [loadedCampaignId, setLoadedCampaignId] = useState(null);
    const [error, setError] = useState("");
    // informational (not an error) - e.g. "matching ran before but nobody qualified"
    const [notice, setNotice] = useState("");
    // whether the database already holds a shortlist for this campaign
    const [hasStoredResults, setHasStoredResults] = useState(false);
    const [showing, setShowing] = useState(false);

    // which chips are switched on. both start on, same as the backend's default
    const [activeDimensions, setActiveDimensions] = useState(DIMENSIONS.map(d => d.key));
    // how many creators cleared filtering - null until the first filter comes back
    const [candidateCount, setCandidateCount] = useState(null);
    const [filtering, setFiltering] = useState(false);
    const [matching, setMatching] = useState(false);
    // which page of the shortlist we're looking at
    const [page, setPage] = useState(0);
    const loading = Boolean(campaign?.id) && !campaign.emotionReviewRequired && loadedCampaignId !== campaign.id;

    // bumped per filter so a slow old response can't overwrite a newer one
    const filterRunRef = useRef(0);
    const contextRevision = useRef(0);
    const matchRunRef = useRef(0);
    const matchingActive = useRef(false);

    useEffect(() => () => { contextRevision.current++; }, [campaign?.id]);

    function handleEmotionsSaved(updated, { emotionsChanged }) {
        setCampaignUpdate({ source: routeCampaign, value: updated, emotionsUpdated: emotionsChanged || matchingRequired });
        // Invalidate every pending read before clearing results, or an old response could restore them.
        contextRevision.current++;
        filterRunRef.current++;
        matchRunRef.current++;
        matchingActive.current = false;
        setFiltering(false); setShowing(false); setMatching(false);
        setEditingEmotions(false); setError("");
        if (emotionsChanged) {
            setCreators([]); setHasStoredResults(false); setPage(0);
            setCandidateCount(null); setMatchingRequired(true); setNotice("");
            setLoadedCampaignId(updated.id);
        }
        navigate("/creatorshortlist", { replace: true, state: {
            ...location.state, campaign: updated, emotionsUpdated: emotionsChanged || matchingRequired,
        } });
    }

    // works out WHO would be considered - never scores anyone, so it's cheap to re-run
    function runFilter(dims) {
        const runId = ++filterRunRef.current;
        const context = contextRevision.current;
        setFiltering(true);
        setShowing(false);
        setError("");

        return filterCreatorsForCampaign(campaign.id, dims)
            .then((result) => {
                if (runId !== filterRunRef.current || context !== contextRevision.current) return null;
                setCandidateCount(result.matchCount);

                if (result.matchCount === 0) {
                    // no chips left to relax means nobody's even on the campaign's platforms
                    setError((result.activeDimensions ?? []).length === 0
                        ? "No creators are on any platform this campaign requires. Try editing the campaign's channels."
                        : "No creators match every active filter. Try switching one off.");
                }
                return result; // handed back so run matching can chain off it
            })
            .catch(() => {
                if (runId !== filterRunRef.current || context !== contextRevision.current) return null;
                setError("Could not filter creators for this campaign.");
                return null;
            })
            .finally(() => {
                if (runId !== filterRunRef.current || context !== contextRevision.current) return;
                setFiltering(false);
            });
    }

    // on open, read what's stored - an already-matched campaign shouldn't re-score just
    // because the in-memory filter cache went cold after a backend restart
    useEffect(() => {
        // nothing to fetch, and bailing without touching state avoids cascading renders
        if (!campaign?.id || campaign.emotionReviewRequired) return;

        // StrictMode double-fires effects in dev, so tag the run and ignore stale ones
        const runId = ++filterRunRef.current;
        const context = contextRevision.current;
        let cancelled = false;

        fetchCreatorsForCampaign(campaign.id)
            .then((stored) => {
                if (cancelled || runId !== filterRunRef.current || context !== contextRevision.current) return;

                setError("");
                setNotice("");
                setLoadedCampaignId(campaign.id);
                matchingActive.current = false;
                setMatching(false); setShowing(false); setFiltering(false); setPage(0);
                setMatchingRequired(emotionsUpdated);
                if (stored.length > 0) {
                    // already matched - just show it. no filtering, no scoring
                    setCreators(stored);
                    setHasStoredResults(true);
                    setMatchingRequired(false);
                    return;
                }

                // nothing stored - the status says whether matching ran and found nobody, or never ran
                setHasStoredResults(false);
                if (!emotionsUpdated && ["REVIEWING", "FINALISED", "ARCHIVED"].includes(campaign.status)) {
                    setNotice(`Matching ran before, but no creators cleared the ${campaign.vibeThreshold ?? 70}% threshold.`);
                }
                // work out who WOULD be considered, so run matching is ready to go
                return runFilter(activeDimensions);
            })
            .catch(() => {
                if (cancelled || runId !== filterRunRef.current || context !== contextRevision.current) return;
                setError("Could not load this campaign's creators.");
                setLoadedCampaignId(campaign.id);
            });

        return () => { cancelled = true; };
        // activeDimensions deliberately left out - chip changes call runFilter directly
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [campaign?.id, campaign?.emotionReviewRequired]);

    // flips a chip on/off and re-filters right away
    function toggleDimension(key) {
        if (matchingActive.current) return;
        const next = activeDimensions.includes(key)
            ? activeDimensions.filter(d => d !== key)
            : [...activeDimensions, key];
        setActiveDimensions(next);
        runFilter(next);
    }

    // the cheap one: just reads what's already in the database, never scores
    function handleShowCreators() {
        // same latest-wins guard the filter uses
        const runId = ++filterRunRef.current;
        const context = contextRevision.current;
        setShowing(true);
        setFiltering(false);
        setError("");
        setNotice("");
        fetchCreatorsForCampaign(campaign.id)
            .then((stored) => {
                if (runId !== filterRunRef.current || context !== contextRevision.current) return;
                setCreators(stored);
                setHasStoredResults(stored.length > 0);
                if (stored.length > 0) setMatchingRequired(false);
                if (stored.length === 0 && !matchingRequired) {
                    setError("No stored creators for this campaign yet — run matching first.");
                }
            })
            .catch(() => {
                if (runId !== filterRunRef.current || context !== contextRevision.current) return;
                setError("Could not load this campaign's creators.");
            })
            .finally(() => {
                if (runId !== filterRunRef.current || context !== contextRevision.current) return;
                setShowing(false);
            });
    }

    // the expensive one: scores the filtered candidates. only needed once, or for a fresh run
    function handleRunMatching() {
        if (matchingActive.current) return;
        matchingActive.current = true;
        const context = contextRevision.current;
        const run = ++matchRunRef.current;
        setMatching(true);
        setError("");
        setNotice("");
        // filter first, always - refreshing the in-memory cache right before matching dodges the 409
        runFilter(activeDimensions)
            .then((result) => {
                if (context !== contextRevision.current || run !== matchRunRef.current || !result || result.matchCount === 0) return null;
                return runMatchingForCampaign(campaign.id);
            })
            .then((matchedCreators) => {
                if (context !== contextRevision.current || run !== matchRunRef.current || !matchedCreators) return;
                setCreators(matchedCreators);
                setMatchingRequired(false);
                setHasStoredResults(matchedCreators.length > 0);
                if (matchedCreators.length === 0) {
                    setError(`Candidates were scored, but none cleared the ${campaign.vibeThreshold ?? 70}% threshold.`);
                }
            })
            .catch((err) => {
                if (context !== contextRevision.current || run !== matchRunRef.current) return;
                // 409 = cached candidate list expired, so send them back to filtering
                if (err.response?.status === 409) {
                    setError("Your candidate selection expired. Try running matching again.");
                } else {
                    setError("Could not run matching for this campaign.");
                }
            })
            .finally(() => {
                if (context !== contextRevision.current || run !== matchRunRef.current) return;
                matchingActive.current = false; setMatching(false);
            });
    }

    if (loading) return <LoadingPage />;
    if (!campaign) {
        return (
            // no card on the home page is literally "Creator Shortlist", but "Review your
            // matches" is the one that describes this screen, so it lends its cyan
            <div style={{ position: "relative", padding: "2rem" }}>
                <ExitButton />
                <h1 className="page-heading">Creator <RainbowWord word="Shortlist" rainbow /></h1>
                <p>Select a campaign before viewing its shortlist.</p>
            </div>
        );
    }

    if (campaign.emotionReviewRequired) return <CampaignEmotionReview campaign={campaign}
        onSaved={handleEmotionsSaved} />;

    // safe down here - the guard above guarantees campaign exists
    const ep = campaign.emotionalProfile ?? {};
    const threshold = campaign.vibeThreshold ?? 70;

    // best match first. backend order isn't guaranteed so we sort here
    const ranked = [...creators].sort((a, b) => b.vibeMatchScore - a.vibeMatchScore);
    const totalPages = Math.ceil(ranked.length / PAGE_SIZE);
    const pageSafe = Math.min(page, Math.max(0, totalPages - 1));
    const visible = ranked.slice(pageSafe * PAGE_SIZE, pageSafe * PAGE_SIZE + PAGE_SIZE);

    // three ways to end up with nothing, each deserves its own sentence
    function emptyMessage() {
        if (matchingRequired) return "Run matching to calculate creator scores using the updated campaign emotions.";
        if (candidateCount === 0) {
            return "Nothing got through the filters. Try switching a chip off, broadening your keywords, or widening the follower range.";
        }
        if (hasStoredResults || notice) {
            return `Nobody cleared ${threshold}%. Try lowering the threshold on the campaign, broadening your keywords, or widening the follower range.`;
        }
        return "No shortlist yet — hit SHOW CREATORS for stored results, or RUN MATCHING to score the candidates.";
    }

    return (

        <div style={{ position: "relative", display: "flow-root" }}>
            <ExitButton />
            <h1 className="page-heading">Creator <RainbowWord word="Shortlist" rainbow /></h1>

            {/* filters lead the page - who's in the running decides what everything below means */}
            <Container>
                <p className="form-label">WHO GETS CONSIDERED</p>
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "-0.5rem" }}>
                    Choose filters for your next matching run. Creators must be on one of this campaign's channels.
                    Your saved shortlist stays visible until you run matching again.
                </p>

                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap", marginTop: "0.75rem" }}>
                    {DIMENSIONS.map(d => (
                        <PillButton
                            key={d.key}
                            active={activeDimensions.includes(d.key)}
                            disabled={matching}
                            onClick={() => toggleDimension(d.key)}
                        >
                            {d.label}
                        </PillButton>
                    ))}
                </div>
                {(campaign.keywords ?? []).length > 0 && <p className="explainability-meta">
                    Keyword match accepts any complete keyword or phrase in saved creator categories, video titles, descriptions, or tags. Capitalisation is ignored.
                </p>}

                <div style={{ display: "flex", alignItems: "center", gap: "1.5rem", flexWrap: "wrap", marginTop: "1rem" }}>
                    <div>
                        <span className="stat-value" style={{ fontSize: "1.5rem" }}>
                            {filtering ? "…" : (candidateCount ?? "—")}
                        </span>
                        <p className="form-label">WOULD BE CONSIDERED</p>
                    </div>
                    <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                        {/* the cheap one - reads the shortlist straight out of the database */}
                        <button
                            className="btn-primary btn-primary--card3"
                            onClick={handleShowCreators}
                            disabled={showing || matching}
                        >
                            {showing ? "LOADING…" : "SHOW CREATORS →"}
                        </button>
                        {/* the expensive one - only needed first time, or for a deliberate re-run */}
                        <button
                            className="btn-secondary"
                            onClick={handleRunMatching}
                            disabled={filtering || matching || showing}
                            title={hasStoredResults
                                ? "re-scores every candidate from scratch"
                                : "score the candidates above for the first time"}
                        >
                            {matching ? "MATCHING…" : (hasStoredResults ? "RE-RUN MATCHING" : "RUN MATCHING →")}
                        </button>
                    </div>
                </div>

                {/* messages live down here, next to the controls they're about */}
                {matchingRequired && <p role="status" className="explainability-summary">Campaign emotions updated. Run matching to refresh your shortlist.</p>}
                {notice && (
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "1rem" }}>
                        {notice}
                    </p>
                )}
                {error && <p className="error-text" style={{ marginTop: "0.75rem" }}>{error}</p>}
            </Container>

            {/* creators lead, campaign is a sidebar reminder - seeing it first was the mentors' complaint */}
            <div className="shortlist-layout">

                {/* ===== left: the creators ===== */}
                <div>
                    <div style={{ display: "flex", alignItems: "baseline", justifyContent: "space-between", gap: "1rem", flexWrap: "wrap" }}>
                        <p className="form-label" style={{ marginBottom: 0 }}>
                            MATCHED CREATORS ({ranked.length})
                        </p>
                        {ranked.length > 0 && (
                            <span className="form-label" style={{ marginBottom: 0, opacity: 0.75 }}>
                                RANKED BY MATCH · THRESHOLD ≥{threshold}%
                            </span>
                        )}
                    </div>

                    {/* exports sit up top now - at the bottom of a long list nobody found them
                        (UI review). only shown once there's actually something to export */}
                    {ranked.length > 0 && (
                        <div style={{ display: "flex", gap: "0.5rem", marginTop: "0.75rem", flexWrap: "wrap", alignItems: "center" }}>
                            <span className="form-label" style={{ margin: "0 0.25rem 0 0" }}>EXPORT</span>
                            <ExportButton onExport={() => exportAsPdf(creators, campaign)}>PDF report</ExportButton>
                            <ExportButton onExport={() => exportAsXlsx(creators, campaign.campaignName)}>XLSX</ExportButton>
                            <ExportButton onExport={() => exportAsCsv(creators, campaign.campaignName)}>CSV</ExportButton>
                            <ExportButton onExport={() => exportAsTxt(creators, campaign.campaignName)}>TXT</ExportButton>
                        </div>
                    )}

                    {/* never render a blank region - say what happened and what to try */}
                    {ranked.length === 0 ? (
                        <div style={{ marginTop: "1rem" }}>
                            <Container>
                                <p style={{ fontFamily: "var(--custom-body)", fontSize: "15px", color: "var(--text-h)", marginBottom: "0.5rem" }}>
                                    No creators to show.
                                </p>
                                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", lineHeight: 1.6 }}>
                                    {emptyMessage()}
                                </p>
                            </Container>
                        </div>
                    ) : (
                        <>
                            <div className="campaign-grid" style={{ marginTop: "1rem" }}>
                                {visible.map(creator => (
                                    <CreatorCard
                                        key={creator.id}
                                        creator={creator}
                                        threshold={threshold}
                                        onClick={() => navigate('/creatorprofile', { state: { creator, campaign } })}
                                    />
                                ))}
                            </div>

                            {/* only bother with pager controls when there's more than one page */}
                            {totalPages > 1 && (
                                <div className="pager" style={{ justifyContent: "center", marginTop: "1.5rem" }}>
                                    <button className="icon-btn" type="button" onClick={() => setPage(p => Math.max(0, p - 1))} disabled={pageSafe === 0} aria-label="previous page">
                                        <ChevronLeft size={16} />
                                    </button>
                                    <span>PAGE {pageSafe + 1} OF {totalPages}</span>
                                    <button className="icon-btn" type="button" onClick={() => setPage(p => Math.min(totalPages - 1, p + 1))} disabled={pageSafe >= totalPages - 1} aria-label="next page">
                                        <ChevronRight size={16} />
                                    </button>
                                </div>
                            )}
                        </>
                    )}

                </div>

                {/* ===== right: the reminder rail ===== */}
                <aside>
                    <Container>
                        <p className="form-label">CAMPAIGN SUMMARY</p>
                        <h2 style={{ fontSize: "17px" }}>{campaign.campaignName}</h2>
                        <p className="form-label" style={{ marginBottom: "0.75rem" }}>{(campaign.brand ?? "").toUpperCase()}</p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", margin: "0.15rem 0" }}>
                            Deadline · {campaign.launchDate}
                        </p>
                        {/* older campaigns have no platform requirements - used to dangle a sad "Platforms:" */}
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", margin: "0.15rem 0" }}>
                            Channels · {(campaign.platforms ?? []).join(", ") || "—"}
                        </p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", margin: "0.15rem 0" }}>
                            Match threshold · ≥{threshold}%
                        </p>

                        {(campaign.keywords ?? []).length > 0 && (
                            <>
                                <p className="form-label" style={{ marginTop: "1rem", marginBottom: "0.35rem" }}>KEYWORDS</p>
                                <div style={{ display: "flex", gap: "0.4rem", flexWrap: "wrap" }}>
                                    {campaign.keywords.map(k => (
                                        <span key={k} className="pill">{k}</span>
                                    ))}
                                </div>
                            </>
                        )}

                        <div className="campaign-emotion-heading">
                            <p className="form-label">TARGET <RainbowWord word="VIBE" /></p>
                            {canEditCampaignEmotions(campaign.status) && <button className="btn-secondary btn--compact" type="button" disabled={matching}
                                onClick={() => setEditingEmotions(true)}>Edit emotions</button>}
                        </div>
                        {!canEditCampaignEmotions(campaign.status) && <p className="explainability-meta">{emotionEditRestriction(campaign.status)}</p>}
                        <EmotionBars emotions={ep} />
                        <CampaignRationale suggestion={campaign.campaignSuggestion} currentStrengths={ep} />
                    </Container>
                </aside>
            </div>
            {editingEmotions && <CampaignEmotionEditor campaign={campaign} onSaved={handleEmotionsSaved} onClose={() => setEditingEmotions(false)} />}
        </div>
    );
}
