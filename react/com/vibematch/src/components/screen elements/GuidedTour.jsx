import { useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
    Home, BarChart3, Users, Microscope, Settings as SettingsIcon, Plus,
    ListChecks, ToggleLeft, Search, Link2, FileText, AlignLeft, Hash, Calendar,
    LayoutGrid, SlidersHorizontal, ArrowRight,
} from "lucide-react";
import Modal from "./Modal";
import useDialogFocus from "../../utils/useDialogFocus";

// one step set per page the tour knows about, keyed by route. whichever page
// you're on when you open the tour from Settings is the one you get - this file
// is the only place that needs to know what each page's tour actually says.
// a route that isn't listed here falls back to "/" (see the component below)
const STEP_SETS = {
    "/": {
        introSubtitle: "A short tour of the nav bar and the home page cards.",
        steps: [
            {
                target: '[data-tour="nav-home"]',
                icon: Home,
                title: "Home",
                text: "Your starting point - a quick snapshot of your campaigns, plus shortcuts to everything else.",
            },
            {
                target: '[data-tour="nav-build"]',
                icon: Plus,
                title: "Build Campaign",
                text: "Jump straight to a new campaign from anywhere - the same form the Build a campaign card opens.",
            },
            {
                target: '[data-tour="nav-analysis"]',
                icon: Microscope,
                title: "Creator Analysis",
                text: "Analyse a new creator's YouTube Shorts here. It builds a profile that every future campaign can match against.",
            },
            {
                target: '[data-tour="nav-campaigns"]',
                icon: BarChart3,
                title: "Campaigns",
                text: "Every campaign you've built. Open one for its ranked shortlist, and why each creator scored the way they did.",
            },
            {
                target: '[data-tour="nav-creators"]',
                icon: Users,
                title: "Creators",
                text: "The full creator roster - everyone VibeMatch has analysed, whether or not they're attached to a campaign yet.",
            },
            {
                target: '[data-tour="nav-settings"]',
                icon: SettingsIcon,
                title: "Settings",
                text: "Switch themes - including three colourblind-friendly ones - and find this tour again whenever you need it.",
            },
            {
                target: '[data-tour="card-create"]',
                icon: Plus,
                title: "Build a campaign",
                text: "Describe who you want to reach and the feeling their content should carry. VibeMatch scores every creator against it.",
            },
            {
                target: '[data-tour="card-creators"]',
                icon: Microscope,
                title: "Analyse a creator",
                text: "VibeMatch watches a creator's recent Shorts and measures the emotional tone, building a profile that outlives any one campaign.",
            },
            {
                target: '[data-tour="card-campaigns"]',
                icon: BarChart3,
                title: "Review your matches",
                text: "See your ranked shortlists, and a full breakdown of why each creator landed the score they did.",
            },
            {
                target: '[data-tour="card-browse"]',
                icon: Users,
                title: "Browse creators",
                text: "Every analysed creator in one searchable, paginated grid.",
            },
        ],
    },

    "/newcampaign": {
        introSubtitle: "A short tour of building a campaign.",
        accentClass: "btn-primary--shade1",
        steps: [
            {
                // StepTwo's own fields don't exist until you click Next, so this
                // page's tour only covers what's actually on screen right now
                target: ".form-row",
                icon: FileText,
                title: "Name & brand",
                text: "Give the campaign a name and attach it to a brand - both show up on its card once it's built.",
            },
            {
                target: 'textarea[name="description"]',
                icon: AlignLeft,
                title: "Describe the brief",
                text: "A few sentences on what's launching and the feeling it should carry. Turn this into emotion dials with AI on the next step.",
            },
            {
                target: 'input[name="keywords"]',
                icon: Hash,
                title: "Keywords",
                text: "Comma-separated tags that decide which creators are even considered, e.g. \"lifestyle, ootd\".",
            },
            {
                target: 'input[name="launchDate"]',
                icon: Calendar,
                title: "Deadline",
                text: "The date you need creators matched by.",
            },
            {
                target: ".slider-wrapper",
                icon: Users,
                title: "Subscriber range",
                text: "Narrow the pool by YouTube subscriber count, or leave it wide open.",
            },
            {
                target: ".btn-primary--card1",
                icon: ArrowRight,
                title: "Next",
                text: "Moves on to the emotion dials - the actual vibe part of the brief.",
            },
        ],
    },

    "/analysecreator": {
        introSubtitle: "A short tour of analysing a creator.",
        accentClass: "btn-primary--shade2",
        steps: [
            {
                target: ".analysis-workflow",
                icon: ListChecks,
                title: "How this works",
                text: "Three steps: find their recent Shorts, analyse them oldest to newest, then fold the results into their weighted profile.",
            },
            {
                target: ".creator-mode-picker",
                icon: ToggleLeft,
                title: "Existing or new",
                text: "Re-analyse a creator you already have, or start fresh with someone new.",
            },
            {
                target: ".analyse-creator-form select",
                icon: Search,
                title: "Pick a creator",
                text: "Search and select from everyone you've already got on file.",
            },
            {
                target: ".analyse-field-row",
                icon: Link2,
                title: "Their channel",
                text: "Their YouTube handle, and how many recent uploads to check.",
            },
            {
                target: ".analyse-submit",
                icon: Microscope,
                title: "Analyse",
                text: "Kicks off the full pipeline - discovery, Gemini, Imentiv, all in one go.",
            },
        ],
    },

    "/viewcampaigns": {
        introSubtitle: "A short tour of your campaigns.",
        accentClass: "btn-primary--shade3",
        steps: [
            {
                target: ".campaign-search-row",
                icon: Search,
                title: "Search",
                text: "Find a campaign by name.",
            },
            {
                target: ".campaign-grid",
                icon: LayoutGrid,
                title: "Your campaigns",
                text: "Every campaign you've built. Click one open its ranked shortlist.",
            },
            {
                target: ".campaign-toolbar",
                icon: SlidersHorizontal,
                title: "Paging",
                text: "How many show per page, and how many you've got in total.",
            },
            {
                target: ".pager",
                icon: ArrowRight,
                title: "Flip pages",
                text: "Only shows up once there's more than one page of campaigns.",
            },
        ],
    },

    "/viewcreators": {
        introSubtitle: "A short tour of your creators.",
        accentClass: "btn-primary--shade4",
        steps: [
            {
                target: ".campaign-search-row",
                icon: Search,
                title: "Search",
                text: "Find a creator by name.",
            },
            {
                target: ".campaign-grid",
                icon: LayoutGrid,
                title: "The full roster",
                text: "Everyone VibeMatch has analysed, whether or not they're attached to a campaign yet.",
            },
            {
                target: ".campaign-toolbar",
                icon: SlidersHorizontal,
                title: "Paging",
                text: "How many show per page, and how many you've got in total.",
            },
            {
                target: ".pager",
                icon: ArrowRight,
                title: "Flip pages",
                text: "Only shows up once there's more than one page of creators.",
            },
        ],
    },
};

