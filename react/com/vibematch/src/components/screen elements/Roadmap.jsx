import { useState } from "react";
import { Link } from "react-router-dom";
import { Plus, Megaphone, ScanSearch, Users } from "lucide-react";
import Modal from "./Modal";
import MatchExplainer from "../MatchExplainer";
import HowScoreIsCalculatedModal from "../HowScoreIsCalculatedModal";


// shared bits of styling for the popup copy, so every paragraph doesn't repeat itself
const bodyText = {
    fontFamily: "var(--custom-badge)",
    fontSize: "14px",
    color: "var(--text)",
    lineHeight: 1.65,
    margin: "0 0 12px",
};

const CAPABILITIES = [
    {
        id: "create",
        label: "Build a campaign",
        blurb: "Describe the brief, dial in the feeling.",
        cta: "Create your campaign →",
        route: "/newcampaign",
        icon: Plus,
        accent: "#f5b301",
        ink: "#0b1c30",
        title: "Create a campaign",
        subtitle: "Two steps: who you're after, then how it should feel.",
        body: (
            <>
                <p style={bodyText}>
                    Step one is the practical stuff — which channels you care about, how big a
                    following you're after on each, and the keywords describing your campaign's
                    world. Those keywords aren't decoration: they're what creators get filtered
                    against, so "lifestyle, ootd" and "gaming, esports" pull genuinely different
                    people.
                </p>
                <p style={bodyText}>
                    Step two is the feeling. Twelve sliders from excitement to seriousness — set
                    them however the campaign should land. They're independent, not a pie, so a
                    campaign can be maxed on inspiration <em>and</em> joy at the same time. You can
                    also just describe the vibe in a sentence and let the AI place them for you,
                    then adjust.
                </p>
                <p style={bodyText}>
                    Last thing on step two is the threshold — the score a creator has to clear to
                    make your shortlist. It defaults to 70%. Drag it up for a pickier campaign, down
                    to cast a wider net.
                </p>
            </>
        ),
    },
    {
        id: "creators",
        label: "Analyse a creator",
        blurb: "AI reads their content and profiles the vibe.",
        cta: "Analyse a creator →",
        route: "/analysecreator",
        icon: ScanSearch,
        accent: "#065f46",
        ink: "#ffffff",
        title: "Find creators",
        subtitle: "Where the emotional profiles come from.",
        body: (
            <>
                <p style={bodyText}>
                    A creator can't be matched until we know what they actually feel like. Analysing
                    one runs their content through AI that reads the real thing — video and audio,
                    plus images and frames — and turns it into an emotional profile across the same
                    axes your campaign uses.
                </p>
                <p style={bodyText}>
                    It's a one-time-ish job. Once a creator's profile exists, every campaign you
                    ever build can match against it — you don't re-analyse per campaign. Re-run it
                    when their content has moved on and you want the profile refreshed.
                </p>
            </>
        ),
    },
    {
        id: "campaigns",
        label: "Review your matches",
        blurb: "Ranked shortlists, and why each creator scored.",
        cta: "Browse your campaigns →",
        route: "/viewcampaigns",
        icon: Megaphone,
        accent: "#1e3a8a",
        ink: "#ffffff",
        title: "Campaigns and their shortlists",
        subtitle: "And why each creator scored what they scored.",
        body: (
            <>
                <p style={bodyText}>
                    Every campaign you've made gets a card — the brand, the deadline, the
                    keywords it filters on, and its two strongest vibe emotions so you can tell
                    campaigns apart without opening them. Bottom right is the number of creators
                    shortlisted next to the threshold they had to clear. A dash means matching
                    hasn't run yet.
                </p>
                <p style={bodyText}>
                    Open one and you get its shortlist — every creator who cleared the threshold,
                    ranked, each showing how their emotional profile lines up with what you asked
                    for.
                </p>
                <p style={{ ...bodyText, marginBottom: "18px" }}>
                    Two things happen behind that number, and they're easy to mix up:
                </p>
            </>
        ),
        // this is the one that carries the explainer - it's where a score first shows
        // up, so it's where "where did that come from?" hits
        showExplainer: true,
    },
    {
        id: "browse",
        label: "Browse creators",
        blurb: "Everyone we've analysed, in one grid.",
        cta: "Browse creators →",
        route: "/viewcreators",
        icon: Users,
        accent: "var(--error)",
        ink: "#ffffff",
        title: "Every creator we know about",
        subtitle: "The whole roster, not just one campaign's shortlist.",
        body: (
            <>
                <p style={bodyText}>
                    Every creator who's been analysed lives here — searchable, paginated,
                    with their platforms and top vibes right on the card.
                </p>
                <p style={bodyText}>
                    No campaign attached, so there's no match score. Open a creator to see
                    their full emotional profile, analysed content, and vibe timeline instead.
                </p>
            </>
        ),
    },
];

export default function Roadmap() {
    const [openId, setOpenId] = useState(null);
    const [scoreModalOpen, setScoreModalOpen] = useState(false);

    const open = CAPABILITIES.find(c => c.id === openId);

    // close this popup first, then open the big one - two modals stacked means two
    // escape-key listeners fighting over who closes
    function openScoreModal() {
        setOpenId(null);
        setScoreModalOpen(true);
    }

    return (
        <>
            <section className="capability-grid" aria-label="What you can do with VibeMatch">
                {CAPABILITIES.map(c => {
                    const Icon = c.icon;
                    return (
                        <div
                            key={c.id}
                            className="capability-card"
                            style={{ "--card-accent": c.accent, "--card-ink": c.ink }}
                        >
                            {/* invisible link stretched over the whole card. keeps the markup
                                valid (no button inside an anchor) and you still get proper
                                keyboard focus + right-click-open-in-new-tab */}
                            <Link to={c.route} className="capability-hit" aria-label={c.cta} />

                            <div className="capability-chip"><Icon size={20} /></div>
                            <h3 className="capability-title">{c.label}</h3>
                            <p className="capability-blurb">{c.blurb}</p>
                            <button
                                type="button"
                                className="capability-help"
                                onClick={() => setOpenId(c.id)}
                                aria-haspopup="dialog"
                            >
                                How does this work?
                            </button>
                        </div>
                    );
                })}
            </section>

            {/* one modal, whichever capability is open pours its content into it */}
            <Modal
                open={Boolean(open)}
                onClose={() => setOpenId(null)}
                title={open?.title}
                subtitle={open?.subtitle}
            >
                {open?.body}

                {open?.showExplainer && (
                    <>
                        <MatchExplainer />
                        <button
                            onClick={openScoreModal}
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
                                marginTop: "18px",
                            }}
                        >
                            See how it all works ↗
                        </button>
                    </>
                )}

                <div style={{ marginTop: "20px" }}>
                    <Link to={open?.route ?? "/"} className="btn-secondary" onClick={() => setOpenId(null)}>
                        TAKE ME THERE →
                    </Link>
                </div>
            </Modal>

            <HowScoreIsCalculatedModal open={scoreModalOpen} onClose={() => setScoreModalOpen(false)} />
        </>
    );
}
