import { useState } from "react";
import { Link } from "react-router-dom";
import Modal from "./Modal";
import MatchExplainer from "../MatchExplainer";
import HowScoreIsCalculatedModal from "../HowScoreIsCalculatedModal";

// the "how do I even use this" strip at the top of home. four numbered nodes on a
// line - click one and it explains itself. purely explanatory, the nav bar is still
// how you actually get places (each popup has a link though, we're not monsters)

// shared bits of styling for the popup copy, so every paragraph doesn't repeat itself
const bodyText = {
    fontFamily: "var(--custom-badge)",
    fontSize: "14px",
    color: "var(--text)",
    lineHeight: 1.65,
    margin: "0 0 12px",
};

const ROADMAP_STEPS = [
    {
        id: "create",
        label: "Create a campaign",
        route: "/newcampaign",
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
        label: "Find creators",
        route: "/analysecreator",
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
        label: "View campaigns",
        route: "/viewcampaigns",
        title: "View campaigns",
        subtitle: "Everything you've built, at a glance.",
        body: (
            <>
                <p style={bodyText}>
                    Every campaign you've made gets a card. On it: the brand, the launch date, the
                    keywords it filters on, and its two strongest vibe emotions so you can tell
                    campaigns apart without opening them.
                </p>
                <p style={bodyText}>
                    Bottom right of each card is the number of creators currently shortlisted, next
                    to the threshold they had to clear — that's the <strong>≥70%</strong> style
                    label. A dash instead of a number means matching hasn't been run yet.
                </p>
                <p style={bodyText}>
                    Click any card to open its shortlist.
                </p>
            </>
        ),
    },
    {
        id: "matched",
        label: "See who matched",
        route: "/viewcampaigns",
        title: "See who matched",
        subtitle: "And why they scored what they scored.",
        body: (
            <>
                <p style={bodyText}>
                    Open a campaign and you get its shortlist — every creator who cleared the
                    threshold, ranked. Each one shows their match score and how their emotional
                    profile lines up with what you asked for.
                </p>
                <p style={{ ...bodyText, marginBottom: "18px" }}>
                    Two things happen behind that number, and they're easy to mix up:
                </p>
            </>
        ),
        // step four is the one that carries the explainer - it's the moment a number
        // shows up on screen, so it's the moment "where did that come from?" hits
        showExplainer: true,
    },
];

export default function Roadmap() {
    const [openStep, setOpenStep] = useState(null);
    const [scoreModalOpen, setScoreModalOpen] = useState(false);

    const step = ROADMAP_STEPS.find(s => s.id === openStep);

    // close the roadmap popup first, then open the big one - two modals stacked on top
    // of each other means two escape-key listeners fighting over who closes
    function openScoreModal() {
        setOpenStep(null);
        setScoreModalOpen(true);
    }

    return (
        <>
            <section className="roadmap" aria-label="How VibeMatch works">
                {ROADMAP_STEPS.map((s, i) => (
                    <button
                        key={s.id}
                        type="button"
                        className="roadmap-step"
                        onClick={() => setOpenStep(s.id)}
                        aria-haspopup="dialog"
                    >
                        <span className="roadmap-node">{i + 1}</span>
                        <span className="roadmap-label">{s.label}</span>
                        <span className="roadmap-hint">what's this?</span>
                    </button>
                ))}
            </section>

            {/* one modal, whichever step is open pours its content into it */}
            <Modal
                open={Boolean(step)}
                onClose={() => setOpenStep(null)}
                title={step?.title}
                subtitle={step?.subtitle}
            >
                {step?.body}

                {step?.showExplainer && (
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
                    <Link to={step?.route ?? "/"} className="btn-secondary" onClick={() => setOpenStep(null)}>
                        TAKE ME THERE →
                    </Link>
                </div>
            </Modal>

            <HowScoreIsCalculatedModal open={scoreModalOpen} onClose={() => setScoreModalOpen(false)} />
        </>
    );
}
