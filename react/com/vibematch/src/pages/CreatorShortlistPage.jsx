import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import PillButton from "../components/screen elements/PillButton";
import EmotionPieChart from "../components/screen elements/EmotionPieChart";
import { exportAsTxt, exportAsCsv, exportAsXlsx, exportAsPdf } from "../utils/exportCreators";
import { useState, useEffect, useRef } from "react";
import LoadingPage from "./LoadingPage";
import { fetchCreatorsForCampaign, filterCreatorsForCampaign, runMatchingForCampaign } from "../controllers/campaignController";
import HowScoreIsCalculatedModal from "../components/HowScoreIsCalculatedModal";

// the two filter chips the backend lets us toggle. platform presence is always
// checked and deliberately isn't in here - you can't turn it off
const DIMENSIONS = [
    { key: "CONTENT_CATEGORY", label: "KEYWORD MATCH" },
    { key: "FOLLOWER_RANGE",   label: "FOLLOWER RANGE" },
];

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
    const [scoreModalOpen, setScoreModalOpen] = useState(false);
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
                <h1>Creator Shortlist</h1>
                <p>Select a campaign before viewing its shortlist.</p>
            </div>
        );
    }

    // gets the campaign's emotion vibe scores - safe down here, campaign is
    // guaranteed to exist past the guard above
    const ep = campaign.emotionalProfile ?? {};

    return (             
        
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />
            <h1>Creator Shortlist</h1>

            {/* campaign info card- text on the left, pie  on right
                 */}
            <Container>
                {/* justifyContent center - without it this row stretches to the full
                    card width and the text+chart just sit flush left with a big empty
                    gap on the right. centering makes the whole group act as one unit */}
                <div style={{ display: "flex", flexWrap: "wrap", gap: "2rem", alignItems: "center", justifyContent: "center" }}>
                    {/* campaign details */}
                    <div style={{ flex: "0 1 260px" }}>
                        <h2>{campaign.campaignName} — {campaign.brand}</h2>
                        {/* status + budget benched for now - budget never had real data
                            anyway (backend stopped sending it), one uncomment away if wanted */}
                        {/* <p>Status: {campaign.status ?? "NEW"}</p> */}
                        <p>Launch Date: {campaign.launchDate}</p>
                        {/* older campaigns have no platform requirements at all, which
                            used to render a sad dangling "Platforms:" with nothing after it */}
                        <p>Platforms: {(campaign.platforms ?? []).join(", ") || "—"}</p>
                        {/* <p>Budget: {campaign.budget ? `R${campaign.budget}` : "T.B.A"}</p> */}
                        <p>Threshold: {campaign.vibeThreshold ?? 70}%</p>
                        <p>Creators Matched: {creators.length}</p>
                        {/* the campaign's keywords, which double as its category filter */}
                        {(campaign.keywords ?? []).length > 0 && (
                            <>
                                <p className="form-label" style={{ marginTop: "0.75rem", marginBottom: "0.35rem" }}>KEYWORDS</p>
                                <div style={{ display: "flex", gap: "0.4rem", flexWrap: "wrap" }}>
                                    {campaign.keywords.map(k => (
                                        <span key={k} className="pill">{k}</span>
                                    ))}
                                </div>
                            </>
                        )}
                    </div>
                    {/* pie chart time - flex-grow 0 here too, same reason as the text column.
                        it was eating 100% of the row's leftover space (right up to its 360px
                        cap), which meant there was never any slack left for justifyContent
                        to center - two growing columns in one row leaves nothing to centre.
                        basis bumped to match maxWidth so the chart still renders at its full
                        intended size instead of shrinking down to a smaller fixed width */}
                    <div style={{ flex: "0 1 360px", maxWidth: "360px" }}>
                        <EmotionPieChart emotions={ep} />
                    </div>
                </div>
            </Container>

            {/* how-the-score-works overview. two steps: filter, then score.
                full explanation lives in HowScoreIsCalculatedModal, opened by the header link.
                if the scoring formula changes, update the modal too (VibeMatchService owns the truth) */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginBottom: "1.5rem" }}>
                        <div>
                            <p className="form-label">HOW THE VIBEMATCH SCORE IS CALCULATED</p>
                            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "14px", color: "var(--text-h)", margin: 0, lineHeight: 1.5 }}>
                                Two steps: creators are filtered, then scored on emotional alignment.
                            </p>
                        </div>
                        <button
                            onClick={() => setScoreModalOpen(true)}
                            style={{
                                fontFamily: "var(--custom-badge)",
                                fontSize: "13px",
                                fontWeight: 500,
                                background: "transparent",
                                color: "var(--text-h)",
                                border: "0.5px solid var(--border)",
                                borderRadius: "6px",
                                padding: "8px 14px",
                                cursor: "pointer",
                                whiteSpace: "nowrap",
                            }}
                        >
                            See how it all works ↗
                        </button>
                    </div>
                    <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: "1rem" }}>
                        <div style={{
                            background: "var(--surface-container-low)",
                            border: "0.5px solid var(--border)",
                            borderRadius: "12px",
                            padding: "24px 26px",
                        }}>
                            <div style={{ display: "flex", alignItems: "baseline", gap: "14px", marginBottom: "16px" }}>
                                <div style={{
                                    fontFamily: "'SF Mono', 'Consolas', 'Roboto Mono', monospace",
                                    fontSize: "28px",
                                    fontWeight: 500,
                                    color: "var(--text)",
                                    opacity: 0.55,
                                    lineHeight: 1,
                                    letterSpacing: "-0.02em",
                                }}>
                                    01
                                </div>
                                <div style={{ height: "1px", background: "var(--border)", flexGrow: 1, marginBottom: "4px" }} />
                                <p style={{
                                    fontFamily: "var(--custom-badge)",
                                    fontSize: "11px",
                                    letterSpacing: "0.1em",
                                    textTransform: "uppercase",
                                    color: "var(--text)",
                                    fontWeight: 500,
                                    margin: 0,
                                }}>
                                    Pre-processing
                                </p>
                            </div>
                            <h4 style={{
                                fontFamily: "var(--custom-heading)",
                                fontSize: "20px",
                                fontWeight: 500,
                                color: "var(--text-h)",
                                margin: "0 0 12px",
                                lineHeight: 1.3,
                                letterSpacing: "-0.01em",
                            }}>
                                Who gets considered
                            </h4>
                            <p style={{
                                fontFamily: "var(--custom-badge)",
                                fontSize: "14px",
                                color: "var(--text)",
                                lineHeight: 1.65,
                                margin: 0,
                            }}>
                                Creators are narrowed to a candidate set before scoring runs. To qualify, a creator must be present on at least one of the campaign's required platforms. Optional filters (follower range, content category) narrow the pool further.
                            </p>
                        </div>

                        <div style={{
                            background: "var(--surface-container-low)",
                            border: "0.5px solid var(--border)",
                            borderRadius: "12px",
                            padding: "24px 26px",
                        }}>
                            <div style={{ display: "flex", alignItems: "baseline", gap: "14px", marginBottom: "16px" }}>
                                <div style={{
                                    fontFamily: "'SF Mono', 'Consolas', 'Roboto Mono', monospace",
                                    fontSize: "28px",
                                    fontWeight: 500,
                                    color: "var(--text)",
                                    opacity: 0.55,
                                    lineHeight: 1,
                                    letterSpacing: "-0.02em",
                                }}>
                                    02
                                </div>
                                <div style={{ height: "1px", background: "var(--border)", flexGrow: 1, marginBottom: "4px" }} />
                                <p style={{
                                    fontFamily: "var(--custom-badge)",
                                    fontSize: "11px",
                                    letterSpacing: "0.1em",
                                    textTransform: "uppercase",
                                    color: "var(--text)",
                                    fontWeight: 500,
                                    margin: 0,
                                }}>
                                    Vibe scoring
                                </p>
                            </div>
                            <div style={{ margin: "0 0 12px" }}>
                                <h4 style={{
                                    fontFamily: "var(--custom-heading)",
                                    fontSize: "20px",
                                    fontWeight: 500,
                                    color: "var(--text-h)",
                                    margin: 0,
                                    lineHeight: 1.3,
                                    letterSpacing: "-0.01em",
                                }}>
                                    RMSD
                                </h4>
                                <p style={{
                                    fontFamily: "var(--custom-badge)",
                                    fontSize: "13px",
                                    color: "var(--text)",
                                    opacity: 0.75,
                                    margin: "2px 0 0",
                                    fontStyle: "italic",
                                    letterSpacing: "0.01em",
                                }}>
                                    Root Mean Squared Deviation
                                </p>
                            </div>
                            <p style={{
                                fontFamily: "var(--custom-badge)",
                                fontSize: "14px",
                                color: "var(--text)",
                                lineHeight: 1.65,
                                margin: 0,
                            }}>
                                The campaign's target vibe, dialled in by the brand, is compared to the creator's measured vibe, extracted by multimodal affective computing models. Both are expressed across 8 Plutchik emotions. RMSD scores per-dimension alignment.
                            </p>
                        </div>
                    </div>
                </Container>
            </div>

            <HowScoreIsCalculatedModal open={scoreModalOpen} onClose={() => setScoreModalOpen(false)} />

            {/* filter step - narrows the creator pool BEFORE anything gets scored.
                has to run before matching, the backend won't score without it */}
            <div style={{ marginTop: "1.5rem" }}>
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

                    <div style={{ display: "flex", alignItems: "center", gap: "1rem", flexWrap: "wrap", marginTop: "1rem" }}>
                        <div>
                            <span className="stat-value" style={{ fontSize: "1.5rem" }}>
                                {filtering ? "…" : (candidateCount ?? "—")}
                            </span>
                            <p className="form-label">WOULD BE CONSIDERED</p>
                        </div>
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

                    {/* messages live down here now, next to the controls they're about */}
                    {notice && (
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "1rem" }}>
                            {notice}
                        </p>
                    )}
                    {error && <p className="error-text" style={{ marginTop: "0.75rem" }}>{error}</p>}
                </Container>
            </div>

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
