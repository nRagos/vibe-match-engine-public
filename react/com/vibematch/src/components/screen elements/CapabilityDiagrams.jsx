import { EMOTION_COLOURS, EMOTION_KEYS } from "./emotionHeatmapConfig";

/* the little pictures at the top of each "how does this work?" popup. they used to be
   three paragraphs of me explaining the thing - now the picture does the explaining and
   the words just add the bits a picture can't say.

   all plain divs, no svg and no chart library, so they reflow on a phone and pick up
   theme colours like everything else. numbers in here are made up for looks - nothing
   reads real data, it's a diagram not a dashboard */

// ===== shared furniture, so four diagrams don't each invent their own box =====

const diagramRow = {
    display: "flex",
    alignItems: "stretch",
    gap: "8px",
    flexWrap: "wrap",
    margin: "0 0 20px",
};

const panelStyle = {
    flex: "1 1 160px",
    minWidth: 0,
    display: "flex",
    flexDirection: "column",
    gap: "8px",
    background: "var(--container-bg)",
    border: "0.5px solid var(--border)",
    borderRadius: "10px",
    padding: "12px 14px",
};

const stepLabel = {
    fontFamily: "var(--custom-badge)",
    fontSize: "9px",
    letterSpacing: "0.08em",
    textTransform: "uppercase",
    color: "var(--text)",
    opacity: 0.7,
    margin: 0,
};

const panelTitle = {
    fontFamily: "var(--custom-heading)",
    fontSize: "13px",
    fontWeight: 600,
    color: "var(--text-h)",
    lineHeight: 1.25,
    margin: 0,
};

// the quiet line under a panel's picture
const panelNote = {
    fontFamily: "var(--custom-explainer)",
    fontSize: "11px",
    color: "var(--text)",
    lineHeight: 1.4,
    margin: 0,
};

function Panel({ step, title, children }) {
    return (
        <div style={panelStyle}>
            <p style={stepLabel}>{step}</p>
            <p style={panelTitle}>{title}</p>
            {children}
        </div>
    );
}

// decoration between panels - screen readers get the panel headings instead.
// styled over in index.css because it needs a media query to disappear when things stack
function Arrow() {
    return <span aria-hidden="true" className="diagram-arrow">→</span>;
}

// a row of little bars. every diagram that shows "a profile" uses this so they match
function MiniBars({ heights, colours, height = 28 }) {
    return (
        <div style={{ display: "flex", alignItems: "flex-end", gap: "2px", height: `${height}px` }}>
            {heights.map((h, i) => (
                <div
                    key={i}
                    style={{
                        flex: 1,
                        height: `${h}%`,
                        background: Array.isArray(colours) ? colours[i] : colours,
                        borderRadius: "2px 2px 0 0",
                    }}
                />
            ))}
        </div>
    );
}

// ===== 1. build a campaign: two steps in, a cutoff out =====

// YouTube only for now - same red StepOne's single platform pill wears.
// was three platforms until the channel picker got benched down to just YouTube;
// kept as a list of one instead of hardcoding a single pill, so adding a platform
// back later is a one-line change here too
const PLATFORMS = [
    { name: "YouTube", colour: "#ef4444" },
];

const DIAL_HEIGHTS = [85, 45, 20, 60, 95, 35, 70, 15, 25, 55, 80, 40];

