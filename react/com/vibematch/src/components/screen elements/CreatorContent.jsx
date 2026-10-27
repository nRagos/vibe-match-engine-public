import { useState } from "react";
import { Play } from "lucide-react";
import Modal from "./Modal";
import ShortVideoViewer from "./ShortVideoViewer";
import { EMOTION_KEYS, EMOTION_COLOURS } from "./emotionHeatmapConfig";

// the 8 plutchik axes each short gets scored on, with their palette colours.
// Shared eight-emotion palette across video and campaign views.
const PLUTCHIK = EMOTION_KEYS.map(key => ({ key, colour: EMOTION_COLOURS[key] }));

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

// the little emotion bar under each thumbnail.
function EmotionStrip({ video }) {
    const values = PLUTCHIK.map(e => ({ ...e, value: video.contentScores?.[e.key] ?? null }));
    if (!values.some(e => e.value != null)) return null;
    return <div className="content-strip" aria-label="Independent emotion strengths">
        {values.map(e => <span key={e.key} title={`${e.key}: ${e.value == null ? "not measured" : `${Math.round(e.value * 100)}%`}`}
            style={{ width: "12.5%", paddingRight: "1px" }}>
            <i style={{ display: "block", height: "100%", width: `${(e.value ?? 0) * 100}%`, background: e.colour }} />
        </span>)}
    </div>;
}

/** Gabriel: missing or failed previews keep a usable video entry instead of a broken image. */
function ContentThumbnail({ video }) {
    const [failedUrl, setFailedUrl] = useState(null);
    const showImage = video.thumbnailUrl && video.thumbnailUrl !== failedUrl;
    return <div className="content-thumb">
        {showImage ? <img src={video.thumbnailUrl} alt="" loading="lazy" referrerPolicy="no-referrer"
            onError={() => setFailedUrl(video.thumbnailUrl)} />
            : <span className="content-thumb-placeholder" aria-hidden="true"><Play size={32} /><span>Preview unavailable</span></span>}
        <span className="content-duration">{formatDuration(video.durationSeconds)}</span>
    </div>;
}

// grid of thumbnails; the player is created only after opening a video.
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
                        <ContentThumbnail video={video} />
                        <EmotionStrip video={video} />
                        {video.emotionRefreshRequired && <span className="form-label">Refresh required</span>}
                        <p className="content-title">{video.title}</p>
                        <span className="form-label" style={{ margin: 0 }}>{formatCount(video.viewCount)} views</span>
                    </button>
                ))}
            </div>

            <Modal
                open={Boolean(openVideo)}
                onClose={() => setOpenVideo(null)}
                title={openVideo?.title}
                maxWidth="480px"
            >
                {openVideo && <ShortVideoViewer key={openVideo.id} video={openVideo} />}
            </Modal>
        </>
    );
}
