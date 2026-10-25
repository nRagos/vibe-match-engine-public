import { Link } from "react-router-dom";
import { EMOTION_COLOURS } from "../components/screen elements/emotionHeatmapConfig";

// the 404 used to be a lonely "404 Not Found" heading. the UI review asked for a cute
// visual and friendlier words, so here's a little lost vibe wheel with a worried face
const PETALS = ["joy", "playfulness", "excitement", "anger", "edginess", "intensity", "sadness", "seriousness", "serenity", "warmth", "inspiration", "empowerment"];

function LostWheel() {
    return (
        <svg className="not-found-art" width="160" height="160" viewBox="0 0 160 160" aria-hidden="true">
            {/* twelve petals, same colours as the real wheel, a bit droopy */}
            {PETALS.map((key, i) => (
                <ellipse
                    key={key}
                    cx="80"
                    cy="36"
                    rx="11"
                    ry="26"
                    fill={EMOTION_COLOURS[key]}
                    opacity="0.85"
                    transform={`rotate(${i * 30} 80 80)`}
                />
            ))}
            {/* the face in the middle - eyebrows up, tiny wobbly mouth */}
            <circle cx="80" cy="80" r="30" fill="var(--container-bg)" stroke="var(--text-h)" strokeWidth="3" />
            <circle cx="70" cy="76" r="3.5" fill="var(--text-h)" />
            <circle cx="90" cy="76" r="3.5" fill="var(--text-h)" />
            <path d="M64 67 L74 70 M96 67 L86 70" stroke="var(--text-h)" strokeWidth="2.5" strokeLinecap="round" />
            <path d="M70 93 Q75 88 80 92 Q85 96 90 91" fill="none" stroke="var(--text-h)" strokeWidth="2.5" strokeLinecap="round" />
        </svg>
    );
}

export default function NotFoundPage() {
    return (
        <div className="not-found">
            <LostWheel />
            <p className="form-label" style={{ margin: 0 }}>404</p>
            <h1>Oops, something went wrong</h1>
            <p>We couldn't find the page you were looking for. It might have moved, or the link might be off by a letter.</p>
            <Link to="/" className="btn-primary" style={{ marginTop: "0.5rem", textDecoration: "none" }}>
                TAKE ME HOME →
            </Link>
        </div>
    );
}