export function CampaignFlowDiagram({ accent }) {
    return (
        <div style={diagramRow}>
            <Panel step="Step 1" title="Who you're after">
                <div style={{ display: "flex", flexWrap: "wrap", gap: "4px" }}>
                    {PLATFORMS.map((p) => (
                        <span
                            key={p.name}
                            style={{
                                fontFamily: "var(--custom-badge)",
                                fontSize: "9px",
                                letterSpacing: "0.04em",
                                textTransform: "uppercase",
                                color: p.colour,
                                border: `0.5px solid ${p.colour}`,
                                borderRadius: "999px",
                                padding: "2px 7px",
                            }}
                        >
                            {p.name}
                        </span>
                    ))}
                </div>
                <p style={panelNote}>plus follower range and keywords</p>
            </Panel>

            <Arrow />

            <Panel step="Step 2" title="How it should feel">
                <MiniBars
                    heights={DIAL_HEIGHTS}
                    colours={EMOTION_KEYS.map((k) => EMOTION_COLOURS[k])}
                />
                <p style={panelNote}>eight dials, each set on its own</p>
            </Panel>

            <Arrow />

            <Panel step="Cutoff" title="Who makes the list">
                <div
                    style={{
                        display: "flex",
                        height: "10px",
                        borderRadius: "999px",
                        overflow: "hidden",
                        border: "0.5px solid var(--border)",
                    }}
                >
                    <div style={{ width: "70%", background: "var(--surface-container)" }} />
                    <div style={{ width: "30%", background: accent }} />
                </div>
                <p style={panelNote}>only scores past the threshold clear it</p>
            </Panel>
        </div>
    );
}

// ===== 2. analyse a creator: content in, profile out =====

// the three models, wearing the same colours the live analysis panel gives them
const MODELS = [
    // same indigo shades the real analysis panel uses, so the diagram matches the page
    { name: "visual", colour: "#312e81" },
    { name: "audio", colour: "#6366f1" },
    { name: "text", colour: "#a5b4fc" },
];

const PROFILE_HEIGHTS = [70, 40, 85, 25, 55, 30, 65, 45];

export function AnalysisPipelineDiagram({ accent }) {
    return (
        <div style={diagramRow}>
            <Panel step="In" title="Their actual content">
                <div style={{ display: "flex", gap: "4px" }}>
                    {[0, 1, 2].map((i) => (
                        <div
                            key={i}
                            style={{
                                flex: "0 0 18px",
                                height: "28px",
                                borderRadius: "3px",
                                background: "var(--surface-container)",
                                border: "0.5px solid var(--border)",
                            }}
                        />
                    ))}
                </div>
                <p style={panelNote}>their recent Shorts, oldest first</p>
            </Panel>

            <Arrow />

            <Panel step="Reading" title="Three models at once">
                <div style={{ display: "flex", flexDirection: "column", gap: "4px" }}>
                    {MODELS.map((m) => (
                        <div key={m.name} style={{ display: "flex", alignItems: "center", gap: "6px" }}>
                            <span
                                style={{
                                    width: "7px",
                                    height: "7px",
                                    borderRadius: "50%",
                                    background: m.colour,
                                    flexShrink: 0,
                                }}
                            />
                            <span
                                style={{
                                    fontFamily: "var(--custom-badge)",
                                    fontSize: "10px",
                                    color: "var(--text)",
                                }}
                            >
                                {m.name}
                            </span>
                        </div>
                    ))}
                </div>
            </Panel>

            <Arrow />

            <Panel step="Out" title="One emotional profile">
                <MiniBars heights={PROFILE_HEIGHTS} colours={accent} />
                <p style={panelNote}>weighted towards their newer stuff</p>
            </Panel>
        </div>
    );
}

// ===== 3. review your matches: the shortlist, ranked, with a line drawn through it =====

const RANKED = [
    { score: 91 },
    { score: 84 },
    { score: 73 },
    { score: 58, below: true },
];

