import { ExitButton } from "../components/screen elements/Exit";
import { useLocation, useNavigate } from "react-router-dom";
import Container from "../components/screen elements/Container";
import { CreatorCard } from "../components/screen elements/Card";
import EmotionPieChart from "../components/screen elements/EmotionPieChart";
import { exportAsTxt, exportAsCsv, exportAsXlsx } from "../utils/exportCreators";
import { useState, useEffect, useRef } from "react";
import LoadingPage from "./LoadingPage";
import { runMatchingForCampaign } from "../controllers/campaignController";

export default function CreatorShortlistPage() {
    const location = useLocation();
    const navigate = useNavigate();
    const campaign = location.state?.campaign;
    const [creators, setCreators] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");

    // tracks whether the CURRENT effect run actually landed some creators,
    // so a late/duplicate failure can't stomp an error message over good results
    const hasResultsRef = useRef(false);

    useEffect(() => {
        if (!campaign?.id) {
            setError("Select a campaign before viewing its shortlist.");
            setLoading(false);
            return;
        }

        // react StrictMode fires this effect twice in dev, which sends two
        // matching requests racing the backend. "cancelled" makes sure only
        // the most recent effect run's outcome ever touches state
        let cancelled = false;
        hasResultsRef.current = false;

        setLoading(true);
        setError("");
        runMatchingForCampaign(campaign.id)
            .then((matchedCreators) => {
                if (cancelled) return;
                hasResultsRef.current = matchedCreators.length > 0;
                setCreators(matchedCreators);
                if (matchedCreators.length === 0) {
                    setError("No creators meet this campaign's threshold yet.");
                }
            })
            .catch(() => {
                // belt and braces: if we already have results, a stray failure
                // (dupe request, cancelled run) doesn't get to override them
                if (cancelled || hasResultsRef.current) return;
                setError("Could not run matching for this campaign.");
            })
            .finally(() => {
                if (!cancelled) setLoading(false);
            });

        return () => { cancelled = true; };
    }, [campaign?.id]);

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
                        <p>Creators Matched: {creators.length}</p>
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
