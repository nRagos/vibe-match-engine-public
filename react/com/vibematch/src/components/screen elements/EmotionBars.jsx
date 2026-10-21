import { EMOTION_COLOURS, EMOTION_KEYS } from "./emotionHeatmapConfig";
import { clampPercent } from "../../utils/formatters";

// the campaign's target vibe as plain horizontal bars, strongest first.
// replaced the pie chart on the shortlist - the review said labels crammed inside
// skinny slices were messy. bars keep every label outside and readable, and since
// each bar is labelled right there it doubles as its own legend
export default function EmotionBars({ emotions = {} }) {
    const rows = EMOTION_KEYS
        .map(key => [key, clampPercent(emotions[key] ?? 0)])
        .filter(([, value]) => value > 0)
        .sort(([, a], [, b]) => b - a);

    if (rows.length === 0) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                No vibe set for this campaign yet.
            </p>
        );
    }

    return (
        <>
            <div className="emotion-bars">
                {rows.map(([key, value]) => (
                    <div key={key} className="emotion-bar-row" title={`${key}: ${Math.round(value)} / 100`}>
                        <span>{key}</span>
                        <div className="emotion-bar-track">
                            <div className="emotion-bar-fill" style={{ width: `${value}%`, backgroundColor: EMOTION_COLOURS[key] }} />
                        </div>
                        <span className="emotion-bar-value">{Math.round(value)}</span>
                    </div>
                ))}
            </div>
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "10px", color: "var(--text)", marginTop: "0.6rem" }}>
                how hard the brand dialled each emotion, 0–100
            </p>
        </>
    );
}