// TopNav only mounts this while the tour is open ({tourOpen && <GuidedTour .../>}),
// so every render here starts completely fresh - no cookies, no "already seen it"
// flag, no reset-on-reopen effect needed, it just runs from the top every time
export default function GuidedTour({ onClose }) {
    const navigate = useNavigate();
    const location = useLocation();
    const [stage, setStage] = useState("intro"); // intro | tour | done
    const [stepIndex, setStepIndex] = useState(0);
    const [rect, setRect] = useState(null);
    const rafRef = useRef(null);
    const tourPanel = useRef(null);
    // Gabriel: the spotlight is a dialog too; keep keyboard users on its controls.
    useDialogFocus(tourPanel, stage === "tour", onClose);

    // whichever page you were on when you opened this is the tour you get - a
    // page this file doesn't know about falls back to the home tour instead
    const knownRoute = Object.prototype.hasOwnProperty.call(STEP_SETS, location.pathname);
    const { introSubtitle, accentClass, steps: STEPS } = STEP_SETS[knownRoute ? location.pathname : "/"];

    // only hop pages for that fallback case - a recognised page keeps you right
    // where you are, since that's the whole point of a per-page tour
    useEffect(() => {
        if (!knownRoute) navigate("/");
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // tracks the current target's screen position every frame instead of wiring up
    // scroll/resize listeners - cheap for a handful of steps, and it means the halo
    // never drifts out of sync, however the page got there. a target that doesn't
    // exist right now (an empty grid, a toolbar gated on there being any results)
    // just means no halo for that step - the card still shows its text
    useEffect(() => {
        if (stage !== "tour") return;
        let cancelled = false;
        const step = STEPS[stepIndex];
        const target = document.querySelector(step.target);
        target?.scrollIntoView({ behavior: "smooth", block: "center" });

        const track = () => {
            if (cancelled) return;
            const node = document.querySelector(step.target);
            if (node) {
                const r = node.getBoundingClientRect();
                setRect(prev => (
                    prev
                    && Math.abs(prev.left - r.left) < 0.5
                    && Math.abs(prev.top - r.top) < 0.5
                    && Math.abs(prev.width - r.width) < 0.5
                    && Math.abs(prev.height - r.height) < 0.5
                ) ? prev : { left: r.left, top: r.top, width: r.width, height: r.height });
            } else {
                setRect(prev => prev === null ? prev : null);
            }
            rafRef.current = requestAnimationFrame(track);
        };
        rafRef.current = requestAnimationFrame(track);
        return () => { cancelled = true; cancelAnimationFrame(rafRef.current); };
    }, [stage, stepIndex, STEPS]);

    // Arrows step through; the shared dialog hook handles Escape and focus restoration.
    useEffect(() => {
        if (stage !== "tour") return;
        const handleKey = (e) => {
            if (e.key === "ArrowRight") handleNext();
            if (e.key === "ArrowLeft") handleBack();
        };
        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [stage, stepIndex]);

    function handleBack() {
        if (stepIndex === 0) setStage("intro");
        else setStepIndex(i => i - 1);
    }
    function handleNext() {
        if (stepIndex === STEPS.length - 1) setStage("done");
        else setStepIndex(i => i + 1);
    }

    const step = STEPS[stepIndex];
    const Icon = step.icon;

    return (
        <>
            <Modal
                open={stage === "intro"}
                onClose={onClose}
                title="Take a quick look around?"
                subtitle={introSubtitle}
            >
                <p style={{ fontFamily: "var(--custom-explainer)", fontSize: "14px", color: "var(--text)", lineHeight: 1.6, margin: "0 0 18px" }}>
                    We'll spotlight one part at a time, with a plain-language note on what it does.
                </p>
                <div style={{ display: "flex", gap: "10px" }}>
                    <button className="btn-secondary" style={{ flex: 1 }} onClick={onClose}>Skip for now</button>
                    <button className="btn-primary" style={{ flex: 1 }} onClick={() => setStage("tour")}>Show me around</button>
                </div>
            </Modal>

            <Modal
                open={stage === "done"}
                onClose={onClose}
                title="That's the tour"
                subtitle="You can run it again any time from Settings."
            >
                <button className="btn-primary" style={{ width: "100%" }} onClick={onClose}>Got it</button>
            </Modal>

            {stage === "tour" && (
                <div className="tour-dim-wrap">
                    {rect && (
                        <span
                            aria-hidden="true"
                            className="tour-halo"
                            style={{
                                left: rect.left - 8,
                                top: rect.top - 8,
                                width: rect.width + 16,
                                height: rect.height + 16,
                            }}
                        />
                    )}

                    <div
                        ref={tourPanel}
                        tabIndex={-1}
                        role="dialog"
                        aria-modal="true"
                        aria-label={`Guided tour, step ${stepIndex + 1} of ${STEPS.length}`}
                        className="tour-card"
                    >
                        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", marginBottom: "12px" }}>
                            <span className="tour-step-label">STEP {stepIndex + 1} OF {STEPS.length}</span>
                            <button type="button" data-modal-close className="tour-skip" onClick={onClose}>Skip</button>
                        </div>

                        <div style={{ display: "flex", gap: "14px", alignItems: "flex-start" }}>
                            <span className="tour-icon-badge" aria-hidden="true"><Icon size={22} /></span>
                            <div style={{ flex: 1, minWidth: 0 }}>
                                <h3 className="tour-title">{step.title}</h3>
                                <p className="tour-text">{step.text}</p>
                            </div>
                        </div>

                        <div className="tour-dots" aria-hidden="true">
                            {STEPS.map((_, i) => (
                                <span key={i} className={i === stepIndex ? "tour-dot tour-dot--active" : "tour-dot"} />
                            ))}
                        </div>

                        <div style={{ display: "flex", gap: "8px", marginTop: "14px" }}>
                            <button type="button" className="btn-secondary" style={{ flex: 1 }} onClick={handleBack}>Back</button>
                            <button
                                type="button"
                                className={accentClass ? `btn-primary ${accentClass}` : "btn-primary"}
                                style={{ flex: 1 }}
                                onClick={handleNext}
                            >
                                {stepIndex === STEPS.length - 1 ? "Finish" : "Next"}
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </>
    );
}
