// the two-card "01 pre-processing / 02 vibe scoring" explainer. used to be welded
// into the shortlist page, now it lives in the home roadmap where people actually
// meet it before they're confused.
// if the scoring formula changes, update HowScoreIsCalculatedModal too
// (VibeMatchService owns the truth)
export default function MatchExplainer() {
    return (
        // auto-fit instead of the old hard 1fr 1fr - inside a modal two fixed columns
        // get uncomfortably narrow, this lets them stack when there's no room
        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(240px, 1fr))", gap: "1rem" }}>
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
    );
}
