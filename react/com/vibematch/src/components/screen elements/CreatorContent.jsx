import { useState } from "react";
import Modal from "./Modal";

// the 8 plutchik axes each short gets scored on, with their palette colours.
// heads up: these are the 8, NOT the 12 vibe axes the campaign builder uses
const PLUTCHIK = [
    { key: "joy",          colour: "#fde047" },
    { key: "trust",        colour: "#4ade80" },
    { key: "fear",         colour: "#6366f1" },
    { key: "surprise",     colour: "#38bdf8" },
    { key: "sadness",      colour: "#3b82f6" },
    { key: "disgust",      colour: "#a855f7" },
    { key: "anger",        colour: "#dc2626" },
    { key: "anticipation", colour: "#f97316" },
];

// 95 -> 1:35
function formatDuration(seconds) {
    const m = Math.floor(seconds / 60);
    const s = Math.floor(seconds % 60);
    return `${m}:${String(s).padStart(2, "0")}`;
}

function formatCount(n) {
    if (n == null) return "—";
    if (n >= 1_000_000) return (n / 1_000_000).toFixed(1) + "M";
    if (n >= 1_000) return (n / 1_000).toFixed(1) + "K";
    return String(n);
}

// the little emotion bar under each thumbnail. the whole point of this page really -
// the scores sat right next to the clip they came from
function EmotionStrip({ video }) {
    const values = PLUTCHIK.map(e => ({ ...e, value: video[e.key] ?? 0 }));
    const total = values.reduce((sum, e) => sum + e.value, 0);
    if (total <= 0) return null;

    return (
        <div className="content-strip" aria-hidden="true">
            {values.map(e => (
                e.value > 0 && (
                    <span
                        key={e.key}
                        title={`${e.key} ${Math.round(e.value * 100)}`}
                        style={{ width: `${(e.value / total) * 100}%`, backgroundColor: e.colour }}
                    />
                )
            ))}
        </div>
    );
}

// grid of thumbnails, click one to play it. deliberately NOT a wall of iframes -
// each yt embed drags in about a meg of player js and twelve of them kills the page
export default function CreatorContent({ videos }) {
    const [openVideo, setOpenVideo] = useState(null);

    if (!videos || videos.length === 0) {
        return (
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)" }}>
                Nothing analysed for this creator yet.
            </p>
        );
    }

    return (
        <>
            <div className="content-grid">
                {videos.map(video => (
                    <button key={video.id} className="content-tile" onClick={() => setOpenVideo(video)}>
                        <div className="content-thumb">
                            <img src={video.thumbnailUrl} alt={video.title} loading="lazy" referrerPolicy="no-referrer" />
                            <span className="content-duration">{formatDuration(video.durationSeconds)}</span>
                        </div>
                        <EmotionStrip video={video} />
                        <p className="content-title">{video.title}</p>
                        <span className="form-label" style={{ margin: 0 }}>{formatCount(video.viewCount)} views</span>
                    </button>
                ))}
            </div>

            <Modal
                open={Boolean(openVideo)}
                onClose={() => setOpenVideo(null)}
                title={openVideo?.title}
                maxWidth="420px"
            >
                {/* 177.78% = 9:16. shorts are vertical, a 16:9 box letterboxes them badly */}
                <div style={{ position: "relative", paddingTop: "177.78%", borderRadius: "10px", overflow: "hidden" }}>
                    <iframe
                        src={`https://www.youtube-nocookie.com/embed/${openVideo?.youtubeVideoId}`}
                        title={openVideo?.title ?? "video"}
                        allow="encrypted-media; picture-in-picture"
                        referrerPolicy="strict-origin-when-cross-origin"
                        allowFullScreen
                        style={{ position: "absolute", inset: 0, width: "100%", height: "100%", border: 0 }}
                    />
                </div>
                {/* creators can switch embedding off per video, so always give them the real link */}
                <a
                    href={openVideo?.watchUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="btn-secondary"
                    style={{ display: "inline-block", marginTop: "1rem" }}
                >
                    WATCH ON YOUTUBE ↗
                </a>
            </Modal>
        </>
    );
}
