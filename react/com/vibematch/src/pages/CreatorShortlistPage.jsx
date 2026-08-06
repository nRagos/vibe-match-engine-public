import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import { ChevronLeft, ChevronRight } from "lucide-react";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import PillButton from "../components/screen elements/PillButton";
import EmotionPieChart from "../components/screen elements/EmotionPieChart";
import { exportAsTxt, exportAsCsv, exportAsXlsx, exportAsPdf } from "../utils/exportCreators";
import { useState, useEffect, useRef } from "react";
import LoadingPage from "./LoadingPage";
import { fetchCreatorsForCampaign, filterCreatorsForCampaign, runMatchingForCampaign } from "../controllers/campaignController";

// the two filter chips the backend lets us toggle. platform presence is always
// checked and deliberately isn't in here - you can't turn it off
const DIMENSIONS = [
    { key: "CONTENT_CATEGORY", label: "KEYWORD MATCH" },
    { key: "FOLLOWER_RANGE",   label: "FOLLOWER RANGE" },
];

// creators per page of the shortlist
const PAGE_SIZE = 9;

export default function CreatorShortlistPage() {
    const location = useLocation();
    const navigate = useNavigate();
    const campaign = location.state?.campaign;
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
    const loading = Boolean(campaign?.id) && loadedCampaignId !== campaign.id;

    // bumped every time a filter goes out, so a slow older response can't
    // overwrite the result of a newer one
    const filterRunRef = useRef(0);

    // runs the filter for whatever chips are on. this only works out WHO would be
    // considered - it never scores anyone, so it's cheap to re-run
    function runFilter(dims) {
        const runId = ++filterRunRef.current;
        setFiltering(true);
        setError("");

        return filterCreatorsForCampaign(campaign.id, dims)
            .then((result) => {
                if (runId !== filterRunRef.current) return null;
                setCandidateCount(result.matchCount);

                if (result.matchCount === 0) {
                    // no chips left to relax means nobody's even on the campaign's
                    // platforms - toggling more won't rescue it
                    setError((result.activeDimensions ?? []).length === 0
                        ? "No creators are on any platform this campaign requires. Try editing the campaign's channels."
                        : "No creators match every active filter. Try switching one off.");
                }
                return result; // handed back so run matching can chain off it
            })
            .catch(() => {
                if (runId !== filterRunRef.current) return null;
                setError("Could not filter creators for this campaign.");
                return null;
            })
            .finally(() => {
                if (runId !== filterRunRef.current) return;
                setFiltering(false);
            });
    }

    // on open: go straight to whatever's already stored in the database. a campaign
    // that's been matched before shouldn't get re-scored just because the filter
    // cache went cold (it lives in memory, so it's empty after every backend restart)
    useEffect(() => {
        // no campaign means there's nothing to fetch - the render below says so.
        // bailing without touching state keeps this effect free of cascading renders
        if (!campaign?.id) return;

        // StrictMode double-fires effects in dev, so tag the run and ignore stale ones
        const runId = ++filterRunRef.current;
        let cancelled = false;

        fetchCreatorsForCampaign(campaign.id)
            .then((stored) => {
                if (cancelled || runId !== filterRunRef.current) return;

                setError("");
                setNotice("");
                setLoadedCampaignId(campaign.id);
                if (stored.length > 0) {
                    // already matched - just show it. no filtering, no scoring
                    setCreators(stored);
                    setHasStoredResults(true);
                    return;
                }

                // nothing stored. either matching already ran and nobody made the cut,
                // or it's never run at all - the status tells us which
                setHasStoredResults(false);
                if (["REVIEWING", "FINALISED", "ARCHIVED"].includes(campaign.status)) {
                    setNotice(`Matching ran before, but no creators cleared the ${campaign.vibeThreshold ?? 70}% threshold.`);
                }
                // work out who WOULD be considered, so run matching is ready to go
                return runFilter(activeDimensions);
            })
            .catch(() => {
                if (cancelled) return;
                setError("Could not load this campaign's creators.");
                setLoadedCampaignId(campaign.id);
            });

        return () => { cancelled = true; };
        // activeDimensions deliberately left out - chip changes call runFilter directly
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [campaign?.id]);

    // flips a chip on/off and re-filters right away
    function toggleDimension(key) {
        const next = activeDimensions.includes(key)
            ? activeDimensions.filter(d => d !== key)
            : [...activeDimensions, key];
        setActiveDimensions(next);
        runFilter(next);
    }

    // the cheap one: just reads what's already in the database, never scores
    function handleShowCreators() {
        // same latest-wins guard the filter uses, so a slow read can't land on top
        // of a newer one
        const runId = ++filterRunRef.current;
        setShowing(true);
        setError("");
        setNotice("");
        fetchCreatorsForCampaign(campaign.id)
            .then((stored) => {
                if (runId !== filterRunRef.current) return;
                setCreators(stored);
                setHasStoredResults(stored.length > 0);
                if (stored.length === 0) {
                    setError("No stored creators for this campaign yet — run matching first.");
                }
            })
            .catch(() => {
                if (runId !== filterRunRef.current) return;
                setError("Could not load this campaign's creators.");
            })
            .finally(() => {
                if (runId !== filterRunRef.current) return;
                setShowing(false);
            });
    }

    // the expensive one: scores the filtered candidates. only needed the first time
    // (or when you deliberately want a fresh run)
    function handleRunMatching() {
        setMatching(true);
        setError("");
        setNotice("");
        // filter first, always. the backend scores whatever the filter last cached,
        // and that cache is in-memory - so refreshing it right before matching keeps
        // the two in step and stops the "no filter results cached" 409 happening at all
        runFilter(activeDimensions)
            .then((result) => {
                if (!result || result.matchCount === 0) return null; // runFilter already explained why
                return runMatchingForCampaign(campaign.id);
            })
            .then((matchedCreators) => {
                if (!matchedCreators) return;
                setCreators(matchedCreators);
                setHasStoredResults(matchedCreators.length > 0);
                if (matchedCreators.length === 0) {
                    setError(`Candidates were scored, but none cleared the ${campaign.vibeThreshold ?? 70}% threshold.`);
                }
            })
            .catch((err) => {
                // 409 = the cached candidate list expired (or the backend restarted).
                // only fix is to filter again, so send them back to that step
                if (err.response?.status === 409) {
                    setError("Your candidate selection expired. Try running matching again.");
                } else {
                    setError("Could not run matching for this campaign.");
                }
            })
            .finally(() => setMatching(false));
    }

    if (loading) return <LoadingPage />;
    if (!campaign) {
        return (
            <div style={{ position: "relative", padding: "2rem" }}>
                <ExitButton />
                {/* same right margin as the real page so the heading can't slide under the x */}
                <h1 style={{ marginRight: "3.5rem" }}>Creator Shortlist</h1>
                <p>Select a campaign before viewing its shortlist.</p>
            </div>
        );
    }

    // gets the campaign's emotion vibe scores - safe down here, campaign is
    // guaranteed to exist past the guard above
    const ep = campaign.emotionalProfile ?? {};
    const threshold = campaign.vibeThreshold ?? 70;

    // best match first. backend order isn't guaranteed so we sort here
    const ranked = [...creators].sort((a, b) => b.vibeMatchScore - a.vibeMatchScore);
    const totalPages = Math.ceil(ranked.length / PAGE_SIZE);
    const pageSafe = Math.min(page, Math.max(0, totalPages - 1));
    const visible = ranked.slice(pageSafe * PAGE_SIZE, pageSafe * PAGE_SIZE + PAGE_SIZE);

    // three ways to end up with nothing, each deserves its own sentence
    function emptyMessage() {
        if (candidateCount === 0) {
            return "Nothing got through the filters. Try switching a chip off, broadening your keywords, or widening the follower range.";
        }
        if (hasStoredResults || notice) {
            return `Nobody cleared ${threshold}%. Try lowering the threshold on the campaign, broadening your keywords, or widening the follower range.`;
        }
        return "No shortlist yet — hit SHOW CREATORS for stored results, or RUN MATCHING to score the candidates.";
    }

    return (             
        
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />
            {/* heading gets a right margin so it can never run under the x button,
                no matter how long a campaign name makes the page */}
            <h1 style={{ marginRight: "3.5rem" }}>Creator Shortlist</h1>

            {/* the filter controls lead the page now - who's even in the running gets
                decided before anything below it means anything */}
            <Container>
                <p className="form-label">WHO GETS CONSIDERED</p>
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "-0.5rem" }}>
                    These chips shape a matching run - they don't filter the list below.
                    being on one of the campaign's channels is always required.
                </p>

                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap", marginTop: "0.75rem" }}>
                    {DIMENSIONS.map(d => (
                        <PillButton
                            key={d.key}
                            active={activeDimensions.includes(d.key)}
                            onClick={() => toggleDimension(d.key)}
                        >
                            {d.label}
                        </PillButton>
                    ))}
                </div>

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
                            className="btn-primary"
                            onClick={handleShowCreators}
                            disabled={showing || matching}
                        >
                            {showing ? "LOADING…" : "SHOW CREATORS →"}
                        </button>
                        {/* the expensive one - actually scores creators. only needed the
                            first time round, or when you deliberately want a fresh run */}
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
                {notice && (
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "1rem" }}>
                        {notice}
                    </p>
                )}
                {error && <p className="error-text" style={{ marginTop: "0.75rem" }}>{error}</p>}
            </Container>

            {/* creators are the main event now, campaign summary is a sidebar reminder.
                arriving here and seeing the campaign first was the mentors' complaint */}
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
                                        campaignEmotions={ep}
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
                        {/* pdf gets the whole campaign object, not just the name - it prints the
                            campaign details up top before the creator table */}
                        <button className="btn-secondary" onClick={() => exportAsPdf(creators, campaign)}>
                            Export PDF
                        </button>
                    </div>
                </div>

                {/* ===== right: the reminder rail ===== */}
                <aside>
                    <Container>
                        <p className="form-label">CAMPAIGN SUMMARY</p>
                        <h2 style={{ fontSize: "17px" }}>{campaign.campaignName}</h2>
                        <p className="form-label" style={{ marginBottom: "0.75rem" }}>{(campaign.brand ?? "").toUpperCase()}</p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", margin: "0.15rem 0" }}>
                            Launch date · {campaign.launchDate}
                        </p>
                        {/* older campaigns have no platform requirements at all, which
                            used to render a sad dangling "Platforms:" with nothing after it */}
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

                        <p className="form-label" style={{ marginTop: "1rem", marginBottom: "0.35rem" }}>TARGET VIBE</p>
                        <EmotionPieChart emotions={ep} />
                    </Container>
                </aside>
            </div>
        </div>
    );
}
