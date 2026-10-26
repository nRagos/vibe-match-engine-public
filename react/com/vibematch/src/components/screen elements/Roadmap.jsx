import { useState } from "react";
import { Link } from "react-router-dom";
import { Plus, BarChart3, Microscope, Users } from "lucide-react";
import Modal from "./Modal";
import RainbowWord from "./RainbowWord";
import MatchExplainer from "../MatchExplainer";
import HowScoreIsCalculatedModal from "../HowScoreIsCalculatedModal";
import {
    AnalysisPipelineDiagram,
    CampaignFlowDiagram,
    CreatorGridDiagram,
    ShortlistRankingDiagram,
} from "./CapabilityDiagrams";


// each popup is now a picture up top and a few short beats under it. a beat is one bold
// line that says the thing, then the detail - you can skim just the bold bits and still
// come away knowing how it works
const beat = {
    fontFamily: "var(--custom-explainer)",
    fontSize: "13.5px",
    color: "var(--text)",
    lineHeight: 1.6,
    margin: "0 0 12px",
};

const lead = { color: "var(--text-h)", fontWeight: 600 };

// card colours went pastel after the UI review ("consider more muted colours") -
// the old punchy ones were #fbbf24 / #7fdc60 / #42dfed / #e06ab2 if we ever miss them.
// popup titles now match the card labels word for word, the review caught them drifting
const CAPABILITIES = [
    {
        id: "create",
        label: "Build a campaign",
        blurb: "Describe the brief, dial in the feeling.",
        cta: "Create your campaign →",
        route: "/newcampaign",
        icon: Plus,
        accent: "var(--card-1-accent)",
        ink: "var(--ink-on-accent)",
        title: "Build a campaign",
        subtitle: "Two steps: who you want to reach, then how their content should feel.",
        diagram: CampaignFlowDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>A campaign is a simple brief.</span> It sets out who you want to
                    reach and the feeling their content should already carry. VibeMatch handles the
                    rest.
                </p>
                <p style={beat}>
                    <span style={lead}>Keywords decide who is considered at all.</span> A campaign
                    tagged "lifestyle, ootd" and one tagged "gaming, esports" draw from two very
                    different pools of creators.
                </p>
                <p style={beat}>
                    <span style={lead}>The dials set the feeling.</span> Each of the eight emotions
                    moves independently, so a single campaign can sit high on anticipation{" "}
                    <em>and</em> joy at the same time. If you would rather put it into words, describe
                    the <RainbowWord word="vibe" /> in a sentence and the AI will set the dials for
                    you.
                </p>
                <p style={beat}>
                    <span style={lead}>The threshold decides who makes the cut.</span> Any creator
                    whose match score falls below it, 70% by default, is left off the shortlist. Raise
                    it for a pickier campaign; lower it to cast a wider net.
                </p>
            </>
        ),
    },
    {
        id: "creators",
        label: "Analyse a creator",
        // this is the only RainbowWord that renders ON the card face (not in its
        // popup), so it needs the card-tuned palette - see tone="card" in RainbowWord
        blurb: <>AI reads their content and profiles the <RainbowWord word="vibe" tone="card" />.</>,
        cta: "Analyse a creator →",
        route: "/analysecreator",
        icon: Microscope,
        accent: "var(--card-2-accent)",
        ink: "var(--ink-on-accent)",
        title: "Analyse a creator",
        subtitle: "Where every emotional profile comes from.",
        diagram: AnalysisPipelineDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>The profile comes from the content.</span> VibeMatch watches a
                    creator's recent YouTube Shorts and measures the emotional tone those videos put
                    across. The resulting profile reflects what a viewer picks up on screen; the
                    creator's own mood off camera plays no part.
                </p>
                <p style={beat}>
                    <span style={lead}>One analysis serves every campaign.</span> Once a creator has a
                    profile, every campaign you build is matched against it. Re-run the analysis when
                    their content moves on.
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
        icon: BarChart3,
        accent: "var(--card-3-accent)",
        ink: "var(--ink-on-accent)",
        title: "Review your matches",
        subtitle: "And why each creator scored the way they did.",
        diagram: ShortlistRankingDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>Every campaign ends up here.</span> Once creators have been
                    analysed, VibeMatch compares each profile against your target and ranks everyone
                    who clears the threshold.
                </p>
                <p style={beat}>
                    <span style={lead}>Each campaign has its own card.</span> It shows the brand, the
                    deadline, the keywords, the campaign's two strongest{" "}
                    <RainbowWord word="vibe" /> emotions, and how many creators cleared the threshold.
                    A dash in place of that number means matching has not run yet.
                </p>
                <p style={beat}>
                    <span style={lead}>Open a card for the ranked shortlist.</span> It lists every
                    creator who cleared the bar, each showing how closely their profile lines up with
                    what you asked for.
                </p>
                <p style={{ ...beat, marginBottom: "18px" }}>
                    Two things happen behind each score, and they are easy to mix up:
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
        accent: "var(--card-4-accent)",
        ink: "var(--ink-on-accent)",
        title: "Browse creators",
        subtitle: "The full roster, beyond any one campaign's shortlist.",
        diagram: CreatorGridDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>Every creator VibeMatch has analysed lives here,</span> whether
                    or not they are attached to a campaign yet. The list is searchable and paginated,
                    and each card shows the creator's platform and top{" "}
                    <RainbowWord word="vibes" /> at a glance.
                </p>
                <p style={beat}>
                    <span style={lead}>Match scores need a campaign.</span> The roster sits outside
                    any single campaign, however, so there is no target to measure creators against
                    here. Open a creator to see their full emotional profile, analysed content, and{" "}
                    <RainbowWord word="vibe" /> timeline.
                </p>
            </>
        ),
    },
];

export default function Roadmap() {
    const [openId, setOpenId] = useState(null);
    const [scoreModalOpen, setScoreModalOpen] = useState(false);

    const open = CAPABILITIES.find(c => c.id === openId);
    // the picture for whichever popup is open. capitalised because JSX only treats a
    // capital-letter name as a component - lowercase and it'd render a <diagram> tag
    const Diagram = open?.diagram;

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
                            data-tour={`card-${c.id}`}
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
                {/* picture first, words second - it wears the card's own colour so the
                    popup still feels like the card you clicked */}
                {Diagram && <Diagram accent={open.accent} />}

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
