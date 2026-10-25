import { EMOTION_COLOURS } from "../components/screen elements/emotionHeatmapConfig";

// five bars in five emotion colours, bouncing like an equaliser. the bounce lives
// in .vibe-loader in index.css (and calms down for reduced-motion people).
// we built it in CSS instead of a lottie file - no extra library, no download
const BARS = ["excitement", "playfulness", "serenity", "intensity", "inspiration"];

export default function LoadingPage({ label = "reading the vibes…" }) {
    return (
        <div
            role="status"
            aria-live="polite"
            style={{
                display: "flex",
                flexDirection: "column",
                alignItems: "center",
                gap: "1rem",
                margin: "4rem auto",
            }}
        >
            <div className="vibe-loader" aria-hidden="true">
                {BARS.map(key => <span key={key} style={{ "--bar": EMOTION_COLOURS[key] }} />)}
            </div>
            {/* fun fact: this text used to render INSIDE the circle. we don't talk about it */}
            <p className="form-label" style={{ margin: 0 }}>{label}</p>
        </div>
    );
}
