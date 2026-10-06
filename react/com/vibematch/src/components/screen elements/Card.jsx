import { Trash2 } from "lucide-react";
import { EMOTION_COLOURS } from "./emotionHeatmapConfig";
import CreatorAvatar from "./CreatorAvatar";
import VibeRadar from "./VibeRadar";

// menu tile for the home page. pass an accent and it wears the colour, then greys out on hover
export function GeneralCard({ title, content, icon: Icon, accent, ink }) {
    // only set these when there's an accent, otherwise var() fallbacks handle it
    const accentVars = accent
        ? { "--card-accent": accent, "--card-ink": ink ?? "var(--ink-on-accent)" }
        : undefined;

    return (
        <div className={accent ? "campaign-card campaign-card--accent" : "campaign-card"} style={accentVars}>
            {/* only draw the icon chip if the page actually passed us an icon */}
            {Icon && (
                <div style={{
                    width: "40px",
                    height: "40px",
                    borderRadius: "10px",
                    backgroundColor: "var(--chip-bg, var(--surface-container))",
                    color: "var(--card-ink, var(--text-h))",
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    marginBottom: "1rem",
                }}>
                    <Icon size={20} />
                </div>
            )}
            <h2>{title}</h2>
            {/* inline styles beat class rules, so the colour needs the var here too */}
            <p style={{ color: "var(--card-ink, var(--text))", fontSize: "14px" }}>
                {content}
            </p>
        </div>
    );
}

const EMOTION_KEYS = ["excitement","playfulness","edginess","serenity","empowerment","warmth","joy","anger","sadness","intensity","inspiration","seriousness"];

export function CampaignCard({ campaignName, brand = "", launchDate, onClick, onDelete, deleting = false, status = "NEW", creatorCount = null, emotionalProfile = {}, keywords = [], vibeThreshold = 70 }) {
    // top 2 emotions as vibe pills. keys stay lowercase for the colour lookup, uppercased at render
    const topVibes = EMOTION_KEYS
        .filter(k => emotionalProfile[k] > 0)
        .sort((a, b) => emotionalProfile[b] - emotionalProfile[a])
        .slice(0, 2);

    return (
        <div className="campaign-card" onClick={onClick}>
            {/* transform, not marginTop - the row keeps its spot so nothing below shifts */}
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", transform: "translateY(-8px)" }}>
                <span className="pill">{status}</span>
                <div style={{ display: "flex", alignItems: "center", gap: "0.5rem" }}>
                    <span className="form-label">{launchDate}</span>
                    {/* onDelete is optional - other CampaignCard usages render exactly as before without it */}
                    {onDelete && (
                        <button
                            className="icon-btn"
                            type="button"
                            aria-label="Delete campaign"
                            disabled={deleting}
                            // card itself navigates on click - don't let this bubble into that
                            onClick={(e) => { e.stopPropagation(); onDelete(); }}
                        >
                            <Trash2 size={16} />
                        </button>
                    )}
                </div>
            </div>
            <h2>{campaignName}</h2>
            {/* brand goes null if a campaign lost its brand row - no fallback = dead page */}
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
                        <span key={v} className="pill" style={{ backgroundColor: EMOTION_COLOURS[v], borderColor: EMOTION_COLOURS[v], color: "var(--ink-on-accent)" }}>
                            {v.toUpperCase()}
                        </span>
                    ))}
                </div>
                {/* same translate trick as the status pill - moves this without dragging the pills */}
                <div style={{ transform: "translateX(8px)", textAlign: "right" }}>
                    {/* mono font lines the numbers up card to card. 0 is a real answer, so only null gets the dash */}
                    <span className="stat-value" style={{ fontSize: "1.5rem" }}>{creatorCount ?? "—"}</span>
                    <p className="form-label">CREATORS · ≥{vibeThreshold}%</p>
                </div>
            </div>
        </div>
    );
}