export function ShortlistRankingDiagram({ accent }) {
    return (
        <div style={{ ...panelStyle, flexBasis: "100%", margin: "0 0 20px" }}>
            <p style={stepLabel}>One campaign's shortlist</p>

            {RANKED.map((creator, i) => (
                <div key={i}>
                    {/* the cutoff line drops in right above the first creator who missed it */}
                    {creator.below && (
                        <div
                            style={{
                                display: "flex",
                                alignItems: "center",
                                gap: "8px",
                                margin: "4px 0 8px",
                            }}
                        >
                            <span
                                style={{
                                    fontFamily: "var(--custom-badge)",
                                    fontSize: "9px",
                                    letterSpacing: "0.08em",
                                    textTransform: "uppercase",
                                    color: "var(--text)",
                                    opacity: 0.7,
                                    flexShrink: 0,
                                }}
                            >
                                threshold 70%
                            </span>
                            <span style={{ flex: 1, borderTop: "1px dashed var(--border)" }} />
                        </div>
                    )}

                    <div
                        style={{
                            display: "flex",
                            alignItems: "center",
                            gap: "8px",
                            opacity: creator.below ? 0.4 : 1,
                        }}
                    >
                        <span
                            style={{
                                width: "20px",
                                height: "20px",
                                borderRadius: "50%",
                                background: "var(--surface-container-high)",
                                border: "0.5px solid var(--border)",
                                flexShrink: 0,
                            }}
                        />
                        {/* stand-in for a creator's name - it's a shape, not a fake name */}
                        <span
                            style={{
                                width: "52px",
                                height: "6px",
                                borderRadius: "999px",
                                background: "var(--surface-container-high)",
                                flexShrink: 0,
                            }}
                        />
                        <span
                            style={{
                                flex: 1,
                                height: "8px",
                                borderRadius: "999px",
                                background: "var(--surface-container)",
                                overflow: "hidden",
                                minWidth: "40px",
                            }}
                        >
                            <span
                                style={{
                                    display: "block",
                                    width: `${creator.score}%`,
                                    height: "100%",
                                    borderRadius: "999px",
                                    background: creator.below ? "var(--text)" : accent,
                                }}
                            />
                        </span>
                        <span
                            style={{
                                fontFamily: "var(--custom-badge)",
                                fontSize: "11px",
                                color: "var(--text-h)",
                                width: "30px",
                                textAlign: "right",
                                flexShrink: 0,
                            }}
                        >
                            {creator.score}%
                        </span>
                    </div>
                </div>
            ))}
        </div>
    );
}

// ===== 4. browse creators: the whole roster as a grid =====

// two vibe dots per tile, picked so no two tiles look identical
const TILE_VIBES = [
    ["anticipation", "joy"],
    ["trust", "joy"],
    ["anger", "fear"],
    ["surprise", "joy"],
    ["trust", "anticipation"],
    ["disgust", "sadness"],
];

export function CreatorGridDiagram() {
    return (
        <div
            style={{
                display: "grid",
                // 185 not 110 on purpose - anything smaller fits four across and the six
                // tiles come out as a ragged 4 + 2. this way it's a tidy 3 + 3
                gridTemplateColumns: "repeat(auto-fit, minmax(185px, 1fr))",
                gap: "8px",
                margin: "0 0 20px",
            }}
        >
            {TILE_VIBES.map((vibes, i) => (
                <div
                    key={i}
                    style={{
                        display: "flex",
                        flexDirection: "column",
                        gap: "8px",
                        background: "var(--container-bg)",
                        border: "0.5px solid var(--border)",
                        borderRadius: "10px",
                        padding: "10px",
                    }}
                >
                    <div style={{ display: "flex", alignItems: "center", gap: "6px" }}>
                        <span
                            style={{
                                width: "18px",
                                height: "18px",
                                borderRadius: "50%",
                                background: "var(--surface-container-high)",
                                border: "0.5px solid var(--border)",
                                flexShrink: 0,
                            }}
                        />
                        <span
                            style={{
                                flex: 1,
                                height: "5px",
                                borderRadius: "999px",
                                background: "var(--surface-container-high)",
                            }}
                        />
                    </div>
                    <div style={{ display: "flex", gap: "4px" }}>
                        {vibes.map((v) => (
                            <span
                                key={v}
                                style={{
                                    width: "7px",
                                    height: "7px",
                                    borderRadius: "50%",
                                    background: EMOTION_COLOURS[v],
                                }}
                            />
                        ))}
                    </div>
                </div>
            ))}
        </div>
    );
}
