import { EMOTION_COLOURS } from "./emotionHeatmapConfig";

// menu tile for the home page. used to be a loud coloured block screaming for
// attention - now it's a calm white card with a lil icon chip, very grown up
export function GeneralCard({ title, content, icon: Icon }) {
    return (
        <div className="campaign-card">
            {/* only draw the icon chip if the page actually passed us an icon */}
            {Icon && (
                <div style={{
                    width: "40px",
                    height: "40px",
                    borderRadius: "10px",
                    backgroundColor: "var(--surface-container)",
                    color: "var(--text-h)",
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    marginBottom: "1rem",
                }}>
                    <Icon size={20} />
                </div>
            )}
            <h2>{title}</h2>
            <p style={{ color: "var(--text)", fontSize: "14px" }}>
                {content}
            </p>
        </div>
    );
}

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

export function CampaignCard({ campaignName, brand = "", launchDate, onClick, status = "NEW", creatorCount = null, emotionalProfile = {}, keywords = [], vibeThreshold = 70 }) {
    // derive the top 2 emotions by score to show as vibe pills.
    // raw lowercase keys kept around for the colour lookup, uppercased only at render
    const topVibes = EMOTION_KEYS
        .filter(k => emotionalProfile[k] > 0)
        .sort((a, b) => emotionalProfile[b] - emotionalProfile[a])
        .slice(0, 2);

    return (
        <div className="campaign-card" onClick={onClick}>
            {/* transform (not marginTop!) nudges JUST this row up visually - the row still
                reserves its normal spot in the flow, so the h2/brand/etc below don't shift too */}
            <div style={{ display: "flex", justifyContent: "space-between", transform: "translateY(-8px)" }}>
                <span className="pill">{status}</span>
                <span className="form-label">{launchDate}</span>
            </div>
            <h2>{campaignName}</h2>
            {/* brand comes back null if a campaign lost its brand row - without the
                fallback this one line takes the whole campaigns page down with it */}
            <p className="form-label">{(brand ?? "").toUpperCase()}</p>

            {/* the campaign's keywords - what creators get filtered against */}
            {keywords.length > 0 && (
                <div style={{ display: "flex", gap: "0.4rem", flexWrap: "wrap", marginTop: "0.5rem" }}>
                    {keywords.map(k => (
                        <span key={k} className="pill">{k}</span>
                    ))}
                </div>
            )}

            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-end", marginTop: "1rem" }}>
                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                    {/* each vibe pill wears its own emotion colour now */}
                    {topVibes.map(v => (
                        <span key={v} className="pill" style={{ backgroundColor: EMOTION_COLOURS[v], borderColor: EMOTION_COLOURS[v], color: "#0b1c30" }}>
                            {v.toUpperCase()}
                        </span>
                    ))}
                </div>
                {/* same translate trick as the status pill up top - nudges this block right
                    without dragging the vibe pills next to it along for the ride */}
                <div style={{ transform: "translateX(8px)", textAlign: "right" }}>
                    {/* stat-value = mono font so the numbers line up card to card.
                        0 is a real answer (no matches yet), so we only fall back to
                        the dash when the count is actually missing */}
                    <span className="stat-value" style={{ fontSize: "1.5rem" }}>{creatorCount ?? "—"}</span>
                    <p className="form-label">CREATORS · ≥{vibeThreshold}%</p>
                </div>
            </div>
        </div>
    );
}

// same weights the backend blends the score with (VibeMatchService.java) - keep em matching!
const SCORE_WEIGHTS = { emotional: 0.60, category: 0.25, platform: 0.15 };

export function CreatorCard({ creator, onClick }) {
    // top 2 emotions by score
    const topVibes = Object.entries(creator.emotionalProfile ?? {})
        .filter(([, v]) => v > 0)
        .sort(([, a], [, b]) => b - a)
        .slice(0, 2)
        .map(([k]) => k.toUpperCase());

    // the alignment bar: each signal's slice is its weighted contribution to the
    // overall score, so the bar literally shows what the match is made of
    const emo = creator.emotionalAlignmentScore;
    const cat = creator.categoryOverlapScore;
    const plat = creator.platformCompatibilityScore;
    const hasSignals = emo != null && cat != null && plat != null;
    let segments = [];
    if (hasSignals) {
        const contributions = [
            { colour: "var(--secondary-container)", value: emo * SCORE_WEIGHTS.emotional },
            { colour: "var(--secondary)", value: cat * SCORE_WEIGHTS.category },
            { colour: "var(--primary)", value: plat * SCORE_WEIGHTS.platform },
        ];
        const total = contributions.reduce((sum, c) => sum + c.value, 0) || 1;
        segments = contributions.map(c => ({ ...c, width: (c.value / total) * 100 }));
    }

    return (
        <div className="campaign-card" onClick={onClick}>

            {/* the match score - big rounded number like the design mockup */}
            <div style={{ display: "flex", justifyContent: "flex-end", alignItems: "baseline", gap: "0.4rem" }}>
                <span className="match-score">{Math.round(creator.vibeMatchScore)}</span>
                <span className="form-label" style={{ marginBottom: 0 }}>match</span>
            </div>

            <h2>{creator.name}</h2>

            {/* platforms with handle and follower count */}
            {creator.platforms.map(p => (
                <p key={p.name} style={{ fontFamily: "var(--custom-body)", fontSize: "13px", color: "var(--text)", margin: "0.2rem 0" }}>
                    {p.name} · {p.handle} · {p.followers.toLocaleString()} followers
                </p>
            ))}

            {/* alignment bar - the three signals stacked into one stripe */}
            {hasSignals && (
                <>
                    <div className="align-bar">
                        {segments.map(s => (
                            <div key={s.colour} className="align-bar-seg" style={{ width: `${s.width}%`, backgroundColor: s.colour }} />
                        ))}
                    </div>
                    <div className="align-bar-labels">
                        <span>EMO {Math.round(emo)}</span>
                        <span>CAT {Math.round(cat)}</span>
                        <span>PLAT {Math.round(plat)}</span>
                    </div>
                </>
            )}

            {/* top vibe pills */}
            <div style={{ display: "flex", gap: "0.5rem", marginTop: "0.75rem", flexWrap: "wrap" }}>
                {topVibes.map(v => <span key={v} className="pill">{v}</span>)}
            </div>
        </div>
    );
}
