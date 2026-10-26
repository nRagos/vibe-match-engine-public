import { Trash2 } from "lucide-react";
import { EMOTION_KEYS, EMOTION_COLOURS } from "./emotionHeatmapConfig";
import { softPillStyle } from "../../utils/contrast";
import CreatorAvatar from "./CreatorAvatar";
// VibeRadar benched off the card - the profile page still uses it
// import VibeRadar from "./VibeRadar";
import ScoreInfoButton from "./ScoreInfoButton";
import MatchExplanation from "../MatchExplanation";
import { canEditCampaignEmotions, emotionEditRestriction } from "../../utils/campaignEmotions";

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


export function CampaignCard({ campaignName, brand = "", launchDate, onClick, onDelete, onEditEmotions, deleting = false, status = "NEW", creatorCount = null, emotionalProfile = {}, keywords = [], vibeThreshold = 70 }) {
    // top 2 emotions as vibe pills. keys stay lowercase for the colour lookup, uppercased at render
    const topVibes = EMOTION_KEYS
        .filter(k => emotionalProfile[k] > 0)
        .sort((a, b) => emotionalProfile[b] - emotionalProfile[a])
        .slice(0, 2);

    return (
        <div className="campaign-card" onClick={onClick}>
            {/* transform, not marginTop - the row keeps its spot so nothing below shifts */}
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", transform: "translateY(-8px)" }}>
                <span className="pill pill--sm">{status}</span>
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
            <h2>{onClick ? <button type="button" className="card-title-button" aria-label={`Open campaign ${campaignName}`}
                onClick={event => { event.stopPropagation(); onClick(); }}>{campaignName}</button> : campaignName}</h2>
            {onEditEmotions && (canEditCampaignEmotions(status)
                ? <button className="btn-secondary btn--compact" type="button" disabled={deleting}
                    onClick={event => { event.stopPropagation(); onEditEmotions(); }}>Edit emotions</button>
                : <p className="explainability-meta">{emotionEditRestriction(status)}</p>)}
            {/* brand goes null if a campaign lost its brand row - no fallback = dead page */}
            <p className="form-label">{(brand ?? "").toUpperCase()}</p>

            {/* the campaign's keywords - what creators get filtered against. small pills on
                purpose: context, not the headline (UI review wanted a visible pecking order) */}
            {keywords.length > 0 && (
                <div style={{ display: "flex", gap: "0.35rem", flexWrap: "wrap", marginTop: "0.5rem" }}>
                    {keywords.map(k => (
                        <span key={k} className="pill pill--sm">{k}</span>
                    ))}
                </div>
            )}

            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-end", marginTop: "1rem" }}>
                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                    {/* each vibe pill wears a soft tint of its emotion colour - full-strength
                        blobs were loud and hard to read (UI review) */}
                    {topVibes.map(v => (
                        <span key={v} className="pill" style={softPillStyle(EMOTION_COLOURS[v])}>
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

// threshold is optional - the card works without a campaign in hand.
// showScore defaults true (the shortlist); View Creators turns it off.
// onDelete/deleting are optional too - only View Creators passes them
export function CreatorCard({ creator, onClick, threshold, showScore = true, onDelete, deleting = false }) {
    // top 2 emotions by score - keys stay lowercase so they can find their colour
    const topVibes = Object.entries(creator.emotionalProfile ?? {})
        .filter(([, v]) => v > 0)
        .sort(([, a], [, b]) => b - a)
        .slice(0, 2)
        .map(([k]) => k);

    // green if they comfortably cleared the bar, amber if they only just scraped in
    const score = Number((creator.vibeMatchScore ?? 0).toFixed(2));
    const cleared = (creator.vibeMatchScore ?? 0) >= (threshold ?? 70);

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

            {/* no profile = no vibe pills below, so say why instead of leaving a bare
                card. they'll never match a campaign until the analyse page has had a
                go at them */}
            {!creator.hasEmotionalProfile && (
                <div style={{ display: "flex", justifyContent: "flex-end" }}>
                    <span className="pill pill--sm" style={{ backgroundColor: "var(--warning-container)", color: "var(--text-h)" }}>
                        NOT YET ANALYSED
                    </span>
                </div>
            )}

            {/* face to the name */}
            <div style={{ display: "flex", alignItems: "center", gap: "0.75rem" }}>
                <CreatorAvatar name={creator.name} src={creator.profileImageUrl} size={44} />
                <h2 style={{ margin: 0 }}>{onClick ? <button type="button" className="card-title-button" aria-label={`View creator ${creator.name}`}
                    onClick={event => { event.stopPropagation(); onClick(); }}>{creator.name}</button> : creator.name}</h2>
            </div>

            {/* the match score is THE thing on this card now - big, coloured, first thing
                your eye hits (UI review). the needed-% sits next to it so you see WHY
                they qualified. no campaign in this context = no score to show */}
            {showScore && (
                <div style={{ marginTop: "0.75rem" }}>
                    {/* badge + (i) stay glued together, the needed-% tucks underneath */}
                    <div style={{ display: "flex", alignItems: "center", gap: "0.4rem" }}>
                        <span className={cleared ? "score-badge score-badge--good" : "score-badge score-badge--meh"}>
                            {score}% <small>match</small>
                        </span>
                        <ScoreInfoButton />
                    </div>
                    {threshold != null && (
                        <p className="form-label" style={{ margin: "0.35rem 0 0", opacity: 0.75 }}>
                            NEEDED ≥{threshold}%
                        </p>
                    )}
                    <MatchExplanation explanation={creator.matchExplanation} />
                </div>
            )}

            {/* platforms with handle and follower count */}
            {(creator.platforms ?? []).map(p => (
                <p key={p.name} style={{ fontFamily: "var(--custom-body)", fontSize: "13px", color: "var(--text)", margin: "0.2rem 0" }}>
                    {p.name} · {p.handle} · {p.followers == null ? "Audience unavailable" : `${p.followers.toLocaleString()} ${p.name?.toLowerCase() === "youtube" ? "subscribers" : "followers"}`}
                </p>
            ))}

            {/* benched: the alignment bar and mini radar. the review said they were noise on
                a card - the bar repeated the score and the radar was too small to read.
                the full radar still lives on the creator profile, one click away
            <div className="align-bar">...</div>
            <VibeRadar campaignEmotions={campaignEmotions} creatorEmotions={creator.emotionalProfile} size={130} showLabels={false} />
            */}

            {/* top vibe pills, soft-tinted in their own emotion colour */}
            <div style={{ display: "flex", gap: "0.5rem", marginTop: "0.75rem", flexWrap: "wrap" }}>
                {topVibes.map(v => <span key={v} className="pill" style={softPillStyle(EMOTION_COLOURS[v])}>{v}</span>)}
            </div>

            {/* tells you the card is clickable and where the detail went */}
            {showScore && (
                <span className="btn-tertiary" style={{ alignSelf: "flex-start", marginTop: "0.5rem", fontSize: "12px", padding: 0 }}>
                    See the full breakdown →
                </span>
            )}
        </div>
    );
}
