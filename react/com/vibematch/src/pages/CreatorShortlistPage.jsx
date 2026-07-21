import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import PillButton from "../components/screen elements/PillButton";
import EmotionPieChart from "../components/screen elements/EmotionPieChart";
import { exportAsTxt, exportAsCsv, exportAsXlsx } from "../utils/exportCreators";
import { useState, useEffect, useRef } from "react";
import LoadingPage from "./LoadingPage";
import { filterCreatorsForCampaign, runMatchingForCampaign } from "../controllers/campaignController";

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
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");

    // which chips are switched on. both start on, same as the backend's default
    const [activeDimensions, setActiveDimensions] = useState(DIMENSIONS.map(d => d.key));
    // how many creators cleared filtering - null until the first filter comes back
    const [candidateCount, setCandidateCount] = useState(null);
    const [filtering, setFiltering] = useState(false);
    const [matching, setMatching] = useState(false);
    // filtering invalidates whatever shortlist is on screen, so matching has to be
    // re-run before the results mean anything again
    const [canRunMatching, setCanRunMatching] = useState(false);

    // bumped every time the chips change, so a slow older filter response
    // can't overwrite the result of a newer one
    const filterRunRef = useRef(0);

    // re-filter whenever the campaign or the chips change. filtering only - the
    // guide wants matching to stay an explicit button press
    useEffect(() => {
        if (!campaign?.id) {
            setError("Select a campaign before viewing its shortlist.");
            setLoading(false);
            return;
        }

        // StrictMode double-fires effects in dev, so tag each run and ignore
        // anything that isn't the latest
        const runId = ++filterRunRef.current;
        let cancelled = false;

        setFiltering(true);
        setError("");
        setCanRunMatching(false);
        // the pool just changed, so whatever shortlist is on screen is out of date -
        // clear it rather than let it sit there looking current
        setCreators([]);

        filterCreatorsForCampaign(campaign.id, activeDimensions)
            .then((result) => {
                if (cancelled || runId !== filterRunRef.current) return;
                setCandidateCount(result.matchCount);
                setCanRunMatching(result.matchCount > 0);

                if (result.matchCount === 0) {
                    // no chips left to relax means nobody's even on the campaign's
                    // platforms - toggling more won't rescue it
                    setError((result.activeDimensions ?? []).length === 0
                        ? "No creators are on any platform this campaign requires. Try editing the campaign's channels."
                        : "No creators match every active filter. Try switching one off.");
                }
            })
            .catch(() => {
                if (cancelled || runId !== filterRunRef.current) return;
                setError("Could not filter creators for this campaign.");
            })
            .finally(() => {
                if (cancelled || runId !== filterRunRef.current) return;
                setFiltering(false);
                setLoading(false);
            });

        return () => { cancelled = true; };
    }, [campaign?.id, activeDimensions]);

    // flips a chip on/off - the effect above picks the change up and re-filters
    function toggleDimension(key) {
        setActiveDimensions(prev =>
            prev.includes(key) ? prev.filter(d => d !== key) : [...prev, key]
        );
    }

    function handleRunMatching() {
        setMatching(true);
        setError("");
        runMatchingForCampaign(campaign.id)
            .then((matchedCreators) => {
                setCreators(matchedCreators);
                if (matchedCreators.length === 0) {
                    setError(`Candidates were scored, but none cleared the ${campaign.vibeThreshold ?? 70}% threshold.`);
                }
            })
            .catch((err) => {
                // 409 = the cached candidate list expired (or the backend restarted).
                // only fix is to filter again, so send them back to that step
                if (err.response?.status === 409) {
                    setError("Your candidate selection expired. Filter again, then re-run matching.");
                    setCanRunMatching(false);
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
                <p>{error}</p>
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
            {error && <p className="error-text">{error}</p>}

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
                        <p>Status: {campaign.status ?? "NEW"}</p>
                        <p>Launch Date: {campaign.launchDate}</p>
                        <p>Platforms: {campaign.platforms.join(", ")}</p>
                        <p>Budget: {campaign.budget ? `R${campaign.budget}` : "T.B.A"}</p>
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

            {/* how-the-score-works explainer, straight from the design mockup.
                weights live in the backend's VibeMatchService - update both if they change */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <p className="form-label">HOW THE VIBEMATCH SCORE IS CALCULATED</p>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "-0.5rem" }}>
                        three signals, weighted and blended into one score for every creator
                    </p>
                    <div className="signal-grid">
                        <div className="signal-card">
                            <div className="signal-card-top">
                                <span className="signal-weight">60%</span>
                                <span className="signal-dot" style={{ backgroundColor: "var(--secondary-container)" }} />
                            </div>
                            <p className="signal-title">Emotional alignment (cosine similarity)</p>
                            <p className="signal-body">
                                Cosine similarity between the creator's aggregate emotion vector
                                and the campaign's target emotional profile.
                            </p>
                        </div>
                        <div className="signal-card">
                            <div className="signal-card-top">
                                <span className="signal-weight">25%</span>
                                <span className="signal-dot" style={{ backgroundColor: "var(--secondary)" }} />
                            </div>
                            <p className="signal-title">Category overlap (Jaccard)</p>
                            <p className="signal-body">
                                Set overlap between the creator's content categories and the
                                campaign's requested categories.
                            </p>
                        </div>
                        <div className="signal-card">
                            <div className="signal-card-top">
                                <span className="signal-weight">15%</span>
                                <span className="signal-dot" style={{ backgroundColor: "var(--primary)" }} />
                            </div>
                            <p className="signal-title">Platform compatibility</p>
                            <p className="signal-body">
                                Share of the campaign's platform requirements the creator satisfies.
                            </p>
                        </div>
                    </div>
                </Container>
            </div>

            {/* filter step - narrows the creator pool BEFORE anything gets scored.
                has to run before matching, the backend won't score without it */}
            <div style={{ marginTop: "1.5rem" }}>
                <Container>
                    <p className="form-label">WHO GETS CONSIDERED</p>
                    <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "-0.5rem" }}>
                        switch a filter off to widen the pool. being on one of the campaign's channels is always required.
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
                            <p className="form-label">CANDIDATES</p>
                        </div>
                        <button
                            className="btn-primary"
                            onClick={handleRunMatching}
                            disabled={!canRunMatching || filtering || matching}
                        >
                            {matching ? "MATCHING…" : "RUN MATCHING →"}
                        </button>
                    </div>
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