// campaignEmotions + threshold are optional - the card works without a campaign in hand.
// showScore defaults true so every existing caller (the shortlist) renders byte-identically.
// onDelete/deleting are optional too - only View Creators passes them
export function CreatorCard({ creator, onClick, campaignEmotions, threshold, showScore = true, onDelete, deleting = false }) {
    // top 2 emotions by score
    const topVibes = Object.entries(creator.emotionalProfile ?? {})
        .filter(([, v]) => v > 0)
        .sort(([, a], [, b]) => b - a)
        .slice(0, 2)
        .map(([k]) => k.toUpperCase());

    // matching is emotion-only, so this one fill IS the match score, not a slice of it
    const emo = creator.emotionalAlignmentScore;
    const hasSignal = showScore && emo != null;

    return (
        <div className="campaign-card" onClick={onClick}>

            {/* onDelete is optional - the shortlist and campaign-flow usages of this card
                render exactly as before without it */}
            {onDelete && (
                <div style={{ display: "flex", justifyContent: "flex-end" }}>
                    <button
                        className="icon-btn"
                        type="button"
                        aria-label="Delete creator"
                        disabled={deleting}
                        // card itself navigates on click - don't let this bubble into that
                        onClick={(e) => { e.stopPropagation(); onDelete(); }}
                    >
                        <Trash2 size={16} />
                    </button>
                </div>
            )}

            {/* the match score, with the threshold under it so you see WHY they qualified.
                no campaign in this context = no score to show */}
            {showScore && (
                <>
                    <div style={{ display: "flex", justifyContent: "flex-end", alignItems: "baseline", gap: "0.4rem" }}>
                        <span className="match-score">{Math.round(creator.vibeMatchScore)}</span>
                        <span className="form-label" style={{ marginBottom: 0 }}>match</span>
                    </div>
                    {threshold != null && (
                        <p className="form-label" style={{ textAlign: "right", margin: "-0.25rem 0 0", opacity: 0.75 }}>
                            NEEDED ≥{threshold}%
                        </p>
                    )}
                </>
            )}

            {/* no profile = no vibe pills below, so say why instead of leaving a bare
                card. they'll never match a campaign until the analyse page has had a
                go at them */}
            {!creator.hasEmotionalProfile && (
                <div style={{ display: "flex", justifyContent: "flex-end" }}>
                    <span className="pill" style={{ backgroundColor: "var(--warning-container)", color: "var(--text-h)" }}>
                        NOT YET ANALYSED
                    </span>
                </div>
            )}

            {/* face to the name */}
            <div style={{ display: "flex", alignItems: "center", gap: "0.75rem" }}>
                <CreatorAvatar name={creator.name} src={creator.profileImageUrl} size={44} />
                <h2 style={{ margin: 0 }}>{creator.name}</h2>
            </div>

            {/* platforms with handle and follower count */}
            {creator.platforms.map(p => (
                <p key={p.name} style={{ fontFamily: "var(--custom-body)", fontSize: "13px", color: "var(--text)", margin: "0.2rem 0" }}>
                    {p.name} · {p.handle} · {p.followers.toLocaleString()} followers
                </p>
            ))}

            {/* alignment bar - fills to the emotional alignment score */}
            {hasSignal && (
                <>
                    <div className="align-bar">
                        <div className="align-bar-seg" style={{ width: `${emo}%`, backgroundColor: "var(--secondary-container)" }} />
                    </div>
                    <div className="align-bar-labels">
                        <span>EMOTIONAL ALIGNMENT {Math.round(emo)}</span>
                    </div>
                </>
            )}

            {/* mini radar, brand's ask vs reality. no labels at this size, they'd be unreadable */}
            {campaignEmotions && (
                <div style={{ marginTop: "0.75rem" }}>
                    <VibeRadar
                        campaignEmotions={campaignEmotions}
                        creatorEmotions={creator.emotionalProfile}
                        size={130}
                        showLabels={false}
                    />
                </div>
            )}

            {/* top vibe pills */}
            <div style={{ display: "flex", gap: "0.5rem", marginTop: "0.75rem", flexWrap: "wrap" }}>
                {topVibes.map(v => <span key={v} className="pill">{v}</span>)}
            </div>
        </div>
    );
}
