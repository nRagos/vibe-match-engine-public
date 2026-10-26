// the "01 pre-processing / 02 vibe scoring" explainer, moved out of the shortlist into the home roadmap.
// formula changes here need HowScoreIsCalculatedModal updating too (VibeMatchService owns the truth)
import RainbowWord from "./screen elements/RainbowWord";

export default function MatchExplainer() {
    return (
        // auto-fit not 1fr 1fr - two fixed columns go uncomfortably narrow inside a modal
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
                    fontFamily: "var(--custom-explainer)",
                    fontSize: "14px",
                    color: "var(--text)",
                    lineHeight: 1.65,
                    margin: 0,
                }}>
                    Before anyone is scored, the pool is narrowed to creators who are actually eligible. Being on YouTube is the one fixed requirement; follower range and keywords, where you have set them, cut it down further.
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
                        <RainbowWord word="Vibe" /> scoring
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
                        Measuring the gap
                    </h4>
                    <p style={{
                        fontFamily: "var(--custom-explainer)",
                        fontSize: "13px",
                        color: "var(--text)",
                        opacity: 0.75,
                        margin: "2px 0 0",
                        fontStyle: "italic",
                        letterSpacing: "0.01em",
                    }}>
                        the maths behind this is called RMSD
                    </p>
                </div>
                <p style={{
                    fontFamily: "var(--custom-explainer)",
                    fontSize: "14px",
                    color: "var(--text)",
                    lineHeight: 1.65,
                    margin: 0,
                }}>
                    Your target <RainbowWord word="vibe" /> is held up against the creator's measured <RainbowWord word="vibe" />, one emotion at a time across all eight. The further apart the two sit on average, the lower the score.
                </p>
            </div>
        </div>
    );
}
