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
        subtitle: "Two steps: who you're after, then how it should feel.",
        diagram: CampaignFlowDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>Keywords aren't decoration.</span> They're what creators get
                    filtered against, so "lifestyle, ootd" and "gaming, esports" pull genuinely
                    different people.
                </p>
                <p style={beat}>
                    <span style={lead}>The dials aren't a pie.</span> Each moves on its own, so a
                    campaign can be maxed on anticipation <em>and</em> joy at once — or describe the{" "}
                    <RainbowWord word="vibe" /> in a sentence and let the AI place them for you.
                </p>
                <p style={beat}>
                    <span style={lead}>The threshold is yours to move.</span> 70% by default. Up for
                    a pickier campaign, down to cast a wider net.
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
        subtitle: "Where the emotional profiles come from.",
        diagram: AnalysisPipelineDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>Nobody can be matched until we know what they feel like.</span>{" "}
                    Analysing a creator reads their real content — video, audio and frames — and turns
                    it into a profile on the same axes your campaign uses.
                </p>
                <p style={beat}>
                    <span style={lead}>It's once per creator, not once per campaign.</span> Every
                    campaign you build matches against the profile that already exists. Re-run it when
                    their content has moved on.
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
        subtitle: "And why each creator scored what they scored.",
        diagram: ShortlistRankingDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>Every campaign gets a card.</span> Brand, deadline, keywords,
                    its two strongest <RainbowWord word="vibe" /> emotions, and how many creators
                    cleared the threshold. A dash means matching hasn't run yet.
                </p>
                <p style={beat}>
                    <span style={lead}>Open one for the ranked shortlist.</span> Every creator who
                    cleared the bar, each showing how their profile lines up with what you asked for.
                </p>
                <p style={{ ...beat, marginBottom: "18px" }}>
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
        accent: "var(--card-4-accent)",
        ink: "var(--ink-on-accent)",
        title: "Browse creators",
        subtitle: "The whole roster, not just one campaign's shortlist.",
        diagram: CreatorGridDiagram,
        body: (
            <>
                <p style={beat}>
                    <span style={lead}>Everyone we've analysed lives here.</span> Searchable and
                    paginated, with their platforms and top <RainbowWord word="vibes" /> right on the
                    card.
                </p>
                <p style={beat}>
                    <span style={lead}>No campaign attached, so no match score.</span> Open a creator
                    for their full emotional profile, analysed content and{" "}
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
